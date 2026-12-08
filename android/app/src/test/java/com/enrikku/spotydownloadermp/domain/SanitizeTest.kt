package com.enrikku.spotydownloadermp.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SanitizeTest {
    private fun check(cases: List<Pair<String, String>>) =
        cases.forEach { (input, expected) -> assertEquals("sanitize(\"$input\")", expected, FileNames.sanitize(input)) }

    @Test
    fun replacesInvalidCharacters() = check(
        listOf(
            "AC/DC" to "AC_DC",
            "What?" to "What_",
            "a:b*c\"d<e>f|g\\h" to "a_b_c_d_e_f_g_h",
            "  Hola  " to "Hola",
            "Mr." to "Mr",
            "Album... " to "Album",
            "100% Pure" to "100% Pure",
            "Tab\there" to "Tab_here",
        ),
    )

    @Test
    fun emptyResultBecomesUnderscore() = check(listOf("" to "_", "   " to "_", "..." to "_"))

    @Test
    fun avoidsWindowsReservedNames() = check(
        listOf(
            "CON" to "_CON",
            "nul" to "_nul",
            "COM1" to "_COM1",
            "LPT9.mp3" to "_LPT9.mp3",
            "Console" to "Console",
            "COM10" to "COM10",
        ),
    )

    @Test
    fun veryLongNamesAreCutToFitTheFileSystem() {
        val title = "The Long One - Comprising of ‘You Never Give Me Your Money’, ’Sun King’/’Mean Mr Mustard’, " +
            "‘Her Majesty’, ‘Polythene Pam’/’She Came In Through The Bathroom Window’, ’Golden Slumbers’/ " +
            "’Carry That Weight’, ’The End’"
        val name = FileNames.sanitize(title)
        assertTrue(name.toByteArray(Charsets.UTF_8).size <= FileNames.MAX_NAME_BYTES)
        assertTrue(name.startsWith("The Long One - Comprising of ‘You Never Give Me Your Money’"))
        // Los nombres normales no cambian
        assertEquals("Her Majesty - Remastered 2009", FileNames.sanitize("Her Majesty - Remastered 2009"))
    }

    @Test
    fun cuttingNeverSplitsACharacter() {
        val name = FileNames.sanitize("ñ".repeat(150) + "🎵".repeat(10))
        assertEquals(FileNames.MAX_NAME_BYTES, name.toByteArray(Charsets.UTF_8).size)
        assertTrue(name.all { it == 'ñ' })
    }
}
