package app.snapvault.core

import java.time.LocalDate

/** What the phone itself makes of the text of a screenshot, with word lists and patterns only. */
data class Reading(val kind: ShotKind, val details: Details)

object ShotReader {
    private class Sign(val kind: ShotKind, val weight: Int, words: String) {
        val pattern = Regex(words, RegexOption.IGNORE_CASE)
    }

    private val ROUTE = Regex("""\b([A-Z]{3})\s*(?:->|→|➔|✈|–|-|\bto\b)?\s*\b([A-Z]{3})\b""")
    private val CLEAR_ROUTE = Regex("""\b([A-Z]{3})\s*(?:->|→|➔|✈|–|-|\bto\b)\s*([A-Z]{3})\b""")
    private val CITY_ROUTE = Regex("""\b([A-Z][a-z]+(?: [A-Z][a-z]+)?) to ([A-Z][a-z]+(?: [A-Z][a-z]+)?)\b""")
    private val ADDRESS = Regex(
        """\b\d{1,5}[A-Za-z]?\s+(?:[A-Z][\w'.]*\s+){1,4}(?:Street|St|Road|Rd|Avenue|Ave|Boulevard|Blvd|Lane|Ln|Drive|Dr|Way|Square|Sq|Place|Pl|Court|Ct|Highway|Hwy|Parade|Pde|Terrace|Crescent|Quay|Broadway)\b\.?[^\n]{0,60}""",
    )
    private val HOURS = Regex("""\b(?:open(?:s|\s+(?:until|till|now|daily|24 hours))?|closes|closed)\b[^\n]{0,40}""", RegexOption.IGNORE_CASE)
    private val LINK = Regex("""\bhttps?://[^\s]+|\bwww\.[^\s]+""", RegexOption.IGNORE_CASE)
    private val PHONE = Regex("""(?<![\d.])(?:\+\d{1,3}[\s-]?)?(?:\(\d{2,4}\)|\d{2,5})[\s-]\d{3,4}[\s-]?\d{3,4}(?![\d.])""")
    private val EMAIL = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val ASK = Regex(
        """\b(?:can you|could you|please|don'?t forget|remember to|remind me|need you to|make sure|to-?do|due (?:by|on)?|deadline|submit|follow up)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val SIGNS = listOf(
        Sign(ShotKind.FLIGHT, 4, """\bboarding(?: pass| time| group)?\b"""),
        Sign(ShotKind.FLIGHT, 3, """\b(?:flight|airlines?|airways)\b"""),
        Sign(ShotKind.FLIGHT, 2, """\bgate\s*:?\s*[a-z]?\d+|\bseat\s*:?\s*\d+[a-k]\b|\bterminal\b|\bdepart(?:s|ure)\b"""),
        Sign(ShotKind.RECEIPT, 4, """\breceipt\b|\bsub\s?total\b|\btotal paid\b|\bamount paid\b"""),
        Sign(ShotKind.RECEIPT, 3, """\border total\b|\binvoice\b|\byou paid\b|\bpayment received\b|\bchange due\b|\bcashier\b"""),
        Sign(ShotKind.RECEIPT, 2, """\b(?:sales )?tax\b|\bvat\b|\bgst\b|\bvisa\b|\bmastercard\b|\btotal\b|\bqty\b"""),
        Sign(ShotKind.EVENT, 4, """\btickets?\b|\bdoors (?:open|at)?\b|\bconcert\b|\bfestival\b|\brsvp\b|\badmit one\b"""),
        Sign(ShotKind.EVENT, 3, """\bshow\s?time\b|\bmeetup\b|\bconference\b|\bexhibition\b|\bopen air\b|\blive (?:at|music)\b|\byou'?re invited\b|\bline-?up\b"""),
        Sign(ShotKind.EVENT, 2, """\bvenue\b|\bevent\b|\bparty\b|\bworkshop\b|\bwebinar\b|\bcalendar\b|\bappointment\b|\bgoing\b"""),
        Sign(ShotKind.PRODUCT, 4, """\badd to (?:cart|bag|basket)\b|\bbuy (?:it )?now\b"""),
        Sign(ShotKind.PRODUCT, 3, """\b(?:in|out of) stock\b|\bfree (?:shipping|delivery|returns)\b|\bwish\s?list\b|\bselect (?:a )?size\b"""),
        Sign(ShotKind.PRODUCT, 1, """\bcolou?rs?\b|\bsizes?\b|\b\d+% off\b|\bdelivery\b|\breviews\b"""),
        Sign(ShotKind.PLACE, 3, """\bdirections\b|\brestaurant\b|\bcaf[eé]\b|\bbistro\b|\bbakery\b|\bramen\b|\bsushi\b|\bpizzeria\b|\bhotel\b|\bmuseum\b"""),
        Sign(ShotKind.PLACE, 2, """\bopen (?:daily|until|now|24)\b|\bopening hours\b|\bcloses\b|\bmenu\b|\breserve a table\b|\bbar\b|\b\d(?:\.\d)? ?(?:mi|km)\b"""),
        Sign(ShotKind.TASK, 4, """\bdue (?:by|on|tomorrow|today)\b|\bdeadline\b|\bto-?do\b|\bremind me\b|\bdon'?t forget\b|\baction items?\b"""),
        Sign(ShotKind.TASK, 3, """\b(?:can|could|would) you\b|\bplease (?:send|bring|call|pay|sign|submit|review|book|check|confirm)\b|\bneed you to\b|\bremember to\b|\bsubmit\b"""),
        Sign(ShotKind.TASK, 1, """\bby (?:tomorrow|tonight|(?:mon|tues|wednes|thurs|fri|satur|sun)day|end of day|eod)\b|\basap\b"""),
    )

