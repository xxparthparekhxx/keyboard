package io.github.xxparthparekhxx.composekeyboard.ui.app

import android.provider.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * U2: after the system stops showing the mic permission dialog, the setup
 * screen has to offer system settings instead of a button that does nothing.
 * The decision is a pure function and the "asked before" record is a small
 * SharedPreferences entry, so both can be tested here; the dialog and the
 * settings jump themselves need a device (see the wave report).
 */
@RunWith(RobolectricTestRunner::class)
class VoiceSetupScreenTest {

    private val context = RuntimeEnvironment.getApplication()

    @Test
    fun granted_showsNoPermissionButton() {
        assertEquals(VoiceMicAction.Allowed, micAction(true, false, false))
        assertEquals(VoiceMicAction.Allowed, micAction(true, true, false))
        assertEquals(VoiceMicAction.Allowed, micAction(true, false, true))
        assertEquals(VoiceMicAction.Allowed, micAction(true, true, true))
    }

    @Test
    fun freshInstall_asksWithTheSystemDialog() {
        // Before the first request the rationale flag is false as well, so only
        // the "asked before" record separates a fresh install from a permanent
        // denial (U2).
        assertEquals(VoiceMicAction.AllowMic, micAction(false, false, false))
        assertEquals(VoiceMicAction.AllowMic, micAction(false, false, true))
    }

    @Test
    fun deniedOnce_stillAsksThroughTheDialog() {
        assertEquals(VoiceMicAction.AllowMic, micAction(false, true, true))
    }

    @Test
    fun deniedForGood_opensAppSettings() {
        // Two denials on Android 11+, or "Don't ask again" before it: the
        // request returns denied without showing anything.
        assertEquals(VoiceMicAction.OpenAppSettings, micAction(false, true, false))
    }

    @Test
    fun askedFlag_startsUnsetAndStaysSet() {
        assertFalse(MicPermissionAsked.isSet(context))

        MicPermissionAsked.mark(context)

        assertTrue(MicPermissionAsked.isSet(context))
    }

    @Test
    fun appSettingsIntent_opensThisAppsDetailsPage() {
        val intent = appSettingsIntent(context)

        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
        assertEquals("package:${context.packageName}", intent.dataString)
    }
}
