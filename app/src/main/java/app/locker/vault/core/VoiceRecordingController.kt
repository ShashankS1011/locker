package app.locker.vault.core

import android.content.Context
import android.content.Intent
import android.media.MediaRecorder
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.max
import kotlin.math.sqrt

/** User-selectable recording quality. All values are written to M4A/AAC. */
data class RecordingConfig(
    val bitRate: Int = 128_000,
    val sampleRate: Int = 44_100,
    val stereo: Boolean = false,
    val skipSilence: Boolean = false,
    val silenceThreshold: Float = SilenceGate.DEFAULT_PAUSE_BELOW,
    val noiseSuppression: Boolean = true,
    val audioSource: Int = MediaRecorder.AudioSource.MIC
) {
    companion object {
        val presets = listOf(
            RecordingConfig(bitRate = 96_000),
            RecordingConfig(bitRate = 160_000),
            RecordingConfig(bitRate = 256_000, stereo = true)
        )
    }
}

data class RecordingState(
    val recording: Boolean = false,
    val paused: Boolean = false,
    val autoPaused: Boolean = false,
    val elapsedMs: Long = 0L,
    val amplitude: Float = 0f,
    val peak: Float = 0f,
    val rms: Float = 0f,
    val pending: Boolean = false,
    val saving: Boolean = false,
    val lowStorage: Boolean = false,
    val error: String? = null,    val collectionId: String? = null
)


/**
 * Owns the microphone for the whole app. The UI only renders [state] and sends commands, so a
 * screen rotation or navigation can never leave a second MediaRecorder running. A foreground
 * service keeps the process alive while the screen is off; locking the vault does not stop a
 * recording that the user explicitly started. An unsaved draft remains plaintext in app-private
 * cache for crash recovery; it is encrypted on save. Startup and recorder entry sweep expired
 * orphan drafts using the same retention window.
 */
