package app.snapvault.core

/** Takes card numbers, passwords and one-time codes out of the text before it leaves the phone. */
object Privacy {
    const val HIDDEN = "[hidden]"

    private val CARD = Regex("""\b\d(?:[ -]?\d){12,18}\b""")
    private val SOCIAL = Regex("""\b\d{3}-\d{2}-\d{4}\b""")
    private val CARD_CHECK = Regex("""\b(cvv2?|cvc2?|security code)(\W{1,4})\d{3,4}\b""", RegexOption.IGNORE_CASE)
    private val CODE_NEAR = Regex(
        """\b(?:otp|2fa|passcode|pin|verification|verify|one[- ]time|(?:security|login|sign[- ]in|access|authentication|confirmation) code|code is|your .{0,24}code|code\s*:?\s*\d)\b?""",
        RegexOption.IGNORE_CASE,
    )
    private val CODE = Regex("""\b(?:[A-Z]{1,2}-)?(?:\d{3}[- ]\d{3}|\d{4,8})\b""")
    private const val SECRET_WORD = """password|passwd|pwd|passphrase|pass code|passcode|api[ _-]?key|secret(?: key)?|access token|recovery (?:key|code|phrase)|seed phrase"""
    private val SECRET = Regex("""\b($SECRET_WORD)(\s*(?:is\b|[:=])\s*|\s+)(?!is\b|reset|must|manager|and\b|or\b|for\b|has\b|was\b)(\S{4,}[^\n]*)""", RegexOption.IGNORE_CASE)
    private val SECRET_ALONE = Regex("""^\W*(?:$SECRET_WORD)\W*$""", RegexOption.IGNORE_CASE)

    fun hide(text: String): String {
        var result = CARD.replace(text) { if (isCard(it.value)) HIDDEN else it.value }
        result = SOCIAL.replace(result, HIDDEN)
        result = CARD_CHECK.replace(result) { "${it.groupValues[1]}${it.groupValues[2]}$HIDDEN" }
        val lines = result.lines()
        val nearCode = lines.map { CODE_NEAR.containsMatchIn(it) }
        return lines.mapIndexed { i, line ->
            when {
                i > 0 && SECRET_ALONE.matches(lines[i - 1]) && line.isNotBlank() -> HIDDEN
                // The code often stands alone on the line above or below the words about it.
                nearCode[i] || nearCode.getOrElse(i - 1) { false } || nearCode.getOrElse(i + 1) { false } -> CODE.replace(secrets(line), HIDDEN)
                else -> secrets(line)
            }
        }.joinToString("\n")
    }

    private fun secrets(line: String) = SECRET.replace(line) { "${it.groupValues[1]}${it.groupValues[2]}$HIDDEN" }

    /** The check digit rule that every payment card follows. */
    private fun isCard(raw: String): Boolean {
        val sum = raw.filter(Char::isDigit).reversed().mapIndexed { i, c ->
            val digit = c.digitToInt()
            if (i % 2 == 0) digit else (digit * 2).let { if (it > 9) it - 9 else it }
        }.sum()
        return sum % 10 == 0
    }
}