    /** Words that apps and the phone show around the content. They never name a screenshot. */
    private val NOISE = Regex(
        """^(?:back|share|save|saved|edit|done|close|menu|home|search|cancel|next|more|reply|message|messages|today|yesterday|online|typing.*|following|follow|like|add to (?:cart|bag|basket)|buy (?:it )?now|directions|call|website|overview|reviews|photos|\d+ (?:likes|comments|reviews|views)|active .*|last seen .*|boarding pass|receipt|your receipt|order (?:details|confirmed)|e-?ticket|tickets?|get tickets|thank you.*|free (?:shipping|delivery).*|in stock)$""",
        RegexOption.IGNORE_CASE,
    )
    private val STATUS_BAR = Regex("""^(?:\d{1,2}[:.]\d{2}(?:\s?[AP]M)?(?:\s.{0,14})?|\d{1,3}\s?%|[45]G\+?|LTE|VoLTE|Wi-?Fi)$""", RegexOption.IGNORE_CASE)

    /** The text without the phone's own clock and battery at the top, which would look like a time of the content. */
    fun clean(text: String): String {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val bar = lines.take(4).takeWhile { STATUS_BAR.matches(it) }.size
        return lines.drop(bar).joinToString("\n")
    }

    fun read(rawText: String, taken: LocalDate, dayFirst: Boolean): Reading {
        val text = clean(rawText)
        val kind = kind(text)
        return Reading(kind, details(text, kind, taken, dayFirst))
    }

    fun kind(text: String): ShotKind {
        val scores = mutableMapOf<ShotKind, Int>()
        SIGNS.forEach { if (it.pattern.containsMatchIn(text)) scores.merge(it.kind, it.weight, Int::plus) }
        if (CLEAR_ROUTE.containsMatchIn(text)) scores.merge(ShotKind.FLIGHT, 2, Int::plus)
        if (ADDRESS.containsMatchIn(text)) scores.merge(ShotKind.PLACE, 2, Int::plus)
        if (Money.all(text).isNotEmpty()) scores.merge(ShotKind.PRODUCT, 2, Int::plus)
        val best = scores.maxWithOrNull(compareBy({ it.value }, { -it.key.ordinal })) ?: return ShotKind.OTHER
        return if (best.value >= 3) best.key else ShotKind.OTHER
    }

    /** Fills the fields of [kind]. [text] must already be [clean]. */
    fun details(text: String, kind: ShotKind, taken: LocalDate, dayFirst: Boolean): Details {
        val lines = text.lines()
        val found = linkedMapOf<Field, Detail>()
        fun put(field: Field, value: String?, sure: Boolean = true) {
            FieldRules.clean(field, value)?.let { found[field] = Detail(it, sure) }
        }
        kind.fields.forEach { field ->
            when (field) {
                Field.NAME -> put(field, if (kind == ShotKind.TASK) task(lines) else title(lines))
                Field.DATE -> Dates(taken, dayFirst).find(text, past = kind == ShotKind.RECEIPT)?.let { put(field, it.date.toString(), it.sure) }
                Field.TIME -> time(lines, kind)?.let { put(field, it) }
                Field.PLACE -> put(field, place(lines))
                Field.ADDRESS -> put(field, ADDRESS.find(text)?.value)
                Field.HOURS -> put(field, HOURS.find(text)?.value)
                Field.PRICE -> Money.all(text).let { put(field, it.firstOrNull()?.text, sure = it.size < 4) }
                Field.SHOP -> if (kind == ShotKind.RECEIPT) put(field, title(lines)) else put(field, seller(text), sure = false)
                Field.TOTAL -> total(lines)?.let { (value, sure) -> put(field, value, sure) }
                Field.ROUTE -> put(field, route(text))
                Field.GATE -> put(field, after(text, """gate\s*[:#]?\s*([A-Z]?\d{1,3}[A-Z]?)\b"""))
                Field.SEAT -> put(field, after(text, """seat\s*[:#]?\s*(\d{1,2}[A-K])\b"""))
                Field.ASKED_BY -> put(field, after(text, """\b(?:from|asked by)\s*:?\s+([A-Z][a-z]+(?: [A-Z][a-z]+)?)\b""", ignoreCase = false), sure = false)
                Field.LINK -> put(field, LINK.find(text)?.value?.trimEnd('.', ',', ')'))
                Field.PHONE -> put(field, PHONE.find(text)?.value)
                Field.EMAIL -> put(field, EMAIL.find(text)?.value)
            }
        }
        return found
    }

