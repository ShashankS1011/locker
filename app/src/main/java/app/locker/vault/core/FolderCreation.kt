package app.locker.vault.core

/**
 * Pure folder membership rules shared by folder creation and by every item creation
 * flow that starts inside an opened folder. Items keep their folder ids inside the
 * existing encrypted payload, so these helpers never touch storage or crypto.
 */
object FolderCreation {

    /** Trimmed folder name, or null when the input is blank and cannot be saved. */
    fun normalizedName(raw: String): String? = raw.trim().takeIf { it.isNotEmpty() }

    /**
     * Folder ids for a newly created item. A missing or blank folder keeps the item
     * unfiled, matching items created before folders existed.
     */
    fun collectionIds(collectionId: String?): List<String> =
        listOfNotNull(contactCollectionId(collectionId))

    /** Folder id for a newly created contact, or null when it stays unfiled. */
    fun contactCollectionId(collectionId: String?): String? =
        collectionId?.takeIf { it.isNotBlank() }

    /** True when [collectionIds] places an item inside the folder [collectionId]. */
    fun belongsTo(collectionIds: List<String>, collectionId: String): Boolean =
        collectionId.isNotBlank() && collectionId in collectionIds

    /** True when an item belongs to no folder and belongs in the unfiled list. */
    fun isUnfiled(collectionIds: List<String>): Boolean = collectionIds.isEmpty()
}
