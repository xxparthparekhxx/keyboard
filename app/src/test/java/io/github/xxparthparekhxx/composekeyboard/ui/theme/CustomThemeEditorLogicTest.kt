package io.github.xxparthparekhxx.composekeyboard.ui.theme

import io.github.xxparthparekhxx.composekeyboard.data.CustomThemeColors
import io.github.xxparthparekhxx.composekeyboard.data.KeyboardThemeType
import io.github.xxparthparekhxx.composekeyboard.theme.buildKeyboardColors
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The custom-theme editor's contrast warning. */
class CustomThemeEditorLogicTest {

    @Test
    fun defaultPalette_showsNoWarning() {
        assertFalse(showsContrastWarning(buildKeyboardColors(KeyboardThemeType.CUSTOM, CustomThemeColors())))
    }

    @Test
    fun unreadableHeaderOnTheBoard_showsTheWarning() {
        // U3: a mid-grey board where neither white nor near-black header icons
        // reach 4.5:1, while key text and Enter are fine.
        val colors = buildKeyboardColors(
            KeyboardThemeType.CUSTOM,
            CustomThemeColors(
                background = 0xFF808080,
                keyBackground = 0xFF000000,
                keyTextColor = 0xFFFFFFFF,
                accentKeyBackground = 0xFF000000,
                accentKeyTextColor = 0xFFFFFFFF,
                actionKeyBackground = 0xFF000000,
                actionKeyTextColor = 0xFFFFFFFF
            )
        )
        assertTrue(showsContrastWarning(colors))
    }

    @Test
    fun unreadableSpaceLabelOnTheKeys_showsTheWarning() {
        val colors = buildKeyboardColors(
            KeyboardThemeType.CUSTOM,
            CustomThemeColors(
                background = 0xFF000000,
                keyBackground = 0xFF808080,
                keyTextColor = 0xFF000000,
                accentKeyBackground = 0xFF000000,
                accentKeyTextColor = 0xFFFFFFFF,
                actionKeyBackground = 0xFF000000,
                actionKeyTextColor = 0xFFFFFFFF
            )
        )
        assertTrue(showsContrastWarning(colors))
    }
}
