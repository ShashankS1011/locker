package app.locker.vault.ui.screens.legacy

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.locker.vault.core.CollectionLocks
import app.locker.vault.core.ContactImport
import app.locker.vault.core.FolderCreation
import app.locker.vault.core.ImportedContact
import app.locker.vault.data.LegacyContact
import app.locker.vault.ui.LocalAppContainer
import app.locker.vault.ui.components.BackTopBar
import app.locker.vault.ui.components.EmptyState
import app.locker.vault.ui.components.LockerCard
import app.locker.vault.ui.components.LockerTextField
import app.locker.vault.ui.components.ProfileAvatar
import app.locker.vault.ui.components.avatarBase64FromUri
import app.locker.vault.ui.theme.BrandCoral
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun LegacyScreen(
    onBack: () -> Unit,
    openAddInitially: Boolean = false,
    openImportInitially: Boolean = false,
    initialCollectionId: String? = null
) {
    val app = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            val imported = withContext(Dispatchers.IO) {
                val list = ArrayList<ImportedContact>()
                uris.forEach { uri ->
                    val text = runCatching {
                        context.contentResolver.openInputStream(uri)
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.use { reader ->
                                val buffer = CharArray(64 * 1024)
                                val out = StringBuilder()
                                var total = 0
                                while (total < ContactImport.MAX_TEXT_CHARS) {
                                    val read = reader.read(buffer)
                                    if (read < 0) break
                                    out.append(buffer, 0, read)
                                    total += read
                                }
                                out.toString()
                            }
                    }.getOrNull().orEmpty()
                    if (text.isNotBlank()) list += ContactImport.parse(text)
                }
                list.distinctBy { it.name.lowercase() + "|" + it.contact.lowercase() }
                    .take(ContactImport.MAX_CONTACTS)
            }
            var saved = 0
            imported.forEach { contact ->
                val result = app.repository.addLegacyContact(
                    name = contact.name,
                    relationship = contact.relationship,
                    contact = contact.contact,
                    notes = contact.notes,
                    collectionId = FolderCreation.contactCollectionId(initialCollectionId)
                )
                if (result.isSuccess) saved++
            }
            Toast.makeText(
                context,
                if (saved > 0) "Imported $saved contact(s)" else "No contacts found in that file",
                Toast.LENGTH_LONG
            ).show()
        }
    }
    LaunchedEffect(openImportInitially) {
        if (openImportInitially) {
            importLauncher.launch(arrayOf("*/*"))
        }
    }
    val contacts by app.repository.legacyContacts.collectAsStateWithLifecycle()
    val collections by app.repository.collections.collectAsStateWithLifecycle()
    val unlockedCollections by app.unlockedCollections.collectAsStateWithLifecycle()
    val visibleContacts = remember(contacts, collections, unlockedCollections) {
        contacts.filter { contact ->
            val folder = contact.collectionId
            folder == null || !CollectionLocks.isHidden(folder, collections, unlockedCollections)
        }
    }
    var editing by remember { mutableStateOf<LegacyContact?>(null) }
    var adding by remember { mutableStateOf(openAddInitially) }
    var confirmDelete by remember { mutableStateOf<LegacyContact?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        BackTopBar(
            title = "Contacts",
            onBack = onBack,
            actions = {
                IconButton(onClick = { importLauncher.launch(arrayOf("*/*")) }) {
                    Icon(
                        Icons.Rounded.FileOpen,
                        contentDescription = "Import contacts",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(onClick = { adding = true }) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = "Add contact",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = BrandCoral.copy(alpha = 0.09f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(16.dp)) {
                        Icon(
                            Icons.Rounded.FavoriteBorder,
                            contentDescription = null,
                            tint = BrandCoral,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                "For the people you trust",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "Keep trusted people and the details they may need here. Everything is encrypted on this device and nothing is shared automatically. Give someone you trust your recovery key separately.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }

            if (visibleContacts.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Person,
                        title = "No contacts yet",
                        subtitle = "Add a trusted person and the details they may need in an emergency."
                    )
                }
            } else {
                items(visibleContacts, key = { it.id }) { contact ->
                    LegacyCard(
                        contact = contact,
                        onEdit = { editing = contact },
                        onDelete = { confirmDelete = contact }
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (adding || editing != null) {
        LegacyEditorDialog(
            existing = editing,
            initialCollectionId = initialCollectionId,
            onDismiss = {
                adding = false
                editing = null
            },
            onSaved = {
                adding = false
                editing = null
            }
        )
    }

    confirmDelete?.let { contact ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Remove contact?") },
            text = {
                Text(
                    "Remove ${contact.name} from your contacts?",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val current = contact
                    confirmDelete = null
                    scope.launch { app.repository.deleteLegacyContact(current.id) }
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LegacyCard(
    contact: LegacyContact,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    LockerCard(
        shape = RoundedCornerShape(24.dp),
        contentPadding = PaddingValues(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProfileAvatar(
                avatarBase64 = contact.avatarBase64,
                name = contact.name,
                size = 48.dp
            )
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    contact.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (contact.relationship.isNotBlank()) {
                    Text(
                        contact.relationship,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(38.dp)) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = "Edit contact",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(38.dp)) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "Remove contact",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
        if (contact.contact.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    contact.contact,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                )
            }
        }
        if (contact.notes.isNotBlank()) {
            Spacer(Modifier.height(9.dp))
            Text(
                contact.notes,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun LegacyEditorDialog(
    existing: LegacyContact?,
    initialCollectionId: String? = null,
    onDismiss: () -> Unit,
    onSaved: () -> Unit
) {
    val app = LocalAppContainer.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var relationship by remember { mutableStateOf(existing?.relationship.orEmpty()) }
    var contact by remember { mutableStateOf(existing?.contact.orEmpty()) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var avatarBase64 by remember { mutableStateOf(existing?.avatarBase64) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val avatarLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                avatarBase64FromUri(context, uri)?.let { avatarBase64 = it }
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(28.dp),
        title = {
            Text(
                if (existing == null) "Add contact" else "Edit contact",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProfileAvatar(
                        avatarBase64 = avatarBase64,
                        name = name,
                        size = 56.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Profile photo",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            "Optional, encrypted with this contact.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = {
                            avatarLauncher.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        }
                    ) {
                        Text(if (avatarBase64 == null) "Add" else "Change")
                    }
                }
                if (avatarBase64 != null) {
                    TextButton(onClick = { avatarBase64 = null }) {
                        Text("Remove photo", color = MaterialTheme.colorScheme.error)
                    }
                }
                Spacer(Modifier.height(10.dp))
                LockerTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    placeholder = "Full name",
                    label = "Name",
                    required = true
                )
                Spacer(Modifier.height(14.dp))
                LockerTextField(
                    value = relationship,
                    onValueChange = { relationship = it },
                    placeholder = "Partner, sibling, lawyer…",
                    label = "Relationship"
                )
                Spacer(Modifier.height(14.dp))
                LockerTextField(
                    value = contact,
                    onValueChange = { contact = it },
                    placeholder = "Phone or email",
                    label = "Contact"
                )
                Spacer(Modifier.height(14.dp))
                LockerTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    placeholder = "What should they know?",
                    label = "Notes",
                    minLines = 3,
                    maxLines = 6
                )
                if (error != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        error ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && !saving,
                onClick = {
                    saving = true
                    error = null
                    scope.launch {
                        val result = if (existing == null) {
                            app.repository.addLegacyContact(
                                name = name,
                                relationship = relationship,
                                contact = contact,
                                notes = notes,
                                avatarBase64 = avatarBase64,
                                collectionId = FolderCreation.contactCollectionId(
                                    initialCollectionId
                                )
                            )
                        } else {
                            app.repository.updateLegacyContact(
                                existing.copy(
                                    name = name.trim(),
                                    relationship = relationship.trim(),
                                    contact = contact.trim(),
                                    notes = notes.trim(),
                                    avatarBase64 = avatarBase64
                                )
                            )
                        }
                        saving = false
                        result.onSuccess { onSaved() }
                            .onFailure { error = it.message ?: "Could not save contact" }
                    }
                }
            ) {
                Text(if (existing == null) "Add" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") }
        }
    )
}
