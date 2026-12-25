package app.locker.vault.ui.screens.settings

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.locker.vault.core.ContactImport
import app.locker.vault.core.ImportedContact
import app.locker.vault.ui.LocalAppContainer
import app.locker.vault.ui.components.LockerCard
import app.locker.vault.ui.components.SecureWindow
import app.locker.vault.ui.theme.BrandBlue
import app.locker.vault.ui.theme.BrandCoral
import app.locker.vault.ui.theme.BrandMint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * One Import screen with separate tabs for contacts, notes and passwords. Each importer is
 * offline, validates the chosen file, shows a preview, handles duplicates explicitly and only
 * writes to Locker's encrypted repository. No imported plaintext is persisted outside it.
 */
@Composable
fun ImportHubScreen(onBack: () -> Unit) {
    SecureWindow()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(
        Triple("Contacts", Icons.Rounded.Person, BrandCoral),
        Triple("Notes", Icons.Rounded.Description, BrandBlue),
        Triple("Passwords", Icons.Rounded.Key, BrandMint)
    )
    SettingsScaffold(title = "Import", onBack = onBack) {
        Spacer(Modifier.height(8.dp))
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                tabs.forEachIndexed { index, (label, icon, tint) ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(label, fontWeight = FontWeight.SemiBold) },
                        icon = { Icon(icon, contentDescription = null, tint = tint) }
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        when (selectedTab) {
            0 -> ImportContactsContent()
            1 -> ImportNotesContent()
            else -> ImportPasswordsContent()
        }
    }
}

