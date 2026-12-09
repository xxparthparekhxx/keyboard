package io.github.xxparthparekhxx.composekeyboard.data

import android.text.InputType
import android.view.inputmethod.EditorInfo

/**
 * SMS / email one-time-passcode detection, matching what Gboard surfaces as
 * an OTP chip above the keys.
 *
 * The IME never reads SMS itself. Codes arrive through:
 *  - Autofill inline suggestions (`smsOTPCode` / `oneTimeCode` hints)
 *  - the clipboard, when the user (or the SMS app) copied a short numeric code
 */
object OtpCodes {

    /** Autofill hint strings used by Android, Web, and androidx.autofill. */
    private val OTP_HINTS = setOf(
        "smsOTPCode",
        "emailOTPCode",
        "2faAppOTPCode",
        "oneTimeCode",
        "sms_otp",
        "otpCode",
        "otp",
        "2fa"
    )

    /**
     * Words that mark a field hint or a copied snippet as an OTP prompt.
     * `code` alone is deliberately included: a copied SMS body is only offered
     * as a code when it says so ("Your code is 123456"), which is what keeps
     * plain phone numbers and IDs out of the chip.
     */
    private val HINT_TEXT = Regex(
        """\b(otp|2fa|2-fa|one[-\s]?time|verif(?:y|ication)|security code|auth(?:entication)? code|code)\b""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Phrases that only a one-time-code message uses. Stricter than
     * [HINT_TEXT]: a bare "code" also appears in "zip code 94110" or "error
     * code 4031", which must still reach clipboard history, and so does
     * "code is" ("the error code is 4031") unless it is "your … code is".
     */
    private val STRONG_OTP_TEXT = Regex(
        """\b(otp|2fa|2-fa|one[-\s]?time|pass ?code|verification code|security code|""" +
            """auth(?:entication)? code|log[-\s]?in code|sign[-\s]?in code|""" +
            """your\b[^.\n]{0,30}?\bcode is|is your\b[^.\n]{0,40}?\bcode)\b""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Three SMS segments. The strong-signal requirement, not the length, is
     * what keeps ordinary text out, so this only bounds the scan.
     */
    private const val MAX_OTP_CLIP_CHARS = 480

    private val STANDALONE_CODE = Regex("""^\d{4,8}$""")
    private val EMBEDDED_CODE = Regex("""(?<!\d)(\d{4,8})(?!\d)""")

    fun matchesField(
        inputType: Int,
        autofillHints: Array<String>?,
        hintText: CharSequence?,
        variationExtra: CharSequence? = null
    ): Boolean {
        if (autofillHints != null) {
            for (hint in autofillHints) {
                val key = hint.trim()
                if (key.isNotEmpty() && (key in OTP_HINTS || key.contains("otp", ignoreCase = true) ||
                        key.contains("oneTimeCode", ignoreCase = true))
                ) {
                    return true
                }
            }
        }
        val combined = buildString {
            if (!hintText.isNullOrBlank()) append(hintText).append(' ')
            if (!variationExtra.isNullOrBlank()) append(variationExtra)
        }
        if (combined.isNotEmpty() && HINT_TEXT.containsMatchIn(combined)) return true

        // Number fields that also ask for no suggestions are very often PIN/OTP
        // entry. Password-number (PIN) is handled separately by FieldInputKind.
        val klass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        if (klass == InputType.TYPE_CLASS_NUMBER &&
            variation != InputType.TYPE_NUMBER_VARIATION_PASSWORD &&
            inputType and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS != 0
        ) {
            return true
        }
        return false
    }

    fun isOtpField(info: EditorInfo): Boolean =
        matchesField(
            inputType = info.inputType,
            // EditorInfo.autofillHints does not exist on the platform, so the
            // reflection that used to read it is gone: autofill hints are no
            // longer a signal here. matchesField's other signals (hint text,
            // and number-with-no-suggestions) are kept.
            autofillHints = null,
            hintText = info.hintText,
            variationExtra = info.privateImeOptions
        )

    /** True when [text] itself is a 4–8 digit code, not a longer message. */
    fun isBareOtpCode(text: String): Boolean = STANDALONE_CODE.matches(text.trim())

    /**
     * Pulls a one-time code from clipboard text. Bare 4–8 digit strings win;
     * a longer snippet (an SMS body) is accepted only when it contains exactly
     * one such group *and* reads like a code prompt, so a copied phone number
     * or ID is not treated as an OTP.
     */
    fun fromClipboardText(text: String?): String? {
        val trimmed = text?.trim() ?: return null
        if (trimmed.isEmpty() || trimmed.length > 160) return null
        if (STANDALONE_CODE.matches(trimmed)) return trimmed
        if (!HINT_TEXT.containsMatchIn(trimmed)) return null
        val matches = EMBEDDED_CODE.findAll(trimmed).map { it.groupValues[1] }.toList()
        return matches.singleOrNull()
    }

    /**
     * True when a clip should be kept out of clipboard history as a one-time
     * code: a bare 4–8 digit string, or a message with a strong one-time-code
     * phrase ([STRONG_OTP_TEXT]) and exactly one 4–8 digit group. Stricter
     * than [fromClipboardText], which only runs in a field already known to
     * want a code.
     */
    fun isOtpClip(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_OTP_CLIP_CHARS) return false
        if (STANDALONE_CODE.matches(trimmed)) return true
        if (!STRONG_OTP_TEXT.containsMatchIn(trimmed)) return false
        return EMBEDDED_CODE.findAll(trimmed).count() == 1
    }
}
