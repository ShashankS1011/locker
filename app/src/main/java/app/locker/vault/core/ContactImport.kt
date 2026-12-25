package app.locker.vault.core

import java.io.ByteArrayOutputStream
import java.util.Locale

/** A contact parsed from a vCard file, ready to store as a trusted contact. */
data class ImportedContact(
    val name: String,
    val relationship: String,
    val contact: String,
    val notes: String, val usesOrganizationName: Boolean = false
)

/**
 * Minimal vCard reader for importing a contact file (.vcf). It understands
 * vCard 2.1, 3.0 and 4.0 property lines, folded lines and quoted printable
 * values. Malformed entries are skipped and counted instead of failing the
 * whole file, and report messages never include file contents.
 */
object ContactImport {
    const val MAX_CONTACTS = 500
    const val MAX_TEXT_CHARS = 2_000_000
    const val MAX_FILE_BYTES = 4 * 1024 * 1024

    data class Result(
        val contacts: List<ImportedContact>,
        val duplicateCount: Int,
        val skippedCount: Int, val limitCount: Int = 0,
        val errors: List<String>
    )

    /** Only vCard files are imported. Other formats are rejected with a clear message. */
    fun isSupportedFileName(fileName: String): Boolean {
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return extension == "vcf" || extension == "vcard"
    }

    /** Stable identity for duplicate detection against contacts already in the vault. */
    fun previewKey(contact: ImportedContact): String =
        previewKey(contact.name, contact.contact)

    fun previewKey(name: String, contact: String): String {
        val lines = contact.lines()
            .map { normalizeContactLine(it) }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
        return normalizeName(name) + "|" + lines.joinToString("|")
    }

    fun parse(text: String): List<ImportedContact> = parseDetailed(text).contacts

    /**
     * Parses contacts and reports what was left out. Duplicate cards, empty
     * cards and malformed lines are counted, while usable cards are kept even
     * when a neighbouring entry is broken.
     */
    fun parseDetailed(text: String): Result {
        if (text.isBlank()) return Result(emptyList(), 0, 0, 0, emptyList())
        val truncated = text.length > MAX_TEXT_CHARS
        val source = (if (truncated) text.substring(0, MAX_TEXT_CHARS) else text)
            .trimStart('\uFEFF')
        val contacts = ArrayList<ImportedContact>()
        val seen = HashSet<String>()
        var duplicateCount = 0
        var skippedCount = 0; var limitCount = 0
        var malformedLineCount = 0
        var unfinishedCardCount = 0
        var unterminatedCardCount = 0
        var outsideLineCount = 0
        var contactLimitReached = false
        var sawCard = false
        var card: Card? = null

        fun finish(current: Card) {
            val contact = current.toContact()
            if (contact == null) {
                skippedCount++
                return
            }
            val key = previewKey(contact.name, contact.contact); val legacyKey = if (contact.usesOrganizationName) previewKey("Contact", contact.contact) else key; if (key in seen || legacyKey in seen) { duplicateCount++; return }; if (contacts.size >= MAX_CONTACTS) {
                contactLimitReached = true
                limitCount++
                return
            }
            if (seen.add(previewKey(contact))) {
                if (contact.usesOrganizationName) seen.add(legacyKey); contacts += contact
            } else {
                duplicateCount++
            }
        }

        for (line in unfold(source)) {
            if (line.isBlank()) continue
            when (line.trim().uppercase(Locale.ROOT)) {
                "BEGIN:VCARD" -> {
                    sawCard = true
                    if (card != null) {
                        unfinishedCardCount++
                    }
                    card = Card()
                }
                "END:VCARD" -> {
                    val current = card
                    if (current == null) {
                        malformedLineCount++
                    } else {
                        finish(current)
                    }
                    card = null
                }
                else -> {
                    val current = card
                    if (current == null) {
                        outsideLineCount++
                    } else if (!current.accept(line)) {
                        malformedLineCount++
                    }
                }
            }
        }
        card?.let { current ->
            unterminatedCardCount++
            finish(current)
        }

        val errors = ArrayList<String>()
        if (!sawCard && outsideLineCount > 0) {
            errors += "No vCard entries were found."
        }
        if (duplicateCount > 0) {
            errors += if (duplicateCount == 1) {
                "1 duplicate contact was skipped."
            } else {
                "$duplicateCount duplicate contacts were skipped."
            }
        }
        if (skippedCount > 0) {
            errors += if (skippedCount == 1) {
                "1 empty or incomplete contact was skipped."
            } else {
                "$skippedCount empty or incomplete contacts were skipped."
            }
        }
        if (malformedLineCount > 0) {
            errors += if (malformedLineCount == 1) {
                "1 malformed line was ignored."
            } else {
                "$malformedLineCount malformed lines were ignored."
            }
        }
        if (unfinishedCardCount > 0) {
            errors += if (unfinishedCardCount == 1) {
                "1 unfinished contact entry was skipped."
            } else {
                "$unfinishedCardCount unfinished contact entries were skipped."
            }
        }
        if (unterminatedCardCount > 0) {
            errors += if (unterminatedCardCount == 1) {
                "1 contact entry was missing its closing line."
            } else {
                "$unterminatedCardCount contact entries were missing closing lines."
            }
        }
        if (truncated) {
            errors += "The file was truncated to $MAX_TEXT_CHARS characters before parsing."
        }
        if (contactLimitReached) {
            errors += "Only the first $MAX_CONTACTS contacts were imported."
        }
        return Result(contacts, duplicateCount, skippedCount, limitCount, errors)
    }