class VoiceRecordingController(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(RecordingState())
    val state: StateFlow<RecordingState> = _state.asStateFlow()

    private val _peaks = MutableStateFlow<List<Float>>(emptyList())
    val peaks: StateFlow<List<Float>> = _peaks.asStateFlow()

    private var recorder: MediaRecorder? = null
    private var activeFile: File? = null
    private var pendingFile: File? = null
    private var tickerJob: Job? = null
    private var config = RecordingConfig()

    private var accumulatedMs = 0L
    private var segmentStart = 0L
    private var manualPaused = false
    private var gateState = SilenceGate.reset()
    private var peakLevel = 0f
    private var rmsEnergy = 0f
    private var lastStorageCheck = 0L
    private var tick = 0L
    private var lastStatePush = 0L
    private val storedPeaks = ArrayList<Float>()

    fun pendingFile(): File? = pendingFile

    /**
     * Deletes capture files left behind by a crash once they are older than [maxAgeMs].
     * A recent file is kept so the recorder screen can still recover it; an old orphan is
     * removed instead of sitting in app-private storage indefinitely.
     */
    fun cleanupStaleCaptures(maxAgeMs: Long = 24L * 60 * 60 * 1000) {
        if (_state.value.recording) return
        val cutoff = System.currentTimeMillis() - maxAgeMs
        appContext.cacheDir.listFiles { file ->
            file.isFile && file != pendingFile && file != activeFile &&
                file.name.startsWith("memo_") && file.name.endsWith(".m4a") &&
                file.lastModified() < cutoff
        }?.forEach { runCatching { it.delete() } }
    }

    /** A compact copy of the whole memo's amplitude envelope for the encrypted item field. */
    fun waveformSnapshot(maxSamples: Int = 300): List<Float> {
        val source: List<Float> = if (storedPeaks.isNotEmpty()) storedPeaks else _peaks.value
        if (source.isEmpty()) return emptyList()
        if (source.size <= maxSamples) return source.toList()
        val step = source.size / maxSamples.toFloat()
        return List(maxSamples) { index ->
            source[(index * step).toInt().coerceIn(0, source.lastIndex)]
        }
    }

    /**
     * Starts a new recording. Must be called while the app is in the foreground so the
     * microphone foreground service may start.
     */
    fun start(newConfig: RecordingConfig, collectionId: String? = null): Boolean {
        if (_state.value.recording) return false
        discardPending()
        if (appContext.filesDir.usableSpace < MIN_FREE_BYTES) {
            _state.value = RecordingState(error = "Not enough free storage to record a memo.")
            return false
        }
        val file = File(appContext.cacheDir, "memo_${System.currentTimeMillis()}.m4a")
        val created = try {
            buildRecorder(newConfig, file).also { it.start() }
        } catch (t: Throwable) {
            file.delete()
            _state.value = RecordingState(
                error = "Could not start recording: ${t.message ?: "unknown error"}"
            )
            return false
        }
        recorder = created
        activeFile = file
        config = newConfig
        accumulatedMs = 0L
        segmentStart = System.currentTimeMillis()
        manualPaused = false
        gateState = SilenceGate.reset()
        peakLevel = 0f
        rmsEnergy = 0f
        tick = 0L
        lastStatePush = 0L
        storedPeaks.clear()
        _peaks.value = emptyList()
        _state.value = RecordingState(recording = true, collectionId = collectionId)
        startForegroundService()
        startTicker()
        return true
    }

    fun pause() {
        val active = recorder ?: return
        if (!_state.value.recording || manualPaused) return
        runCatching { active.pause() }
        accumulate()
        manualPaused = true
        gateState = SilenceGate.reset()
        _state.value = _state.value.copy(paused = true, autoPaused = false, amplitude = 0f)
    }

    fun resume() {
        val active = recorder ?: return
        if (!_state.value.recording) return
        if (manualPaused) {
            runCatching { active.resume() }
            manualPaused = false
        } else if (_state.value.autoPaused) {
            runCatching { active.resume() }
            gateState = SilenceGate.reset()
        } else {
            return
        }
        segmentStart = System.currentTimeMillis()
        _state.value = _state.value.copy(paused = false, autoPaused = false)
    }

    /** Stops the recorder and leaves the finished file pending for save or discard. */
    fun stop() {
        if (!_state.value.recording) return
        tickerJob?.cancel()
        tickerJob = null
        val active = recorder
        val file = activeFile
        recorder = null
        activeFile = null
        var stoppedCleanly = true
        if (active != null) {
            try {
                active.stop()
            } catch (_: Throwable) {
                stoppedCleanly = false
            } finally {
                runCatching { active.release() }
            }
        }
        stopForegroundService()
        val usable = stoppedCleanly && file != null && file.exists() && file.length() > 1_024L
        if (!usable) {
            file?.delete()
            _state.value = _state.value.copy(
                recording = false,
                paused = false,
                autoPaused = false,
                pending = false,
                error = "That recording was too short to save."
            )
            return
        }
        pendingFile = file
        _state.value = _state.value.copy(
            recording = false,
            paused = false,
            autoPaused = false,
            pending = true,
            elapsedMs = elapsedNow()
        )
    }

    fun discard() {
        discardPending()
        storedPeaks.clear()
        _state.value = RecordingState()
        _peaks.value = emptyList()
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    fun markSaving(saving: Boolean) {
        _state.value = _state.value.copy(saving = saving)
    }

    fun consumePending() {
        pendingFile?.delete()
        pendingFile = null
        storedPeaks.clear()
        _state.value = _state.value.copy(pending = false)
        _peaks.value = emptyList()
    }

    /**
     * Looks for a finished memo left behind by a crash or a killed process. Only files that a
     * media retriever can actually open are offered; unplayable fragments are removed.
     */
    fun restoreRecoverable(): Boolean {
        if (pendingFile != null || _state.value.recording) return pendingFile != null
        val candidates = appContext.cacheDir.listFiles { file ->
            file.isFile && file.name.startsWith("memo_") && file.name.endsWith(".m4a")
        }?.sortedByDescending { it.lastModified() }.orEmpty()
        candidates.forEach { candidate ->
            val readable = runCatching {
                val retriever = android.media.MediaMetadataRetriever()
                try {
                    retriever.setDataSource(candidate.absolutePath)
                    (retriever.extractMetadata(
                        android.media.MediaMetadataRetriever.METADATA_KEY_DURATION
                    )?.toLongOrNull() ?: 0L) > 0L
                } finally {
                    retriever.release()
                }
            }.getOrDefault(false)
            if (readable) {
                pendingFile = candidate
                _state.value = _state.value.copy(
                    pending = true,
                    error = "Recovered an unsaved recording from earlier."
                )
                return true
            }
            candidate.delete()
        }
        return false
    }

    private fun buildRecorder(config: RecordingConfig, file: File): MediaRecorder {
        val created = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(appContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        created.setAudioSource(
            if (config.noiseSuppression && config.audioSource == MediaRecorder.AudioSource.MIC) {
                // The voice-recognition source enables the platform's noise handling; there is
                // no public AudioEffect session on MediaRecorder to attach a NoiseSuppressor to.
                MediaRecorder.AudioSource.VOICE_RECOGNITION
            } else {
                config.audioSource
            }
        )
        created.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        created.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        created.setAudioEncodingBitRate(config.bitRate)
        created.setAudioSamplingRate(config.sampleRate)
        runCatching { created.setAudioChannels(if (config.stereo) 2 else 1) }
        created.setOutputFile(file.absolutePath)
        created.prepare()
        return created
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = scope.launch {
            while (isActive && _state.value.recording) {
                val now = System.currentTimeMillis()
                val active = recorder
                val paused = _state.value.paused
                val amplitude = runCatching {
                    (active?.maxAmplitude ?: 0) / 32767f
                }.getOrDefault(0f).coerceIn(0f, 1f)
                if (!paused) {
                    peakLevel = max(peakLevel, amplitude)
                    rmsEnergy = rmsEnergy * 0.75f + amplitude * amplitude * 0.25f
                    // Append every tick, including silence, so the strip scrolls at a steady
                    // rate instead of freezing and then jumping when sound returns. The live
                    // strip runs at ~30 fps; the persisted copy is sampled at ~10 fps to keep
                    // the item field small while still covering the whole memo.
                    //
                    // While paused nothing is appended. Appending a sample per tick shifted the
                    // whole envelope left even though the clock had stopped, which read as an
                    // animation that kept playing while the screen said "Paused".
                    tick++
                    _peaks.value = (_peaks.value + amplitude).takeLast(MAX_PEAKS)
                    if (tick % 3L == 0L && storedPeaks.size < 72000) {
                        storedPeaks.add(amplitude)
                    }
                }
                if (config.skipSilence && !manualPaused) {
                    val decision = SilenceGate.update(
                        state = gateState,
                        amplitude = amplitude,
                        now = now,
                        pauseBelow = config.silenceThreshold,
                        resumeAbove = (config.silenceThreshold * 2.2f).coerceAtLeast(
                            config.silenceThreshold + 0.01f
                        )
                    )
                    gateState = decision.state
                    when (decision.action) {
                        SilenceAction.PAUSE -> {
                            runCatching { active?.pause() }
                            accumulate()
                            _state.value = _state.value.copy(paused = true, autoPaused = true)
                            lastStatePush = now
                        }
                        SilenceAction.RESUME -> {
                            runCatching { active?.resume() }
                            segmentStart = System.currentTimeMillis()
                            _state.value = _state.value.copy(paused = false, autoPaused = false)
                            lastStatePush = now
                        }
                        SilenceAction.NONE -> Unit
                    }
                }
                maybeStopForStorage()
                // The timer and meter do not need 30 Hz; keep the screen-level state calm so
                // only the isolated waveform subtree recomposes at the higher rate.
                if (now - lastStatePush >= 200L) {
                    lastStatePush = now
                    _state.value = _state.value.copy(
                        elapsedMs = elapsedNow(),
                        amplitude = if (_state.value.paused) 0f else amplitude,
                        peak = peakLevel,
                        rms = sqrt(rmsEnergy).coerceIn(0f, 1f)
                    )
                }
                delay(33)
            }
        }
    }

    private fun maybeStopForStorage() {
        val now = System.currentTimeMillis()
        if (now - lastStorageCheck < 2_000L) return
        lastStorageCheck = now
        val free = appContext.filesDir.usableSpace
        if (free < LOW_FREE_BYTES) {
            _state.value = _state.value.copy(
                lowStorage = true,
                error = "Storage is nearly full — the recording was stopped."
            )
            stop()
        }
    }

    private fun accumulate() {
        if (segmentStart > 0L) {
            accumulatedMs += (System.currentTimeMillis() - segmentStart).coerceAtLeast(0L)
            segmentStart = 0L
        }
    }

    private fun elapsedNow(): Long {
        val live = if (_state.value.recording && !_state.value.paused && segmentStart > 0L) {
            System.currentTimeMillis() - segmentStart
        } else {
            0L
        }
        return accumulatedMs + live
    }

    private fun discardPending() {
        pendingFile?.delete()
        pendingFile = null
    }

    private fun startForegroundService() {
        val intent = Intent(appContext, VoiceRecordingService::class.java)
            .setAction(VoiceRecordingService.ACTION_START)
        runCatching { ContextCompat.startForegroundService(appContext, intent) }
    }

    private fun stopForegroundService() {
        runCatching { appContext.stopService(Intent(appContext, VoiceRecordingService::class.java)) }
    }

    companion object {
        const val MIN_FREE_BYTES: Long = 25L * 1024 * 1024
        const val LOW_FREE_BYTES: Long = 4L * 1024 * 1024
        private const val MAX_PEAKS = 600
    }
}
