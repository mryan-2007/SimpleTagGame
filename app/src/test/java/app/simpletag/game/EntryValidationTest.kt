package app.simpletag.game

import app.simpletag.game.navigation.EntryValidation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryValidationTest {
    @Test
    fun acceptsTrimmedNicknamesIncludingUnicode() {
        assertEquals("Red Fox", EntryValidation.nickname("  Red Fox  "))
        val unicode = "🚩".repeat(20)
        assertEquals(unicode, EntryValidation.nickname(unicode))
    }

    @Test
    fun rejectsBlankLongOrControlCharacterNicknames() {
        listOf(" ", "X".repeat(21), "Red\nFox", "Red\u0000Fox").forEach {
            assertNull(EntryValidation.nickname(it))
        }
    }

    @Test
    fun normalizesAnAsciiRoomCode() {
        assertEquals("A2B7", EntryValidation.roomCode(" a2b7 "))
        assertEquals("0000", EntryValidation.roomCode("0000"))
        assertEquals("IJKL", EntryValidation.roomCode("ijkl"))
    }

    @Test
    fun rejectsWrongLengthWhitespaceAndNonAsciiCodes() {
        listOf("", "ABC", "ABCDE", "A B7", "A-B7", "Å2B7", "Ａ2B7", "ß123").forEach {
            assertNull(EntryValidation.roomCode(it))
        }
    }
}