    /** Joins folded lines. Continuation lines start with a space or tab. */
    private fun unfold(text: String): List<String> {
        val result = ArrayList<String>()
        val current = StringBuilder()
        var started = false
        for (raw in text.split('\n')) {
            val line = raw.trimEnd('\r')
            if (started && (line.startsWith(" ") || line.startsWith("\t") || (current.substring(0, current.indexOf(':').coerceAtLeast(0)).contains("QUOTED-PRINTABLE", ignoreCase = true) && current.endsWith("=")))) {
                if (line.startsWith(" ") || line.startsWith("\t")) current.append(line.substring(1)) else { current.setLength(current.length - 1); current.append(line) }
            } else {
                if (started) result += current.toString()
                current.setLength(0)
                current.append(line)
                started = true
            }
        }
        if (started) result += current.toString()
        return result
    }

    private fun normalizeName(name: String): String =
        name.trim().replace(Regex("\\s+"), " ").lowercase(Locale.ROOT)

    private fun normalizeContactLine(line: String): String {
        val trimmedLine = line.trim().removePrefix("tel:").trim(); val value = trimmedLine.lowercase(Locale.ROOT)
        if (value.isEmpty()) return ""
        if (value.contains('@')) return trimmedLine.replace(Regex("\\s+"), "").let { url -> val schemeEnd = url.indexOf("://"); val hostStart = if (schemeEnd >= 0) schemeEnd + 3 else 0; val pathStart = url.indexOf('/', hostStart); if (pathStart < 0) url.lowercase(Locale.ROOT) else url.substring(0, pathStart).lowercase(Locale.ROOT) + url.substring(pathStart) }
        if (value.contains("://") || value.startsWith("www.")) {
            return trimmedLine.replace(Regex("\\s+"), "").let { url -> val schemeEnd = url.indexOf("://"); val hostStart = if (schemeEnd >= 0) schemeEnd + 3 else 0; val pathStart = url.indexOf('/', hostStart); if (pathStart < 0) url.lowercase(Locale.ROOT) else url.substring(0, pathStart).lowercase(Locale.ROOT) + url.substring(pathStart) }
        }
        val digits = value.filter { it.isDigit() }
        val phoneLike = value.all { it.isDigit() || it in "+().- \t" }
        if (phoneLike && digits.length >= 3) {
            return if (value.startsWith("+")) "+$digits" else digits
        }
        return value.replace(Regex("\\s+"), " ")
    }

    private class Card {
        var fullName = ""
        var family = ""
        var given = ""
        var org = ""
        var title = ""
        val phones = ArrayList<String>()
        val emails = ArrayList<String>()
        val urls = ArrayList<String>()
        val notes = ArrayList<String>()
        val addresses = ArrayList<String>()

