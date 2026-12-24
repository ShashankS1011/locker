package app.locker.vault

import app.locker.vault.core.ContactImport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactImportTest {

    @Test
    fun `parses a basic vcard`() {
        val result = ContactImport.parse(
            """
            BEGIN:VCARD
            VERSION:3.0
            FN:Asha Rao
            N:Rao;Asha;;;
            ORG:Example Clinic
            TITLE:Nurse
            TEL;TYPE=CELL:+91 90000 00001
            EMAIL:asha@example.com
            NOTE:Emergency contact
            END:VCARD
            """.trimIndent()
        )
        assertEquals(1, result.size)
        val c = result[0]
        assertEquals("Asha Rao", c.name)
        assertEquals("Example Clinic / Nurse", c.relationship)
        assertEquals("+91 90000 00001\nasha@example.com", c.contact)
        assertEquals("Emergency contact", c.notes)
    }

    @Test
    fun `parses multiple cards and skips empty ones`() {
        val result = ContactImport.parse(
            """
            BEGIN:VCARD
            FN:First
            TEL:111
            END:VCARD
            BEGIN:VCARD
            END:VCARD
            BEGIN:VCARD
            FN:Second
            EMAIL:second@example.com
            END:VCARD
            """.trimIndent()
        )
        assertEquals(listOf("First", "Second"), result.map { it.name })
        assertEquals("111", result[0].contact)
        assertEquals("second@example.com", result[1].contact)
    }

    @Test
    fun `joins folded lines`() {
        val result = ContactImport.parse(
            "BEGIN:VCARD\nFN:Long\n Name Here\nTEL:123\nEND:VCARD"
        )
        assertEquals(1, result.size)
        assertEquals("LongName Here", result[0].name)
    }

    @Test
    fun `falls back to structured name and unescapes values`() {
        val result = ContactImport.parse(
            """
            BEGIN:VCARD
            N:Patel;Ravi;;;
            TEL:555
            NOTE:Line one\nLine two\, with comma
            END:VCARD
            """.trimIndent()
        )
        assertEquals(1, result.size)
        assertEquals("Ravi Patel", result[0].name)
        assertTrue(result[0].notes.contains("Line two, with comma"))
        assertTrue(result[0].notes.contains("\n"))
    }

    @Test
    fun `decodes quoted printable values`() {
        val result = ContactImport.parse(
            "BEGIN:VCARD\nFN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:=E2=9C=93 Test\nTEL:42\nEND:VCARD"
        )
        assertEquals(1, result.size)
        assertEquals("\u2713 Test", result[0].name)
    }

    @Test
    fun `deduplicates identical contacts`() {
        val card = "BEGIN:VCARD\nFN:Same\nTEL:1\nEND:VCARD\n"
        assertEquals(1, ContactImport.parse(card + card).size)
    }

    @Test
    fun `ignores non vcard text`() {
        assertTrue(ContactImport.parse("hello world\nnot a contact").isEmpty())
        assertTrue(ContactImport.parse("").isEmpty())
    }

    @Test
    fun `only vcf and vcard file names are accepted`() {
        assertTrue(ContactImport.isSupportedFileName("contacts.vcf"))
        assertTrue(ContactImport.isSupportedFileName("EXPORT.VCARD"))
        assertTrue(!ContactImport.isSupportedFileName("contacts.csv"))
        assertTrue(!ContactImport.isSupportedFileName("contacts.vcf.txt"))
        assertTrue(!ContactImport.isSupportedFileName("vcf"))
    }

    @Test
    fun `preview key normalises name and contact for duplicates`() {
        val a = app.locker.vault.core.ImportedContact(" Asha Rao ", "", " +91 90000 ", "")
        val b = app.locker.vault.core.ImportedContact("asha rao", "", "+91 90000", "")
        assertEquals(ContactImport.previewKey(a), ContactImport.previewKey(b))
        assertTrue(ContactImport.previewKey(a) != ContactImport.previewKey("Asha Rao", "other"))
    }

    @Test
    fun `report counts duplicates empty cards and malformed lines`() {
        val result = ContactImport.parseDetailed(
            """
            BEGIN:VCARD
            FN:Asha Rao
            TEL:+91 90000 00001
            EMAIL:Asha@Example.com
            END:VCARD
            BEGIN:VCARD
            FN:asha rao
            EMAIL:asha@example.com
            TEL:+919000000001
            END:VCARD
            BEGIN:VCARD
            NOTE:Nothing usable
            END:VCARD
            BEGIN:VCARD
            this line has no colon
            FN:Meera Sharma
            TEL:555 0100
            END:VCARD
            """.trimIndent()
        )
        assertEquals(listOf("Asha Rao", "Meera Sharma"), result.contacts.map { it.name })
        assertEquals(1, result.duplicateCount)
        assertEquals(1, result.skippedCount)
        assertTrue(result.errors.any { it.contains("duplicate") })
        assertTrue(result.errors.any { it.contains("malformed") })
        assertTrue(result.errors.none { it.contains("Asha") })
    }

    @Test
    fun `malformed entries never hide usable contacts`() {
        val result = ContactImport.parseDetailed(
            "random preamble\n" +
                "BEGIN:VCARD\nFN:Unfinished\nTEL:111\n" +
                "BEGIN:VCARD\nFN:Kept Person\nTEL:222\nEND:VCARD\n" +
                "END:VCARD\n" +
                "BEGIN:VCARD\nFN:Missing Close\nEMAIL:close@example.com\n"
        )
        assertEquals(listOf("Kept Person", "Missing Close"), result.contacts.map { it.name })
        assertEquals(0, result.duplicateCount)
        assertTrue(result.errors.any { it.contains("unfinished") })
        assertTrue(result.errors.any { it.contains("closing line") })
        assertTrue(result.errors.any { it.contains("malformed") })
    }

    @Test
    fun `missing fields fall back without dropping the card`() {
        val result = ContactImport.parse(
            """
            BEGIN:VCARD
            TEL:+1 555 0100
            END:VCARD
            BEGIN:VCARD
            ORG:Example Clinic
            EMAIL:desk@example.com
            END:VCARD
            BEGIN:VCARD
            FN:Name Only
            END:VCARD
            BEGIN:VCARD
            N:Sharma
            TEL:333
            END:VCARD
            """.trimIndent()
        )
        assertEquals(
            listOf("Contact", "Example Clinic", "Name Only", "Sharma"),
            result.map { it.name }
        )
        assertEquals("", result[2].contact)
    }

    @Test
    fun `unicode values and crlf line endings survive parsing`() {
        val text = "\uFEFFBEGIN:VCARD\r\n" +
            "FN:मीरा शर्मा\r\n" +
            "TEL:+91 90000 00002\r\n" +
            "NOTE:Zoë and 田中\r\n" +
            "END:VCARD\r\n"
        val result = ContactImport.parse(text)
        assertEquals(1, result.size)
        assertEquals("मीरा शर्मा", result[0].name)
        assertEquals("Zoë and 田中", result[0].notes)
    }

    @Test
    fun `escaped semicolons stay inside structured fields`() {
        val result = ContactImport.parse(
            """
            BEGIN:VCARD
            N:Sharma\;Jr;Meera;;;
            TEL:444
            ADR:;;MG Road\; Block A;Pune;;;;
            END:VCARD
            """.trimIndent()
        )
        assertEquals(1, result.size)
        assertEquals("Meera Sharma;Jr", result[0].name)
        assertEquals("Address: MG Road; Block A, Pune", result[0].notes)
    }

    @Test
    fun `preview key ignores phone spacing and line order`() {
        val a = ContactImport.previewKey("Asha Rao", "+91 90000 00001\nasha@example.com")
        val b = ContactImport.previewKey("asha  rao", "ASHA@example.com\n+919000000001")
        assertEquals(a, b)
    }

    @Test
    fun `report explains files with no vcard entries`() {
        val result = ContactImport.parseDetailed("hello world\nnot a contact")
        assertTrue(result.contacts.isEmpty())
        assertEquals(listOf("No vCard entries were found."), result.errors)
    }
}
