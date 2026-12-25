package app.locker.vault.ui.screens.recorder

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import app.locker.vault.core.FolderCreation
import app.locker.vault.core.RecordingConfig
import app.locker.vault.data.CustomField
import app.locker.vault.data.EncryptedMediaDataSource
import app.locker.vault.data.EncryptedMediaUri
import app.locker.vault.data.VaultItem
import app.locker.vault.data.VaultType
import app.locker.vault.ui.LocalAppContainer
import app.locker.vault.ui.components.DarkSystemBars
import app.locker.vault.ui.components.LockerTextField
import app.locker.vault.ui.components.PulseHalo
import app.locker.vault.ui.components.Studio
import app.locker.vault.ui.components.StudioBackdrop
import app.locker.vault.ui.components.WaveformStrip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceRecorderScreen(onBack: () -> Unit, initialCollectionId: String? = null) {
    val app = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val controller = app.voiceRecording
    val state by controller.state.collectAsStateWithLifecycle()
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = Studio.onAccent(accent)

    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var saving by remember { mutableStateOf(false) }
    var quality by rememberSaveable { mutableIntStateOf(1) }
    var stereo by rememberSaveable { mutableStateOf(false) }
    var skipSilence by rememberSaveable { mutableStateOf(false) }
    var threshold by rememberSaveable { mutableStateOf(0.02f) }
    var noiseSuppression by rememberSaveable { mutableStateOf(true) }
    var source by rememberSaveable { mutableIntStateOf(MediaRecorder.AudioSource.MIC) }
    var title by rememberSaveable { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var renameDraft by remember { mutableStateOf("") }
    var confirmDiscard by remember { mutableStateOf(false) }
    var previewPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    var previewPlaying by remember { mutableStateOf(false) }
    var previewPosition by remember { mutableLongStateOf(0L) }
    var previewDuration by remember { mutableLongStateOf(0L) }
    var pendingItem by remember { mutableStateOf<VaultItem?>(null) }
    var reviewDurationMs by remember { mutableLongStateOf(0L) }
    var reviewPeaks by remember { mutableStateOf<List<Float>>(emptyList()) }
    var importing by remember { mutableStateOf(false) }
    var importError by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        granted = result[Manifest.permission.RECORD_AUDIO] == true
    }

    LaunchedEffect(Unit) {
        // A previously finished memo survives navigation and process restarts.
        controller.cleanupStaleCaptures()
        controller.restoreRecoverable()
        val needsMicrophone = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) != PackageManager.PERMISSION_GRANTED
        val needsNotifications = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        if (needsMicrophone || needsNotifications) {
            val requests = mutableListOf<String>()
            if (needsMicrophone) requests += Manifest.permission.RECORD_AUDIO
            if (needsNotifications) requests += Manifest.permission.POST_NOTIFICATIONS
            permissionLauncher.launch(requests.toTypedArray())
        }
    }

    val config = RecordingConfig(
        bitRate = when (quality) {
            0 -> 96_000
            2 -> 256_000
            else -> 160_000
        },
        stereo = stereo,
        skipSilence = skipSilence,
        silenceThreshold = threshold,
        noiseSuppression = noiseSuppression,
        audioSource = source
    )

    fun startPreview(item: VaultItem) {
        previewPlayer?.release()
        previewPlaying = false
        previewPosition = 0L
        previewDuration = 0L
        val mediaItem = MediaItem.Builder()
            .setUri(EncryptedMediaUri.forItem(item.id))
            .apply { if (item.mimeType.isNotBlank()) setMimeType(item.mimeType) }
            .build()
        previewPlayer = ExoPlayer.Builder(context).build().apply {
            setMediaSource(
                ProgressiveMediaSource.Factory(
                    EncryptedMediaDataSource.Factory { id -> app.repository.openStreamingReader(id) }
                ).createMediaSource(mediaItem)
            )
            prepare()
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        previewDuration = duration.coerceAtLeast(0L)
                    }
                    if (playbackState == Player.STATE_ENDED) {
                        previewPlaying = false
                    }
                }

                override fun onIsPlayingChanged(playing: Boolean) {
                    previewPlaying = playing
                }
            })
        }
    }

    fun encryptPending() {
        if (importing || saving) return
        val file = controller.pendingFile() ?: return
        importing = true
        importError = null
        val duration = state.elapsedMs
        val peaks = controller.waveformSnapshot()
        val defaultTitle = "Voice_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            .format(Date(file.lastModified()))
        scope.launch {
            val outcome = runCatching {
                // Only the in-process vault repository reads this capture.
                val uri = Uri.fromFile(file)
                val imported = app.repository.importFile(
                    uri = uri,
                    type = VaultType.FILE,
                    title = defaultTitle,
                    collectionIds = FolderCreation.collectionIds(state.collectionId)
                ).getOrThrow()
                val waveform = peaks.map { (it * 1000).toInt() }.joinToString(",")
                val item = if (waveform.isNotBlank()) {
                    app.repository.updateItem(
                        imported.copy(fields = imported.fields + CustomField("waveform", waveform))
                    ).getOrElse { imported }
                } else {
                    imported
                }
                controller.consumePending()
                item
            }
            outcome.onSuccess { item ->
                pendingItem = item
                reviewDurationMs = duration
                reviewPeaks = peaks
                title = item.title
                startPreview(item)
            }.onFailure {
                importError = it.message ?: "Could not encrypt this recording"
            }
            importing = false
        }
    }

    LaunchedEffect(state.pending, pendingItem) {
        if (state.pending && pendingItem == null) {
            // Encrypt as soon as the recorder stops; no plaintext is kept for review.
            encryptPending()
        } else if (!state.pending && pendingItem == null) {
            previewPlayer?.release()
            previewPlayer = null
            previewPlaying = false
            previewPosition = 0L
            previewDuration = 0L
            title = ""
        }
    }

    LaunchedEffect(previewPlayer) {
        val exo = previewPlayer ?: return@LaunchedEffect
        while (true) {
            previewPosition = exo.currentPosition
            delay(250)
        }
    }

    DisposableEffect(Unit) {
        onDispose { previewPlayer?.release() }
    }

    fun save() {
        val item = pendingItem
        if (item == null) {
            // Import failed earlier; retry now that the user asked.
            if (state.pending) encryptPending()
            return
        }
        if (saving) return
        saving = true
        scope.launch {
            val finalTitle = title.trim().ifBlank { item.title }
            if (finalTitle != item.title) {
                app.repository.updateItem(item.copy(title = finalTitle))
            }
            saving = false
            pendingItem = null
            onBack()
        }
    }

    fun discardReview() {
        if (saving) return
        val item = pendingItem
        if (item == null) {
            controller.discard()
            return
        }
        scope.launch {
            app.repository.deleteForever(item)
            pendingItem = null
            reviewPeaks = emptyList()
            reviewDurationMs = 0L
            previewPlayer?.release()
            previewPlayer = null
            previewPlaying = false
            title = ""
        }
    }

    fun startRecording() {
        if (!granted) {
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            return
        }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        controller.clearError()
        controller.start(config, initialCollectionId)
    }

    fun stopRecording() {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        controller.stop()
    }

    val inReview = pendingItem != null || state.pending
    val busy = saving || importing

    DarkSystemBars()
    StudioBackdrop(accent) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            RecorderHeader(
                onBack = onBack,
                subtitle = when {
                    state.recording -> "Keep the screen off — recording continues"
                    importing -> "Encrypting into the vault…"
                    inReview -> "Review, name, then save"
                    else -> "Encrypted on this device"
                },
                showSettings = !state.recording && !inReview,
                onSettings = { showSettings = true }
            )

            Spacer(Modifier.weight(0.42f))

            RecorderStatus(
                recording = state.recording,
                paused = state.paused,
                pending = inReview,
                accent = accent,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
            Spacer(Modifier.height(10.dp))

            Text(
                clock(
                    if (pendingItem != null) {
                        if (previewDuration > 0) previewDuration else reviewDurationMs
                    } else {
                        state.elapsedMs
                    }
                ),
                color = Studio.OnSurface,
                fontSize = 56.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-1.5).sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(6.dp))
            LiveWaveform(
                controller = controller,
                accent = accent,
                live = state.recording && !state.paused,
                override = if (pendingItem != null) reviewPeaks else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp)
                    .padding(horizontal = 18.dp)
            )

            AnimatedVisibility(
                visible = state.recording,
                enter = fadeIn() + expandVertically(tween(240)),
                exit = fadeOut() + shrinkVertically(tween(180))
            ) {
                InputLevel(
                    rms = state.rms,
                    peak = state.peak,
                    paused = state.paused,
                    accent = accent
                )            }

            Spacer(Modifier.weight(0.34f))

            AnimatedVisibility(
                visible = pendingItem != null,
                enter = fadeIn() + expandVertically(tween(260)),
                exit = fadeOut() + shrinkVertically(tween(180))
            ) {
                ReviewCard(
                    samples = reviewPeaks,
                    playing = previewPlaying,
                    positionMs = previewPosition,
                    durationMs = (if (previewDuration > 0) previewDuration else reviewDurationMs)
                        .coerceAtLeast(1L),
                    title = title,
                    accent = accent,
                    onRename = {
                        renameDraft = title
                        showRename = true
                    },
                    onTogglePreview = {
                        val exo = previewPlayer
                        if (exo != null) {
                            if (exo.isPlaying) exo.pause() else exo.play()
                        }
                    },
                    onSeek = { previewPlayer?.seekTo(it) }
                )
            }

            Spacer(Modifier.height(14.dp))

            RecorderControls(
                recording = state.recording,
                paused = state.paused,
                pending = inReview,
                saving = busy,
                accent = accent,
                onAccent = onAccent,
                onStart = { startRecording() },
                onPause = {
                    if (state.paused) controller.resume() else controller.pause()
                },
                onStop = { stopRecording() },
                onDiscard = { confirmDiscard = true },
                onSave = { save() }
            )

            Text(
                when {
                    state.error != null -> state.error ?: ""
                    importError != null -> "$importError — tap the check to retry"
                    importing -> "Encrypting into the vault…"
                    inReview -> "Already encrypted — keep it or discard"
                    state.recording -> "Tap stop when you are done"
                    else -> "M4A · ${config.bitRate / 1000} kbps · " +
                        (if (config.stereo) "stereo" else "mono")
                },
                color = if (state.error != null || importError != null) {
                    Color(0xFFFF8F7A)
                } else {
                    Studio.Muted
                },
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 14.dp)
            )

            if (state.lowStorage) {
                Text(
                    "Free space is low. Locker stops recording before the file is damaged.",
                    color = Color(0xFFFF8F7A),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = 10.dp)
                )
            }
        }
    }

    if (showSettings) {
        ModalBottomSheet(
            onDismissRequest = { showSettings = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            RecorderSettings(
                quality = quality,
                onQuality = { quality = it },
                stereo = stereo,
                onStereo = { stereo = it },
                skipSilence = skipSilence,
                onSkipSilence = { skipSilence = it },
                threshold = threshold,
                onThreshold = { threshold = it },
                noiseSuppression = noiseSuppression,
                onNoiseSuppression = { noiseSuppression = it },
                source = source,
                onSource = { source = it }
            )
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this recording?") },
            text = { Text("It is already encrypted. Discarding deletes the new vault item.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDiscard = false
                        discardReview()
                    }
                ) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Keep") }
            }
        )
    }

    if (showRename) {
        AlertDialog(
            onDismissRequest = { showRename = false },
            title = { Text("Name this recording") },
            text = {
                LockerTextField(
                    value = renameDraft,
                    onValueChange = { if (it.length <= 80) renameDraft = it },
                    label = "Name",
                    placeholder = "Voice memo"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        title = renameDraft.trim()
                        showRename = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRename = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun RecorderHeader(
    onBack: () -> Unit,
    subtitle: String,
    showSettings: Boolean,
    onSettings: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        StudioIconButton(Icons.Rounded.ArrowBack, "Back", onBack)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "Voice memo",
                color = Studio.OnSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold
            )
            AnimatedContent(
                targetState = subtitle,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "recorder-subtitle"
            ) { line ->
                Text(line, color = Studio.Muted, fontSize = 12.sp)
            }
        }
        if (showSettings) {
            StudioIconButton(Icons.Rounded.Tune, "Recording settings", onSettings)
        }
    }
}

@Composable
private fun RecorderStatus(
    recording: Boolean,
    paused: Boolean,
    pending: Boolean,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val label = when {
        pending -> "Review"
        recording && paused -> "Paused"
        recording -> "Recording"
        else -> "Ready"
    }
    val dot = when {
        pending -> accent
        recording && paused -> Color(0xFFFFB968)
        recording -> accent
        else -> Studio.Muted
    }
    val pulseActive = recording && !paused && !pending
    val dotPulse = if (pulseActive) {
        val transition = rememberInfiniteTransition(label = "status-dot")
        val value by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(780, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "status-dot-alpha"
        )
        value
    } else {
        1f
    }
    Surface(
        shape = CircleShape,
        color = Studio.Surface.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, Studio.Hairline),
        modifier = modifier
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(7.dp)
                    .background(
                        dot.copy(alpha = if (pulseActive) dotPulse else 1f),
                        CircleShape
                    )
            )
            Spacer(Modifier.width(8.dp))
            AnimatedContent(
                targetState = label,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "recorder-status"
            ) { text ->
                Text(
                    text,
                    color = Studio.OnSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun InputLevel(
    rms: Float,
    peak: Float,
    paused: Boolean,
    accent: Color
) {
    val smoothRms by animateFloatAsState(
        targetValue = rms.coerceIn(0f, 1f),
        animationSpec = tween(140),
        label = "meter-rms"
    )
    val smoothPeak by animateFloatAsState(
        targetValue = peak.coerceIn(0f, 1f),
        animationSpec = tween(220),
        label = "meter-peak"
    )
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 26.dp)
            .padding(top = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Input", color = Studio.Muted, fontSize = 11.sp)
            Spacer(Modifier.weight(1f))
            Text(
                if (paused) "Paused" else "${(smoothRms * 100).toInt()}%",
                color = Studio.OnSurface,
                fontSize = 11.sp
            )
        }
        Spacer(Modifier.height(6.dp))
        androidx.compose.foundation.Canvas(
            Modifier
                .fillMaxWidth()
                .height(7.dp)
        ) {
            val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
            drawRoundRect(
                color = Studio.Muted.copy(alpha = 0.22f),
                size = size,
                cornerRadius = radius
            )
            if (!paused) {
                drawRoundRect(
                    color = accent,
                    size = androidx.compose.ui.geometry.Size(
                        size.width * smoothRms,
                        size.height
                    ),
                    cornerRadius = radius
                )
                val x = (size.width * smoothPeak).coerceIn(0f, size.width)
                drawCircle(
                    color = if (peak > 0.9f) Color(0xFFFF8F7A) else Studio.OnSurface,
                    radius = size.height / 2f,
                    center = androidx.compose.ui.geometry.Offset(x, size.height / 2f)
                )
            }
        }
    }
}

@Composable
private fun LiveWaveform(
    controller: app.locker.vault.core.VoiceRecordingController,
    accent: Color,
    live: Boolean,
    override: List<Float>?,
    modifier: Modifier
) {
    val peaks by controller.peaks.collectAsStateWithLifecycle()
    WaveformStrip(
        samples = override ?: peaks,
        accent = accent,
        idle = Studio.Muted,
        live = live,
        modifier = modifier
    )
}

@Composable
private fun ReviewCard(
    samples: List<Float>,
    playing: Boolean,
    positionMs: Long,
    durationMs: Long,
    title: String,
    accent: Color,
    onRename: () -> Unit,
    onTogglePreview: () -> Unit,
    onSeek: (Long) -> Unit
) {
    val progress = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    val animatedProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = progress,
        animationSpec = androidx.compose.animation.core.tween(
            220,
            easing = androidx.compose.animation.core.LinearEasing
        ),
        label = "preview-progress"
    )
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Studio.Surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, Studio.Hairline),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Preview", color = Studio.Muted, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    "${clock(positionMs)} / ${clock(durationMs)}",
                    color = Studio.Muted,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.height(6.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .pointerInput(durationMs) {
                        detectTapGestures { offset ->
                            if (durationMs > 0) {
                                onSeek((offset.x / size.width * durationMs).toLong())
                            }
                        }
                    }
                    .pointerInput(durationMs) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                if (durationMs > 0) {
                                    onSeek((offset.x / size.width * durationMs).toLong())
                                }
                            }
                        ) { change, _ ->
                            if (durationMs > 0) {
                                onSeek((change.position.x / size.width * durationMs).toLong())
                            }
                        }
                    }
            ) {
                WaveformStrip(
                    samples = samples,
                    accent = accent,
                    idle = Studio.Muted,
                    progress = animatedProgress,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val scale by animateFloatAsState(
                    targetValue = if (playing) 0.94f else 1f,
                    animationSpec = Studio.calmSpring,
                    label = "preview-scale"
                )
                Surface(
                    onClick = onTogglePreview,
                    shape = CircleShape,
                    color = accent,
                    modifier = Modifier
                        .size(44.dp)
                        .graphicsLayer { scaleX = scale; scaleY = scale }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (playing) "Pause preview" else "Play preview",
                            tint = Studio.onAccent(accent),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    clock(positionMs),
                    color = Studio.OnSurface,
                    fontSize = 14.sp
                )
                Text(
                    " / ${clock(durationMs)}",
                    color = Studio.Muted,
                    fontSize = 11.sp
                )
                Spacer(Modifier.weight(1f))
                Text("Tap the wave to seek", color = Studio.Muted, fontSize = 10.sp)
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Name", color = Studio.Muted, fontSize = 11.sp)
                    Text(
                        title.ifBlank { "Voice memo" },
                        color = Studio.OnSurface,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(10.dp))
                StudioIconButton(
                    icon = Icons.Rounded.Edit,
                    description = "Rename recording",
                    onClick = onRename
                )
            }
        }
    }
}