        /** Returns false when the line is not a readable property line. */
        fun accept(line: String): Boolean {
            val colon = line.indexOf(':')
            if (colon <= 0) return false
            val left = line.substring(0, colon)
            val rawValue = line.substring(colon + 1)
            val parts = left.split(';')
            val prop = parts.first().substringAfterLast('.').trim().uppercase(Locale.ROOT)
            if (prop.isEmpty() || !prop.all { it.isLetterOrDigit() || it == '-' }) return false
            val params = parts.drop(1)
            val decoded = decodeValue(rawValue, params)
            if (decoded.isBlank()) return true
            when (prop) {
                "FN" -> if (fullName.isEmpty()) fullName = clean(unescape(decoded))
                "N" -> {
                    if (family.isEmpty() && given.isEmpty()) {
                        val fields = splitEscaped(decoded)
                        if (fields.isNotEmpty()) family = clean(unescape(fields[0]))
                        if (fields.size >= 2) given = clean(unescape(fields[1]))
                    }
                }
                "ORG" -> if (org.isEmpty()) {
                    org = splitEscaped(decoded)
                        .map { clean(unescape(it)) }
                        .filter { it.isNotEmpty() }
                        .joinToString(" ")
                }
                "TITLE" -> if (title.isEmpty()) title = clean(unescape(decoded))
                "TEL" -> clean(unescape(decoded)).takeIf { it.isNotEmpty() }?.let { phones += it }
                "EMAIL" -> clean(unescape(decoded)).takeIf { it.isNotEmpty() }?.let { emails += it }
                "URL" -> clean(unescape(decoded)).takeIf { it.isNotEmpty() }?.let { urls += it }
                "NOTE" -> clean(unescape(decoded)).takeIf { it.isNotEmpty() }?.let { notes += it }
                "ADR" -> {
                    val joined = splitEscaped(decoded)
                        .map { clean(unescape(it)) }
                        .filter { it.isNotEmpty() }
                        .joinToString(", ")
                    if (joined.isNotEmpty()) addresses += joined
                }
            }
            return true
        }

        fun toContact(): ImportedContact? {
            val structuredName = listOf(given, family)
                .filter { it.isNotBlank() }
                .joinToString(" ")
            val name = fullName.ifBlank { structuredName }
                .ifBlank { org }
                .replace(Regex("\\s+"), " ")
                .trim()
            val contactLines = ArrayList<String>()
            val seenLines = HashSet<String>()
            for (line in phones + emails + urls) {
                val trimmed = line.trim()
                if (trimmed.isNotEmpty() && seenLines.add(normalizeContactLine(trimmed))) {
                    contactLines += trimmed
                }
            }
            val contact = contactLines.joinToString("\n")
            if (name.isBlank() && contact.isBlank()) return null
            val relationship = listOf(org, title)
                .filter { it.isNotBlank() }
                .distinct()
                .joinToString(" / ")
            val noteParts = LinkedHashSet<String>()
            notes.forEach { if (it.isNotBlank() && it !in noteParts) noteParts += it }
            addresses.forEach {
                val part = "Address: $it"
                if (it.isNotBlank() && part !in noteParts) noteParts += part
            }
            return ImportedContact(
                name = name.ifBlank { "Contact" },
                relationship = relationship,
                contact = contact,
                notes = noteParts.joinToString("\n").trim(), usesOrganizationName = fullName.isBlank() && structuredName.isBlank() && org.isNotBlank()
            )
        }
    }

    private fun clean(value: String): String =
        value.filter { !it.isISOControl() || it == '\n' || it == '\t' }.trim()

    /** Splits a structured value on semicolons that are not escaped. */
    private fun splitEscaped(value: String): List<String> {
        val parts = ArrayList<String>()
        val current = StringBuilder()
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                current.append(c)
                current.append(value[i + 1])
                i += 2
            } else if (c == ';') {
                parts += current.toString()
                current.setLength(0)
                i++
            } else {
                current.append(c)
                i++
            }
        }
        parts += current.toString()
        return parts
    }

    private fun decodeValue(value: String, params: List<String>): String {
        val quotedPrintable = params.any { it.contains("QUOTED-PRINTABLE", ignoreCase = true) }
        val withoutSoftBreaks = value
        return if (quotedPrintable) {
            decodeQuotedPrintable(withoutSoftBreaks)
        } else {
            withoutSoftBreaks
        }
    }

    private fun decodeQuotedPrintable(value: String): String {
        val bytes = ByteArrayOutputStream()
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '=' && i + 2 < value.length) {
                val hi = value[i + 1].digitToIntOrNull(16)
                val lo = value[i + 2].digitToIntOrNull(16)
                if (hi != null && lo != null) {
                    bytes.write((hi shl 4) or lo)
                    i += 3
                    continue
                }
            }
            bytes.write(c.toString().toByteArray(Charsets.UTF_8))
            i++
        }
        return bytes.toByteArray().toString(Charsets.UTF_8)
    }

    private fun unescape(value: String): String = buildString(value.length) {
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '\\' && i + 1 < value.length) {
                when (val next = value[i + 1]) {
                    'n', 'N' -> append('\n')
                    ',', ';', '\\' -> append(next)
                    else -> {
                        append(c)
                        append(next)
                    }
                }
                i += 2
            } else {
                append(c)
                i++
            }
        }
    }
}
