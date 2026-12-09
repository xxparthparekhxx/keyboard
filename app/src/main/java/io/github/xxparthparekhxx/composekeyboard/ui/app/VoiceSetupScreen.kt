package io.github.xxparthparekhxx.composekeyboard.ui.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.xxparthparekhxx.composekeyboard.R
import io.github.xxparthparekhxx.composekeyboard.input.voice.VoiceInputController
import io.github.xxparthparekhxx.composekeyboard.input.voice.WhisperAbi
import io.github.xxparthparekhxx.composekeyboard.input.voice.WhisperModelState
import io.github.xxparthparekhxx.composekeyboard.input.voice.WhisperModelStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Snapshot of everything voice typing needs, shared by the Settings row and the setup page. */
internal data class VoiceStatus(
    /** null while the native-library probe is still running off the main thread. */
    val supported: Boolean?,
    val hasMic: Boolean,
    val model: WhisperModelState
) {
    val ready: Boolean get() = supported == true && hasMic && model is WhisperModelState.Ready
}

/**
 * Mic permission and model state, re-read on every resume so the status is
 * right after the user comes back from system settings.
 */
@Composable
internal fun rememberVoiceStatus(): VoiceStatus {
    val context = LocalContext.current
    val store = remember { WhisperModelStore.getInstance(context) }
    val modelState by store.state.collectAsState()
    var hasMic by remember { mutableStateOf(hasMicPermission(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasMic = hasMicPermission(context)
                store.refresh()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // Probe the native library off the main thread: WhisperAbi.isSupported()
    // does a blocking dlopen that must not run during composition. Show nothing
    // voice-specific until the result is known.
    val supported by produceState<Boolean?>(initialValue = null) {
        value = withContext(Dispatchers.IO) { WhisperAbi.isSupported() }
    }
    return VoiceStatus(
        supported = supported,
        hasMic = hasMic,
        model = modelState
    )
}

private fun hasMicPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

/** Detail page: the two setup steps for voice typing, in order. */
@Composable
fun VoiceSetupScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember { WhisperModelStore.getInstance(context) }
    val scope = rememberCoroutineScope()
    val status = rememberVoiceStatus()
    // The native-library probe runs off the main thread; until it is known
    // whether this device supports Whisper, show nothing voice-specific.
    val supported = status.supported ?: return Unit
    val activity = LocalActivity.current
    // Whether the mic permission has been asked for before. Before the first
    // request the rationale flag is false too, so a fresh install would
    // otherwise look like a permanent denial (U2).
    var hasAsked by remember { mutableStateOf(MicPermissionAsked.isSet(context)) }
    var rationaleAvailable by remember(activity) {
        mutableStateOf(shouldShowMicRationale(activity))
    }
    fun markAsked() {
        hasAsked = true
        MicPermissionAsked.mark(context)
    }
    fun refreshRationale() {
        val rationale = shouldShowMicRationale(activity)
        rationaleAvailable = rationale
        // If Android offers a rationale, the system already recorded a denial
        // (including via CompanionApp's own launcher when opened from the keyboard).
        if (rationale) markAsked()
    }
    // An observer added to a resumed screen gets ON_RESUME at once, so this
    // also records a denial made before the page was first shown.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshRationale()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // The permission dialog pauses the activity, so the resume re-read in
    // rememberVoiceStatus picks up the answer.
    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        markAsked()
        refreshRationale()
    }
    val hasMic = status.hasMic
    val ready = status.ready
    val permissionAction = micAction(hasMic, hasAsked, rationaleAvailable)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
    ) {
        item {
            CompanionCard(
                containerColor = if (ready) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsIcon(
                        icon = if (supported) Icons.Default.Mic else Icons.Default.MicOff,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = stringResource(R.string.voice_engine_line),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = when {
                        !supported -> stringResource(R.string.set_voice_unsupported)
                        ready -> stringResource(R.string.set_voice_ready)
                        else -> stringResource(R.string.set_voice_intro)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (supported) {
            item {
                SettingsGroup(title = stringResource(R.string.set_voice_step_mic)) {
                    SetupStepTile(
                        icon = Icons.Default.Mic,
                        title = stringResource(R.string.voice_permission_title),
                        body = when {
                            hasMic -> stringResource(R.string.set_mic_allowed)
                            permissionAction == VoiceMicAction.OpenAppSettings ->
                                stringResource(R.string.voice_permission_denied_body)
                            else -> stringResource(R.string.voice_permission_body)
                        },
                        done = hasMic,
                        action = when (permissionAction) {
                            VoiceMicAction.Allowed -> null
                            VoiceMicAction.AllowMic -> {
                                {
                                    Button(
                                        onClick = {
                                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    ) {
                                        Text(stringResource(R.string.voice_allow_mic))
                                    }
                                }
                            }
                            VoiceMicAction.OpenAppSettings -> {
                                {
                                    Button(onClick = { context.startActivity(appSettingsIntent(context)) }) {
                                        Text(stringResource(R.string.voice_settings_action))
                                    }
                                }
                            }
                        }
                    )
                }
            }

            item {
                SettingsGroup(title = stringResource(R.string.set_voice_step_model)) {
                    ModelStepTile(
                        model = status.model,
                        isMetered = remember(status.model) { store.isActiveNetworkMetered() },
                        onDownload = { VoiceInputController.getInstance(context).downloadModel() },
                        onCancel = { store.cancelDownload() },
                        onDelete = { scope.launch { store.delete() } }
                    )
                }
            }
        }
    }
}

@Composable
private fun ModelStepTile(
    model: WhisperModelState,
    isMetered: Boolean,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    when (model) {
        is WhisperModelState.Ready -> SetupStepTile(
            icon = Icons.Default.CloudDownload,
            title = stringResource(R.string.set_model_title),
            body = stringResource(R.string.set_model_installed),
            done = true,
            action = {
                OutlinedButton(onClick = onDelete) {
                    Text(stringResource(R.string.set_model_delete))
                }
            }
        )
        is WhisperModelState.Downloading -> SetupStepTile(
            icon = Icons.Default.CloudDownload,
            title = stringResource(R.string.voice_downloading_title),
            body = stringResource(R.string.voice_downloading_body, (model.fraction * 100).toInt()),
            done = false,
            extra = {
                LinearProgressIndicator(
                    progress = { model.fraction },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            action = {
                TextButton(onClick = onCancel) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
        is WhisperModelState.Missing, is WhisperModelState.Failed -> SetupStepTile(
            icon = Icons.Default.CloudDownload,
            title = stringResource(R.string.voice_download_title),
            body = if (isMetered) {
                stringResource(R.string.voice_download_body_metered)
            } else {
                stringResource(R.string.voice_download_body)
            },
            done = false,
            extra = if (model is WhisperModelState.Failed) {
                {
                    Text(
                        text = stringResource(model.messageRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                null
            },
            action = {
                Button(onClick = onDownload) {
                    Text(stringResource(R.string.voice_download_action))
                }
            }
        )
    }
}

/** Which microphone action the voice setup screen should show. */
internal enum class VoiceMicAction {
    /** The mic permission is granted. */
    Allowed,
    /** Ask the user to grant it via the system dialog. */
    AllowMic,
    /** The dialog will no longer appear; send the user to system settings. */
    OpenAppSettings
}

/**
 * Pure decision logic for [VoiceMicAction], so it can be tested without the
 * UI or a device (U2). A fresh install shows "Allow microphone"; once the
 * request has been made and the system will no longer show the rationale
 * dialog, requestPermission() returns denied without a dialog, so the screen
 * offers "Open app settings" instead of a button that does nothing.
 */
internal fun micAction(hasMic: Boolean, hasAsked: Boolean, rationaleAvailable: Boolean): VoiceMicAction =
    when {
        hasMic -> VoiceMicAction.Allowed
        hasAsked && !rationaleAvailable -> VoiceMicAction.OpenAppSettings
        else -> VoiceMicAction.AllowMic
    }

/** This app's entry in system settings, where a denied permission can be granted. */
internal fun appSettingsIntent(context: Context): Intent =
    Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    )

private fun shouldShowMicRationale(activity: Activity?): Boolean =
    activity != null &&
        ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)

/**
 * Remembers that the microphone permission has been asked for at least once.
 * `shouldShowRequestPermissionRationale` is also false before the first
 * request, so without this flag a fresh install would jump straight to "Open
 * app settings" (U2).
 */
internal object MicPermissionAsked {
    private const val PREFS = "voice_setup_prefs"
    private const val KEY = "mic_permission_asked"

    fun isSet(context: Context): Boolean = prefs(context).getBoolean(KEY, false)

    fun mark(context: Context) {
        prefs(context).edit { putBoolean(KEY, true) }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