@Composable
private fun RecorderControls(
    recording: Boolean,
    paused: Boolean,
    pending: Boolean,
    saving: Boolean,
    accent: Color,
    onAccent: Color,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onDiscard: () -> Unit,
    onSave: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        when {
            pending -> {
                StudioIconButton(Icons.Rounded.Delete, "Discard recording", onDiscard, tint = Color(0xFFFF8F7A))
                Spacer(Modifier.width(34.dp))
                RecordButton(
                    icon = Icons.Rounded.Check,
                    description = "Save recording",
                    filled = true,
                    busy = saving,
                    accent = accent,
                    onAccent = onAccent,
                    onClick = onSave
                )
                Spacer(Modifier.width(34.dp))
                Spacer(Modifier.size(44.dp))
            }
            recording -> {
                StudioIconButton(
                    if (paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                    if (paused) "Resume recording" else "Pause recording",
                    onPause
                )
                Spacer(Modifier.width(30.dp))
                RecordButton(
                    icon = Icons.Rounded.Stop,
                    description = "Stop recording",
                    filled = true,
                    active = !paused,
                    stop = true,
                    accent = accent,
                    onAccent = onAccent,
                    onClick = onStop
                )
                Spacer(Modifier.width(30.dp))
                Spacer(Modifier.size(44.dp))
            }
            else -> {
                Spacer(Modifier.size(44.dp))
                Spacer(Modifier.width(30.dp))
                RecordButton(
                    icon = Icons.Rounded.Mic,
                    description = "Start recording",
                    filled = true,
                    accent = accent,
                    onAccent = onAccent,
                    onClick = onStart
                )
                Spacer(Modifier.width(30.dp))
                Spacer(Modifier.size(44.dp))
            }
        }
    }
}

