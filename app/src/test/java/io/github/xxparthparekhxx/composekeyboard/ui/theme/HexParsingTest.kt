package io.github.xxparthparekhxx.composekeyboard.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HexParsingTest {

    @Test
    fun rgbThreeDigitIsExpanded() {
        assertEquals(Color(0xFF112233), Color(parseHexColor("#123")!!))
    }

    @Test
    fun rrggbbIsOpaque() {
        assertEquals(Color(0xFF112233), Color(parseHexColor("#112233")!!))
    }

    @Test
    fun aarrggbbIsForcedOpaque() {
        assertEquals(Color(0xFF112233), Color(parseHexColor("#80112233")!!))
        assertEquals(Color(0xFF112233), Color(parseHexColor("#00112233")!!))
    }

    @Test
    fun zeroXPrefixIsAccepted() {
        assertEquals(Color(0xFF112233), Color(parseHexColor("0x112233")!!))
        assertEquals(Color(0xFF112233), Color(parseHexColor("0X112233")!!))
    }

    @Test
    fun hashAndZeroXAreOptional() {
        assertEquals(Color(0xFF112233), Color(parseHexColor("112233")!!))
    }

    @Test
    fun invalidInputReturnsNull() {
        assertNull(parseHexColor(""))
        assertNull(parseHexColor("#"))
        assertNull(parseHexColor("#12"))
        assertNull(parseHexColor("#12345"))
        assertNull(parseHexColor("#1122334"))
        assertNull(parseHexColor("#GGGGGG"))
        assertNull(parseHexColor("0xGGGG"))
        assertNull(parseHexColor("notacolor"))
    }
}