@Composable
fun ImportContactsContent() {
    val app = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val contacts by app.repository.legacyContacts.collectAsStateWithLifecycle()
    val collections by app.repository.collections.collectAsStateWithLifecycle()

    var candidates by remember { mutableStateOf<List<ImportedContact>>(emptyList()) }
    var fileLabel by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selectedCollectionId by remember { mutableStateOf<String?>(null) }
    var skipDuplicates by remember { mutableStateOf(true) }
    var parsing by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    var parserDuplicateCount by remember { mutableStateOf(0) }
    var parserSkippedCount by remember { mutableStateOf(0) }
    var parserLimitCount by remember { mutableStateOf(0) }
    var crossFileDuplicateCount by remember { mutableStateOf(0) }

    val existingKeys = remember(contacts) {
        contacts.map { ContactImport.previewKey(it.name, it.contact) }.toSet()
    }
    val duplicateIndexes = remember(candidates, existingKeys) {
        candidates.indices.filter {
            ContactImport.previewKey(candidates[it]) in existingKeys
        }.toSet()
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        parsing = true
        error = null
        result = null
        candidates = emptyList(); parserDuplicateCount = 0; parserSkippedCount = 0; parserLimitCount = 0; crossFileDuplicateCount = 0
        selected = emptySet()
        scope.launch {
            val problems = mutableListOf<String>()
            val found = mutableListOf<ImportedContact>()
            val labels = mutableListOf<String>()
            withContext(Dispatchers.IO) {
                uris.forEach { uri ->
                    val name = uri.displayName(context)
                    if (!ContactImport.isSupportedFileName(name)) {
                        problems += "Skipped $name: unsupported file. Choose a .vcf or .vcard contact file."
                        return@forEach
                    }
                    runCatching { readContactFile(context, uri, name) }
                        .onSuccess { parsed ->
                            parserDuplicateCount += parsed.duplicateCount; parserSkippedCount += parsed.skippedCount; parserLimitCount += parsed.limitCount; problems += parsed.errors.map { "$name: $it" }
                            if (parsed.contacts.isEmpty()) {
                                if (parsed.errors.isEmpty()) {
                                    problems += "No contacts were found in $name."
                                }
                            } else {
                                found += parsed.contacts
                                labels += name
                            }
                        }
                        .onFailure {
                            problems += (it as? ContactImportException)?.message
                                ?: "Could not read $name."
                        }
                }
            }
            val distinct = found.distinctBy { ContactImport.previewKey(it) }
            val crossFileDuplicates = found.size - distinct.size; crossFileDuplicateCount = crossFileDuplicates
            if (crossFileDuplicates > 0) {
                problems += if (crossFileDuplicates == 1) {
                    "1 duplicate contact across the selected files was skipped."
                } else {
                    "$crossFileDuplicates duplicate contacts across the selected files were skipped."
                }
            }
            if (distinct.size > ContactImport.MAX_CONTACTS) {
                problems += "Only the first ${ContactImport.MAX_CONTACTS} contacts were imported."
            }
            val unique = distinct.take(ContactImport.MAX_CONTACTS)
            candidates = unique
            fileLabel = labels.distinct().joinToString(", ").ifBlank { null }
            val alreadyHere = unique.indices.filter {
                ContactImport.previewKey(unique[it]) in existingKeys
            }.toSet()
            selected = unique.indices.filterNot { it in alreadyHere }.toSet()
            error = problems.distinct().takeIf { it.isNotEmpty() }?.joinToString(" ")
            parsing = false
        }
    }

    Column(Modifier.fillMaxWidth()) {
        Spacer(Modifier.height(12.dp))
        InfoBanner(
            icon = Icons.Rounded.Person,
            tint = BrandCoral,
            title = "Offline contact import",
            text = "Supported format: vCard files (.vcf or .vcard) from Android Contacts or any standard contact export. Files up to 4 MB are parsed on this device, nothing is uploaded, and contacts are stored only inside Locker's encrypted vault."
        )
        SettingsSectionTitle("Choose file")
        SettingsGroup {
            SettingRow(
                icon = Icons.Rounded.UploadFile,
                tint = BrandMint,
                title = if (parsing) "Reading contacts." else "Select .vcf contact files",
                subtitle = "You can choose several vCard files at once.",
                value = if (parsing) "Reading." else "Choose",
                onClick = { if (!parsing) picker.launch(arrayOf("*/*")) }
            )
        }
        if (parsing) {
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Reading selected files.", style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (candidates.isNotEmpty()) {
            SettingsSectionTitle("Preview")
            LockerCard(Modifier.fillMaxWidth()) {
                Text(
                    "${candidates.size} contact${if (candidates.size == 1) "" else "s"} ready",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
                fileLabel?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "From: $it",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (duplicateIndexes.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${duplicateIndexes.size} already exist in this vault.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { selected = candidates.indices.toSet() }) { Text("All") }
                    TextButton(onClick = { selected = emptySet() }) { Text("None") }
                    Spacer(Modifier.weight(1f))
                    Text("${selected.size} selected", style = MaterialTheme.typography.labelSmall)
                }
            }
            SettingsSectionTitle("Duplicate handling")
            SettingsGroup {
                SettingSwitchRow(
                    icon = Icons.Rounded.Person,
                    tint = BrandCoral,
                    title = "Skip contacts already in the vault",
                    subtitle = "Matches name and contact details. Turn off to import a second copy.",
                    checked = skipDuplicates,
                    onCheckedChange = { skipDuplicates = it }
                )
            }
            Spacer(Modifier.height(4.dp))
            ImportDestinationSection(
                collections = collections,
                selectedCollectionId = selectedCollectionId,
                onSelect = { selectedCollectionId = it }
            )
            SettingsSectionTitle("Contacts")
            SettingsGroup {
                candidates.forEachIndexed { index, contact ->
                    if (index > 0) RowDivider()
                    ContactPreviewRow(
                        contact = contact,
                        checked = index in selected,
                        duplicate = index in duplicateIndexes,
                        onToggle = {
                            selected = if (index in selected) selected - index else selected + index
                        }
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            androidx.compose.material3.Button(
                onClick = {
                    if (!importing && selected.isNotEmpty()) {
                        importing = true
                        result = null
                        error = null
                        scope.launch {
                            val attempted = candidates.indices.filter { index ->
                                index in selected && !(skipDuplicates && index in duplicateIndexes)
                            }
                            val skipped = candidates.size - attempted.size
                            var imported = 0
                            var failed = 0
                            attempted.forEach { index ->
                                val contact = candidates[index]
                                val added = runCatching {
                                    app.repository.addLegacyContact(
                                        name = contact.name,
                                        relationship = contact.relationship,
                                        contact = contact.contact,
                                        notes = contact.notes,
                                        collectionId = selectedCollectionId
                                    )
                                }
                                if (added.isSuccess && added.getOrNull()?.isSuccess == true) imported++ else failed++
                            }
                            importing = false
                            if (failed > 0) {
                                error = "Could not save $failed contact${if (failed == 1) "" else "s"} " +
                                    "to the vault. Your selection is still here so you can try again."
                                result = if (imported > 0) {
                                    "Imported $imported contact${if (imported == 1) "" else "s"} before the error."
                                } else null
                            } else {
                                error = null
                                result = "Imported $imported contact${if (imported == 1) "" else "s"}" +
                                    if (skipped + parserDuplicateCount + crossFileDuplicateCount + parserSkippedCount + parserLimitCount > 0) ", skipped ${skipped + parserDuplicateCount + crossFileDuplicateCount} duplicate or unselected, $parserSkippedCount empty, $parserLimitCount over the limit" else ""
                                candidates = emptyList(); parserDuplicateCount = 0; parserSkippedCount = 0; parserLimitCount = 0; crossFileDuplicateCount = 0
                                selected = emptySet()
                                fileLabel = null
                            }
                        }
                    }
                },
                enabled = !importing && selected.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (importing) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Import selected contacts")
                }
            }
        }
        if (result != null) {
            Spacer(Modifier.height(12.dp))
            InfoBanner(
                icon = Icons.Rounded.Person,
                tint = BrandMint,
                title = "Import finished",
                text = result ?: ""
            )
        }
        error?.let {
            Spacer(Modifier.height(12.dp))
            InfoBanner(
                icon = Icons.Rounded.Person,
                tint = MaterialTheme.colorScheme.error,
                title = "Some files could not be read",
                text = it
            )
        }
        Spacer(Modifier.height(30.dp))
    }
}

@Composable
private fun ContactPreviewRow(
    contact: ImportedContact,
    checked: Boolean,
    duplicate: Boolean,
    onToggle: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    contact.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (duplicate) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f)
                    ) {
                        Text(
                            "Duplicate",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            val secondary = listOf(contact.relationship, contact.contact)
                .filter { it.isNotBlank() }
                .joinToString(" - ")
            if (secondary.isNotBlank()) {
                Text(
                    secondary,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private class ContactImportException(message: String) : Exception(message)

private fun readContactFile(
    context: android.content.Context,
    uri: Uri,
    name: String
): ContactImport.Result {
    val input: InputStream = context.contentResolver.openInputStream(uri)
        ?: throw ContactImportException("Could not read $name.")
    val text = input.use { stream ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        var total = 0
        while (true) {
            val count = stream.read(buffer)
            if (count <= 0) break
            total += count
            if (total > ContactImport.MAX_FILE_BYTES) {
                throw ContactImportException("$name is too large to import (maximum 4 MB).")
            }
            out.write(buffer, 0, count)
        }
        out.toByteArray().toString(Charsets.UTF_8)
    }
    if (text.isBlank()) throw ContactImportException("$name is empty.")
    val parsed = ContactImport.parseDetailed(text)
    if (parsed.contacts.isEmpty() && !text.contains("BEGIN:VCARD", ignoreCase = true)) {
        throw ContactImportException("$name is not a vCard file. Choose a .vcf or .vcard contact export.")
    }
    return parsed
}

private fun Uri.displayName(context: android.content.Context): String =
    runCatching {
        context.contentResolver.query(this, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
            }
    }.getOrNull().orEmpty().ifBlank {
        lastPathSegment?.substringAfterLast('/') ?: "contacts.vcf"
    }
