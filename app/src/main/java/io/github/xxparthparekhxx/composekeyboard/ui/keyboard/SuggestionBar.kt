package io.github.xxparthparekhxx.composekeyboard.ui.keyboard

import android.util.Log
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.os.Build
import android.util.Size
import android.view.inputmethod.InlineSuggestion
import android.widget.FrameLayout
import androidx.core.content.ContextCompat
import io.github.xxparthparekhxx.composekeyboard.R
import io.github.xxparthparekhxx.composekeyboard.data.InlineChipSpec
import io.github.xxparthparekhxx.composekeyboard.theme.LocalKeyboardColors

/**
 * Strip above the keys showing what a gesture resolved to.
 *
 * It takes the place of the toolbar rather than adding a row of its own, so the
 * keys never shift under the user's finger mid-gesture. While the finger is
 * still down it shows the running best guess; once it lifts, the alternates
 * appear and any of them can be tapped to swap the committed word.
 *
 * The live preview arrives as a lambda rather than a value: the state behind it
 * ticks roughly every 55 ms during a gesture, and reading it here — instead of
 * in the parent — confines that recomposition to this strip instead of the
 * whole keyboard.
 */
@Composable
fun SuggestionBar(
    suggestions: List<String>,
    selectedIndex: Int,
    previewWord: () -> String?,
    isSwiping: Boolean,
    hapticEnabled: Boolean,
    onSuggestionSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onSuggestionLongPressed: (String) -> Unit = {},
    fontScale: Float = 1.0f,
    otpCode: String? = null,
    inlineSuggestions: List<InlineSuggestion> = emptyList(),
    onOtpSelected: (String) -> Unit = {},
    /** The word most recently forgotten, offered with an Undo action (M-5). */
    undoWord: String? = null,
    onUndo: () -> Unit = {}
) {
    val colors = LocalKeyboardColors.current
    val view = androidx.compose.ui.platform.LocalView.current

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(colors.headerBackground)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isSwiping) {
            val preview = previewWord()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = preview ?: "",
                    color = colors.indicator,
                    fontSize = (19.5 * fontScale).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            return@Row
        }

        // The OTP and autofill chips matter more than an undo offer (R2-M2).
        val chipsShowing = !otpCode.isNullOrEmpty() ||
            (inlineSuggestions.isNotEmpty() && Build.VERSION.SDK_INT >= 30)
        undoWord?.takeUnless { chipsShowing }?.let { word ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.suggestion_removed, word),
                        color = colors.keyTextColor,
                        fontSize = (14 * fontScale).sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clickable {
                                if (hapticEnabled) {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                }
                                onUndo()
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.action_undo),
                            color = colors.indicator,
                            fontSize = (14 * fontScale).sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            return@Row
        }

        val showOtp = !otpCode.isNullOrEmpty()
        val showInline = inlineSuggestions.isNotEmpty() && Build.VERSION.SDK_INT >= 30
        if (showOtp || showInline) {
            if (showInline) {
                inlineSuggestions.forEach { suggestion ->
                    InlineSuggestionChip(
                        suggestion = suggestion,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                }
            }
            if (showOtp) {
                val code = otpCode
                val otpDesc = stringResource(R.string.desc_otp, code)
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.actionKeyBackground)
                        .semantics {
                            role = Role.Button
                            contentDescription = otpDesc
                        }
                        .clickable {
                            if (hapticEnabled) {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                            onOtpSelected(code)
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.otp_paste, code),
                        color = colors.actionKeyTextColor,
                        fontSize = (16 * fontScale).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            if (suggestions.isEmpty()) return@Row
        }

        // What fits is decided from the measured text, not from an even split of
        // the strip: with six equal cells a long word was cut to "…", and a
        // suggestion that cannot be read is no suggestion (the tail is dropped
        // instead, so the first words keep their place and their index).
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxHeight()) {
            val density = LocalDensity.current
            val measurer = rememberTextMeasurer()
            val widths = remember(suggestions, fontScale, density) {
                val style = TextStyle(fontSize = (18 * fontScale).sp, fontWeight = FontWeight.Bold)
                suggestions.map { word ->
                    with(density) {
                        measurer.measure(word, style, maxLines = 1).size.width.toDp().value +
                            SuggestionFit.CELL_PADDING_DP
                    }
                }
            }
            val shown = SuggestionFit.count(widths, maxWidth.value)
            Row(modifier = Modifier.fillMaxSize()) {
                for (index in 0 until shown) {
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterVertically)
                                .width(SuggestionFit.DIVIDER_DP.dp)
                                .height(22.dp)
                                .background(colors.keyTextColor.copy(alpha = 0.15f))
                        )
                    }
                    SuggestionCell(
                        word = suggestions[index],
                        isSelected = index == selectedIndex,
                        hapticEnabled = hapticEnabled,
                        fontScale = fontScale,
                        onClick = { onSuggestionSelected(index) },
                        onLongClick = { onSuggestionLongPressed(suggestions[index]) },
                        // Room left over is shared in proportion to the words.
                        modifier = Modifier.weight(widths[index].coerceAtLeast(1f))
                    )
                }
            }
        }
    }
}

