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
     * code 4031", which must still reach clipboard history, and a bare "one
     * time" is ordinary English ("we only met one time").
     */
    private val STRONG_OTP_TEXT = Regex(
        """\b(otp|2-?fa|one[-\s]?time[-\s]?(?:pass ?code|code|password|pin)|pass ?code|""" +
            """verification code|security code|auth(?:entication)? code|log[-\s]?in code|""" +
            """sign[-\s]?in code|confirmation code|""" +
            """do not share|don[’']?t share|never share|not share this code)\b""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Three SMS segments. The strong-signal requirement, not the length, is
     * what keeps ordinary text out, so this only bounds the scan.
     */
    private const val MAX_OTP_CLIP_CHARS = 480

    /** A code as messages write it: 4–8 digits, or two groups of three ("482-913"). */
    private const val CODE_GROUP = """(?<!\d)(?:\d{4,8}|\d{3}-\d{3})(?!\d)"""

    private val BARE_CLIP_CODE = Regex("""^(?:\d{4,8}|\d{3}[- ]\d{3})$""")
    private val ANY_CODE_GROUP = Regex(CODE_GROUP)

    /** "code" then a code group: "code 4821", "code: 5824", "code is 482-913". */
    private val CODE_THEN_GROUP = Regex(
        """\bcode\s*(?:is\b\s*)?[:=-]?\s*$CODE_GROUP""",
        RegexOption.IGNORE_CASE
    )

    /** A code group, then "is your … code" ("4821 is your Acme.com code"). */
    private val GROUP_IS_YOUR_CODE = Regex(
        """$CODE_GROUP\s+is\s+your\b[^\n]{0,40}?\bcode\b""",
        RegexOption.IGNORE_CASE
    )

    private val TRAILING_WORD = Regex("""([a-z]+)[\s-]*$""", RegexOption.IGNORE_CASE)

    /**
     * Words that, right before "code", name a code that is not a one-time code:
     * addresses (zip, postal, the Indian postal "PIN code"), phone prefixes,
     * shopping and bookings, and error or status codes. Keep them here only.
     */
    private val NON_OTP_CODE_QUALIFIERS = setOf(
        "zip", "postal", "post", "area", "country", "dial",
        "promo", "promotional", "discount", "coupon", "voucher", "gift",
        "booking", "reference", "ref", "tracking",
        "error", "status", "pin",
        "product", "item", "order", "source"
    )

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
     * code. Stricter than [fromClipboardText], which only runs in a field
     * already known to want a code:
     *  - the whole clip is a code ("482913", "482-913");
     *  - or it has a one-time-code phrase ([STRONG_OTP_TEXT]) and at least one
     *    code group. Bank OTPs also carry amounts and card digits, so extra
     *    numbers don't rescue it;
     *  - or "code" sits right next to a code group ("Uber code: 5824", "4821
     *    is your Acme.com code"), unless a [NON_OTP_CODE_QUALIFIERS] word
     *    names it ("zip code 94110").
     */
    fun isOtpClip(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_OTP_CLIP_CHARS) return false
        if (BARE_CLIP_CODE.matches(trimmed)) return true
        if (STRONG_OTP_TEXT.containsMatchIn(trimmed) && ANY_CODE_GROUP.containsMatchIn(trimmed)) return true
        val nextToCode = CODE_THEN_GROUP.findAll(trimmed).map { it.range.first } +
            GROUP_IS_YOUR_CODE.findAll(trimmed).map { it.range.last + 1 - "code".length }
        return nextToCode.any { codeAt -> !isQualifiedCode(trimmed, codeAt) }
    }

    /** True when the word right before the "code" at [codeAt] is a [NON_OTP_CODE_QUALIFIERS] word. */
    private fun isQualifiedCode(text: String, codeAt: Int): Boolean {
        val word = TRAILING_WORD.find(text.substring(0, codeAt))?.groupValues?.get(1)?.lowercase()
        return word != null && word in NON_OTP_CODE_QUALIFIERS
    }
}
