package app.locker.vault.ui.navigation

import app.locker.vault.data.VaultType
import app.locker.vault.ui.screens.home.AddKind

object Routes {
    const val HOME = "home"
    const val COLLECTIONS = "collections"
    const val TAGS = "tags"
    const val TRASH = "trash"
    const val ARCHIVE = "archive"
    const val LEGACY = "legacy"
    const val LEGACY_NEW = "legacy/new"
    const val LEGACY_IMPORT = "legacy/import"
    const val ACCOUNT = "account"
    const val SETTINGS = "settings"
    const val SECURITY = "security"
    const val SECURITY_UNLOCK = "security/unlock"
    const val SECURITY_PRIVACY = "security/privacy"
    const val SECURITY_DECOY = "security/decoy"
    const val SECURITY_RECOVERY = "security/recovery"
    const val SECURITY_ADVANCED = "security/advanced"
    const val SECURITY_SHARING = "security/sharing"
    const val APPEARANCE = "appearance"
    const val THEME_EDITOR = "theme-editor/{id}"
    const val GENERAL = "general"
    const val ABOUT = "about"
    const val COMMUNITY_SUPPORT = "community-support"
    const val UPDATER = "updater"
    const val BACKUP = "backup"
    const val PASSWORD_HEALTH = "password-health"
    const val IMPORT = "import"
    const val IMPORT_PASSWORDS = "import-passwords"
    const val IMPORT_NOTES = "import-notes"
    const val DIAGNOSTICS = "diagnostics"
    const val RECOVERY_SHARES = "recovery-shares"
    const val CAMERA = "camera"
    const val RECORDER = "recorder"
    const val SCANNER = "scanner"
    const val GALLERY = "gallery"
    const val SLIDESHOW = "slideshow"
    const val IMPORT_PHOTO = "import/photo"
    const val IMPORT_FILE = "import/file"
    const val IMPORT_PHOTO_ROUTE = "import/photo?collectionId={collectionId}"
    const val IMPORT_FILE_ROUTE = "import/file?collectionId={collectionId}"
    const val LEGACY_ROUTE = "legacy?collectionId={collectionId}"
    const val LEGACY_NEW_ROUTE = "legacy/new?collectionId={collectionId}"
    const val LEGACY_IMPORT_ROUTE = "legacy/import?collectionId={collectionId}"
    const val IMPORT_ROUTE = "import?collectionId={collectionId}"
    const val RECORDER_ROUTE = "recorder?collectionId={collectionId}"
    const val SCANNER_ROUTE = "scanner?collectionId={collectionId}"

    const val ITEM = "item/{id}"
    const val EDIT = "edit/{id}"
    const val VIEWER = "viewer/{id}"
    const val VIDEO = "video/{id}"
    const val PDF = "pdf/{id}"
    const val DOCUMENT = "document/{id}"
    const val EDIT_IMAGE = "edit-image/{id}"
    const val REDACT = "redact/{id}"
    const val TRANSFER_QR = "transfer-qr/{id}"
    const val NEW = "new/{type}"
    const val NEW_ROUTE = "new/{type}?collectionId={collectionId}"

    fun item(id: String): String = "item/$id"
    fun edit(id: String): String = "edit/$id"
    fun viewer(id: String): String = "viewer/$id"
    fun video(id: String): String = "video/$id"
    fun pdf(id: String): String = "pdf/$id"
    fun document(id: String): String = "document/$id"
    fun editImage(id: String): String = "edit-image/$id"
    fun redact(id: String): String = "redact/$id"
    fun transferQr(id: String): String = "transfer-qr/$id"
    fun new(type: VaultType, collectionId: String? = null): String =
        "new/${type.name}" + collectionQuery(collectionId)
    fun importPhoto(collectionId: String? = null): String =
        IMPORT_PHOTO + collectionQuery(collectionId)
    fun importFile(collectionId: String? = null): String =
        IMPORT_FILE + collectionQuery(collectionId)
    fun legacy(collectionId: String? = null): String =
        LEGACY + collectionQuery(collectionId)
    fun legacyNew(collectionId: String? = null): String =
        LEGACY_NEW + collectionQuery(collectionId)
    fun legacyImport(collectionId: String? = null): String =
        LEGACY_IMPORT + collectionQuery(collectionId)
    fun import(collectionId: String? = null): String =
        IMPORT + collectionQuery(collectionId)
    fun recorder(collectionId: String? = null): String =
        RECORDER + collectionQuery(collectionId)
    fun scanner(collectionId: String? = null): String =
        SCANNER + collectionQuery(collectionId)

    /**
     * Destination for an add sheet choice. Every choice except folder creation
     * carries the opened folder, so the new entry lands where the user started.
     * Folder creation returns null because the caller opens its dialog instead.
     */
    fun addDestination(kind: AddKind, collectionId: String?): String? = when (kind) {
        AddKind.PHOTO -> importPhoto(collectionId)
        AddKind.FILE -> importFile(collectionId)
        AddKind.NOTE -> new(VaultType.NOTE, collectionId)
        AddKind.THING -> new(VaultType.THING, collectionId)
        AddKind.SECRET -> new(VaultType.SECRET, collectionId)
        AddKind.CONTACT -> legacyNew(collectionId)
        AddKind.CONTACT_IMPORT -> import(collectionId)
        AddKind.VOICE -> recorder(collectionId)
        AddKind.SCAN -> scanner(collectionId)
        AddKind.FOLDER -> null
    }

    private fun collectionQuery(collectionId: String?): String =
        collectionId?.takeIf { it.isNotBlank() }
            ?.let { "?collectionId=${encodeQueryValue(it)}" }.orEmpty()

    // Pure percent encoding so route building stays unit testable off device.
    private fun encodeQueryValue(value: String): String = buildString {
        value.toByteArray(Charsets.UTF_8).forEach { byte ->
            val code = byte.toInt() and 0xFF
            val char = code.toChar()
            if (char in 'A'..'Z' || char in 'a'..'z' || char in '0'..'9' ||
                char == '-' || char == '_' || char == '.' || char == '~'
            ) {
                append(char)
            } else {
                append('%')
                append("0123456789ABCDEF"[code shr 4])
                append("0123456789ABCDEF"[code and 0x0F])
            }
        }
    }
    fun themeEditor(id: String?): String = "theme-editor/${id ?: "new"}"
}
