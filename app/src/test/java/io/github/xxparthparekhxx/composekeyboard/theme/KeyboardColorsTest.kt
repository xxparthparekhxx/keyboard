package io.github.xxparthparekhxx.composekeyboard.theme

import androidx.compose.ui.graphics.Color
import io.github.xxparthparekhxx.composekeyboard.data.CustomThemeColors
import io.github.xxparthparekhxx.composekeyboard.data.KeyboardThemeType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardColorsTest {

    private fun colors(background: Color, keyBackground: Color, action: Color) = KeyboardColors(
        background = background,
        keyBackground = keyBackground,
        keyTextColor = Color.White,
        accentKeyBackground = keyBackground,
        accentKeyTextColor = Color.White,
        actionKeyBackground = action,
        actionKeyTextColor = Color.White,
        headerBackground = background,
        headerIconColor = Color.White,
        keyShadow = Color.Black,
        popupBackground = keyBackground,
        popupTextColor = Color.White,
        spaceBarText = Color.White
    )

    @Test
    fun darkSlateIndicator_standsOutFromBoardAndKeys() {
        // Dark Slate: the action colour is 1.3:1 against the board.
        val slate = colors(DarkBg, DarkKeyBg, DarkActionKeyBg)
        assertTrue(contrastRatio(slate.indicator, slate.background) >= MIN_INDICATOR_CONTRAST)
        assertTrue(contrastRatio(slate.indicator, slate.keyBackground) >= MIN_INDICATOR_CONTRAST)
    }

    @Test
    fun lightThemeIndicator_darkensInsteadOfLightening() {
        val light = colors(Color(0xFFF1F3F4), Color.White, Color(0xFFE8EAED))
        assertTrue(contrastRatio(light.indicator, light.background) >= MIN_INDICATOR_CONTRAST)
        assertTrue(light.indicator.red < light.actionKeyBackground.red)
    }

    @Test
    fun actionColourThatAlreadyContrasts_isKept() {
        val vivid = colors(Color.Black, Color(0xFF111111), Color(0xFFFFD54F))
        assertTrue(vivid.indicator == vivid.actionKeyBackground)
    }

    @Test
    fun customTheme_headerIconsAndSpaceLabelReadOnTheirOwnSurfaces() {
        // U3: white board, white keys and a dark accent. The accent text is
        // derived as white for the dark accent, which used to colour the header
        // icons (on the white board) and the Space label (on the white keys).
        val custom = buildKeyboardColors(
            KeyboardThemeType.CUSTOM,
            CustomThemeColors(
                background = 0xFFFFFFFF,
                keyBackground = 0xFFFFFFFF,
                keyTextColor = 0xFF000000,
                accentKeyBackground = 0xFF3B3B3B,
                accentKeyTextColor = 0xFFFFFFFF,
                actionKeyBackground = 0xFF6366F1,
                actionKeyTextColor = 0xFFFFFFFF
            )
        )
        assertTrue(contrastRatio(custom.headerIconColor, custom.background) >= 3f)
        assertTrue(custom.spaceBarText.alpha == 1f)
        assertTrue(contrastRatio(custom.spaceBarText, custom.keyBackground) >= 4.5f)
    }

    @Test
    fun customTheme_keepsTheAccentTextWhereItIsAlreadyReadable() {
        // The default custom palette: its accent text reads on both the board
        // and the keys, so the header and Space label keep it.
        val defaults = CustomThemeColors()
        val custom = buildKeyboardColors(KeyboardThemeType.CUSTOM, defaults)
        assertEquals(Color(defaults.accentKeyTextColor), custom.headerIconColor)
        assertEquals(Color(defaults.accentKeyTextColor), custom.spaceBarText)
    }
}
