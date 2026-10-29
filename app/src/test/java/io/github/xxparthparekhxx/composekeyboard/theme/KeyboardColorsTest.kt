package io.github.xxparthparekhxx.composekeyboard.theme

import androidx.compose.ui.graphics.Color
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
}