/**
 * How many of the strip's suggestions fit without being cut. Pure arithmetic
 * over measured widths, so it can be tested without a screen.
 */
internal object SuggestionFit {
    /** A cell's horizontal padding (4 dp each side), added to its text. */
    const val CELL_PADDING_DP = 8f

    /** The divider drawn between two cells. */
    const val DIVIDER_DP = 1f

    /**
     * The longest prefix of [cellWidths] (text plus padding, in dp) that fits
     * in [availableDp] with its dividers. The first suggestion always shows, cut
     * if it must be: a strip with one cut word beats an empty one.
     */
    fun count(cellWidths: List<Float>, availableDp: Float): Int {
        var used = 0f
        var count = 0
        for ((index, width) in cellWidths.withIndex()) {
            val needed = width + if (index > 0) DIVIDER_DP else 0f
            if (index > 0 && used + needed > availableDp) break
            used += needed
            count++
        }
        return count
    }
}

@Composable
private fun SuggestionCell(
    word: String,
    isSelected: Boolean,
    hapticEnabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: () -> Unit = {},
    fontScale: Float = 1.0f
) {
    val colors = LocalKeyboardColors.current
    val view = androidx.compose.ui.platform.LocalView.current
    val suggestionDesc = stringResource(R.string.desc_suggestion, word)

    Box(
        modifier = modifier
            .fillMaxHeight()
            .semantics {
                role = Role.Button
                contentDescription = suggestionDesc
            }
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(6.dp))
            // Holding a word teaches the keyboard to stop offering it (B3);
            // the haptic for that comes from the screen, which owns the setting.
            .combinedClickable(
                onClick = {
                    if (hapticEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    }
                    onClick()
                },
                onLongClick = onLongClick
            )
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = word,
            color = if (isSelected) colors.indicator else colors.keyTextColor,
            fontSize = (18 * fontScale).sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun InlineSuggestionChip(
    suggestion: InlineSuggestion,
    modifier: Modifier = Modifier
) {
    if (Build.VERSION.SDK_INT < 30) return
    AndroidView(
        modifier = modifier
            .height(InlineChipSpec.HEIGHT_DP.dp)
            .widthIn(max = InlineChipSpec.MAX_WIDTH_DP.dp),
        factory = { context ->
            FrameLayout(context)
        },
        update = { host ->
            if (host.tag === suggestion) return@AndroidView
            host.tag = suggestion
            host.removeAllViews()
            // inflate() throws unless the size fits the suggestion's own spec,
            // which is in pixels and may not be ours (e.g. augmented autofill
            // after a density change). This runs on attach, before layout, so
            // the host's own size is still 0. Take the size from the spec.
            val spec = suggestion.info.inlinePresentationSpec
            // WRAP_CONTENT is explicitly supported per dimension by inflate();
            // the chip then fits its content instead of filling the max width.
            val size = Size(ViewGroup.LayoutParams.WRAP_CONTENT, spec.maxSize.height)
            try {
                suggestion.inflate(
                    host.context,
                    size,
                    ContextCompat.getMainExecutor(host.context)
                ) { content ->
                    // inflate() is asynchronous; a newer inline suggestion may
                    // have replaced this one before the callback reaches Main.
                    if (host.tag !== suggestion) return@inflate
                    host.removeAllViews()
                    if (content != null) {
                        host.addView(
                            content,
                            FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.WRAP_CONTENT,
                                FrameLayout.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                }
            } catch (e: IllegalArgumentException) {
                // A throw here happens mid-attach and leaves the Compose tree
                // half-built; the IME then crash-loops on every show. Drop the
                // chip instead.
                Log.w("ComposeKeyboard", "Inline suggestion rejected size $size", e)
            }
        }
    )
}