    private fun after(text: String, pattern: String, ignoreCase: Boolean = true) =
        Regex(pattern, if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()).find(text)?.groupValues?.get(1)

    private fun title(lines: List<String>): String? = lines.firstOrNull { line ->
        line.count { it.isLetter() } >= 3 && !NOISE.matches(line) && !LINK.containsMatchIn(line) && !EMAIL.containsMatchIn(line)
    }

    private fun task(lines: List<String>): String? {
        val line = lines.firstOrNull { ASK.containsMatchIn(it) } ?: return title(lines)
        // Reading cuts a chat message into lines, so a question that has not ended goes on in the next one.
        val next = lines.getOrNull(lines.indexOf(line) + 1)
        return if (!line.endsWith('?') && !line.endsWith('.') && line.length > 18 && next != null && next.firstOrNull()?.isLowerCase() == true) "$line $next" else line
    }

    private fun time(lines: List<String>, kind: ShotKind): String? {
        fun first(words: Regex) = lines.withIndex().firstNotNullOfOrNull { (i, line) ->
            if (!words.containsMatchIn(line)) null else (Dates.times(line) + lines.getOrNull(i + 1)?.let(Dates::times).orEmpty()).firstOrNull()
        }
        val wanted = if (kind == ShotKind.FLIGHT) Regex("""\bdepart|\bleaves\b""", RegexOption.IGNORE_CASE) else Regex("""\bstarts?\b|\bshow\b|\btime\b""", RegexOption.IGNORE_CASE)
        return (first(wanted) ?: lines.firstNotNullOfOrNull { Dates.times(it).firstOrNull() })?.toString()
    }

    private fun place(lines: List<String>): String? {
        val text = lines.joinToString("\n")
        after(text, """\b(?:venue|location|where)\s*[:\n]\s*([^\n]{3,80})""")?.let { return it }
        ADDRESS.find(text)?.let { return it.value }
        return after(text, """\b(?:at|At) (?:the )?([A-Z][\w']+(?: [A-Z][\w']+){0,3})""", ignoreCase = false)
            ?: lines.firstOrNull { Regex("""\b(?:Park|Hall|Arena|Theatre|Theater|Stadium|Club|Centre|Center|Gardens?|Museum|Gallery)\b""").containsMatchIn(it) && it != title(lines) }
    }

    private fun seller(text: String): String? =
        after(text, """\b(?:sold by|from|by|seller)\s*:?\s+([A-Z][\w&']+(?: [A-Z][\w&']+){0,2})\b""", ignoreCase = false)
            ?: Regex("""\b(?:www\.)?([a-z0-9-]{3,})\.(?:com|co\.uk|ca|com\.au|store|shop)\b""").find(text)?.groupValues?.get(1)?.replaceFirstChar { it.uppercase() }

    private fun total(lines: List<String>): Pair<String, Boolean>? {
        val total = Regex("""\b(?:total|amount paid|you paid)\b""", RegexOption.IGNORE_CASE)
        val sub = Regex("""\bsub\s?-?total\b|\btotal (?:items|savings|tax)\b""", RegexOption.IGNORE_CASE)
        lines.lastOrNull { total.containsMatchIn(it) && !sub.containsMatchIn(it) && Money.all(it).isNotEmpty() }
            ?.let { return Money.all(it).last().text to true }
        // The words and the amounts can stand in two columns, and then the highest amount is the likely total.
        return Money.all(lines.joinToString("\n")).maxByOrNull { it.amount }?.let { it.text to false }
    }

    private fun route(text: String): String? {
        val codes = CLEAR_ROUTE.find(text) ?: ROUTE.findAll(text).firstOrNull { m -> m.groupValues.drop(1).none { it in NOT_AIRPORTS } }
        codes?.let { return "${it.groupValues[1]} to ${it.groupValues[2]}" }
        return CITY_ROUTE.find(text)?.value
    }

    private val NOT_AIRPORTS = setOf("THE", "AND", "FOR", "YOU", "NEW", "NOT", "ALL", "ONE", "TWO", "VIA", "MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN", "JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC", "USD", "GBP", "EUR", "AUD", "CAD")
}
