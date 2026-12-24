package app.locker.vault

import app.locker.vault.core.FolderCreation
import app.locker.vault.data.VaultItem
import app.locker.vault.data.VaultType
import app.locker.vault.ui.navigation.Routes
import app.locker.vault.ui.screens.home.AddKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderCreationTest {

    @Test
    fun folderNameIsTrimmedAndBlankInputIsRejected() {
        assertEquals("Receipts 2026", FolderCreation.normalizedName("  Receipts 2026  "))
        assertNull(FolderCreation.normalizedName(""))
        assertNull(FolderCreation.normalizedName("   "))
    }

    @Test
    fun newItemLandsInTheOpenedFolder() {
        assertEquals(listOf("folder-a"), FolderCreation.collectionIds("folder-a"))
        assertEquals("folder-a", FolderCreation.contactCollectionId("folder-a"))
    }

    @Test
    fun missingOrBlankFolderKeepsNewEntriesUnfiled() {
        assertEquals(emptyList<String>(), FolderCreation.collectionIds(null))
        assertEquals(emptyList<String>(), FolderCreation.collectionIds(""))
        assertEquals(emptyList<String>(), FolderCreation.collectionIds("   "))
        assertNull(FolderCreation.contactCollectionId(null))
        assertNull(FolderCreation.contactCollectionId("   "))
    }

    @Test
    fun membershipAndUnfiledRulesMatchExistingItems() {
        val inFolder = VaultItem(
            id = "demo-in-folder",
            type = VaultType.NOTE,
            title = "Demo note",
            collectionIds = listOf("folder-a", "folder-b")
        )
        val unfiled = VaultItem(
            id = "demo-unfiled",
            type = VaultType.NOTE,
            title = "Demo loose note"
        )
        assertTrue(FolderCreation.belongsTo(inFolder.collectionIds, "folder-a"))
        assertFalse(FolderCreation.belongsTo(inFolder.collectionIds, "folder-c"))
        assertFalse(FolderCreation.belongsTo(inFolder.collectionIds, ""))
        assertFalse(FolderCreation.isUnfiled(inFolder.collectionIds))
        assertTrue(FolderCreation.isUnfiled(unfiled.collectionIds))
        assertFalse(FolderCreation.belongsTo(unfiled.collectionIds, "folder-a"))
    }

    @Test
    fun everyAddChoiceCarriesTheOpenedFolder() {
        val folder = "folder-a"
        val expected = mapOf(
            AddKind.PHOTO to "import/photo?collectionId=folder-a",
            AddKind.FILE to "import/file?collectionId=folder-a",
            AddKind.NOTE to "new/NOTE?collectionId=folder-a",
            AddKind.THING to "new/THING?collectionId=folder-a",
            AddKind.SECRET to "new/SECRET?collectionId=folder-a",
            AddKind.CONTACT to "legacy/new?collectionId=folder-a",
            AddKind.CONTACT_IMPORT to "import?collectionId=folder-a",
            AddKind.VOICE to "recorder?collectionId=folder-a",
            AddKind.SCAN to "scanner?collectionId=folder-a"
        )
        expected.forEach { (kind, route) ->
            assertEquals(route, Routes.addDestination(kind, folder))
        }
        // Folder creation opens a dialog in place instead of navigating.
        assertNull(Routes.addDestination(AddKind.FOLDER, folder))
        assertEquals(AddKind.entries.size, expected.size + 1)
    }

    @Test
    fun addChoicesFromHomeStayUnfiled() {
        assertEquals("new/NOTE", Routes.addDestination(AddKind.NOTE, null))
        assertEquals("recorder", Routes.addDestination(AddKind.VOICE, null))
        assertEquals("scanner", Routes.addDestination(AddKind.SCAN, ""))
        assertEquals("legacy/new", Routes.addDestination(AddKind.CONTACT, null))
        assertEquals("import", Routes.addDestination(AddKind.CONTACT_IMPORT, null))
        assertNull(Routes.addDestination(AddKind.FOLDER, null))
    }

    @Test
    fun folderIdIsEncodedInRoutes() {
        assertEquals(
            "recorder?collectionId=folder%20a%2Fb",
            Routes.recorder("folder a/b")
        )
        assertEquals("legacy?collectionId=folder-a", Routes.legacy("folder-a"))
        assertEquals("legacy/import", Routes.legacyImport(null))
    }
}