@Composable
private fun RecordButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    filled: Boolean,
    accent: Color,
    onAccent: Color,
    onClick: () -> Unit,
    active: Boolean = false,
    busy: Boolean = false,
    stop: Boolean = false
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = Studio.calmSpring,
        label = "record-scale"
    )
    val fill by animateColorAsState(
        targetValue = if (filled) accent else Studio.SurfaceHigh,
        animationSpec = tween(220),
        label = "record-fill"
    )
    PulseHalo(
        active = active,
        color = accent,
        modifier = Modifier.size(138.dp)
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = fill,
            border = BorderStroke(1.dp, Studio.Hairline),
            interactionSource = interaction,
            modifier = Modifier
                .size(96.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (busy) {
                    CircularProgressIndicator(
                        color = onAccent,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(30.dp)
                    )
                } else if (stop) {
                    Box(
                        Modifier
                            .size(24.dp)
                            .background(onAccent, RoundedCornerShape(7.dp))
                    )
                } else {
                    AnimatedContent(
                        targetState = icon,
                        transitionSpec = {
                            (
                                fadeIn(tween(160)) +
                                    scaleIn(initialScale = 0.75f, animationSpec = tween(180))
                                ).togetherWith(fadeOut(tween(120)))
                        },
                        label = "record-icon"
                    ) { image ->
                        Icon(
                            image,
                            contentDescription = description,
                            tint = if (filled) onAccent else accent,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = Studio.OnSurface
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = Studio.calmSpring,
        label = "icon-scale"
    )
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Studio.Surface.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, Studio.Hairline),
        interactionSource = interaction,
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(21.dp))
        }
    }
}

