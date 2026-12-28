package app.snapvault.core

import java.time.LocalDate
import java.time.LocalTime

/** Each field accepts one format. A value in another format is refused instead of guessed. */
object FieldRules {
    private const val LONGEST = 160
    private val SPACES = Regex("\\s+")

    fun clean(field: Field, value: String?): String? {
        val text = value?.trim()?.replace(SPACES, " ")?.take(LONGEST)?.trim().orEmpty()
        if (text.isEmpty()) return null
        return when (field) {
            Field.DATE -> runCatching { LocalDate.parse(text) }.getOrNull()?.takeIf { it.year in 1990..2100 }?.toString()
            Field.TIME -> runCatching { LocalTime.parse(text) }.getOrNull()?.withSecond(0)?.withNano(0)?.toString()
            Field.PRICE, Field.TOTAL -> text.takeIf { t -> t.any(Char::isDigit) }
            Field.LINK -> text.takeIf { ' ' !in it && '.' in it }
            Field.EMAIL -> text.takeIf { ' ' !in it && '@' in it }
            Field.PHONE -> text.takeIf { t -> t.count(Char::isDigit) >= 6 }
            else -> text
        }
    }

    /**
     * The AI's answer on top of what is known. What the person typed always stays, and a price or a number
     * that the screenshot does not contain is marked for checking.
     */
    fun merge(kind: ShotKind, known: Details, answer: Map<Field, String?>, unsure: Set<Field>, text: String): Details {
        val digits = text.filter(Char::isDigit)
        return kind.fields.mapNotNull { field ->
            val old = known[field]
            if (old?.byHand == true) return@mapNotNull field to old
            val value = clean(field, answer[field])
            when {
                value == null -> old?.let { field to it.copy(sure = false) }
                field in NUMBERS -> field to Detail(value, field !in unsure && value.filter(Char::isDigit) in digits)
                else -> field to Detail(value, field !in unsure)
            }
        }.toMap()
    }

    private val NUMBERS = setOf(Field.PRICE, Field.TOTAL, Field.PHONE, Field.SEAT, Field.GATE)
}
