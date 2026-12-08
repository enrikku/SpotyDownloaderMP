package com.enrikku.spotydownloadermp.domain

import org.junit.Assert.assertEquals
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
}