@Composable
private fun RecorderSettings(
    quality: Int,
    onQuality: (Int) -> Unit,
    stereo: Boolean,
    onStereo: (Boolean) -> Unit,
    skipSilence: Boolean,
    onSkipSilence: (Boolean) -> Unit,
    threshold: Float,
    onThreshold: (Float) -> Unit,
    noiseSuppression: Boolean,
    onNoiseSuppression: (Boolean) -> Unit,
    source: Int,
    onSource: (Int) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp)
            .padding(bottom = 30.dp)
    ) {
        Text("Recording", style = MaterialTheme.typography.titleLarge)
        Text(
            "Changes apply to the next memo.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        Text(
            "Quality",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Standard", "High", "Max").forEachIndexed { index, label ->
                ChoiceChip(
                    label = label,
                    selected = quality == index,
                    onClick = { onQuality(index) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        ToggleRow(
            title = "Stereo",
            subtitle = "Two channels where the microphone supports it.",
            checked = stereo,
            onCheckedChange = onStereo
        )
        ToggleRow(
            title = "Noise suppression",
            subtitle = "Uses the device voice processing when available.",
            checked = noiseSuppression,
            onCheckedChange = onNoiseSuppression
        )
        Spacer(Modifier.height(14.dp))
        Text(
            "Microphone",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "Default" to MediaRecorder.AudioSource.MIC,
                "Voice" to MediaRecorder.AudioSource.VOICE_RECOGNITION,
                "Camcorder" to MediaRecorder.AudioSource.CAMCORDER
            ).forEach { (label, value) ->
                ChoiceChip(
                    label = label,
                    selected = source == value,
                    onClick = { onSource(value) }
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        ToggleRow(
            title = "Skip silence",
            subtitle = "Quiet stretches are paused automatically while you record.",
            checked = skipSilence,
            onCheckedChange = onSkipSilence
        )
        if (skipSilence) {
            Spacer(Modifier.height(4.dp))
            Text(
                "Silence threshold · ${(threshold * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(value = threshold, onValueChange = onThreshold, valueRange = 0.005f..0.15f)
            Text(
                "Lower is more aggressive. Room noise above the threshold keeps recording.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

private fun clock(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0)
    val hours = total / 3600
    val minutes = (total % 3600) / 60
    val seconds = total % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
