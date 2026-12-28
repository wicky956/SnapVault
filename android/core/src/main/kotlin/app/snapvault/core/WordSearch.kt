package app.snapvault.core

/** Turns what the person types into a query for SQLite's full-text index. */
object WordSearch {
    private val WORD = Regex("""[\p{L}\p{N}]+""")
    private val SMALL = setOf("a", "an", "and", "at", "by", "for", "from", "in", "is", "it", "my", "of", "on", "or", "that", "the", "to", "was", "with")

    fun words(typed: String): List<String> {
        val all = WORD.findAll(typed.lowercase()).map { it.value }.toList()
        return all.filter { it !in SMALL }.ifEmpty { all }.distinct().take(8)
    }

    /** Every word must be there, and the end of a word may be missing. */
    fun strict(typed: String): String? = words(typed).takeIf { it.isNotEmpty() }?.joinToString(" ") { "\"$it*\"" }

    /** One word is enough, and only its beginning counts, so "restaurants" also finds "restaurant". */
    fun wide(typed: String): String? = words(typed).takeIf { it.isNotEmpty() }?.joinToString(" OR ") { word ->
        "\"${word.take(if (word.length > 5) word.length - 2 else maxOf(word.length - 1, 4))}*\""
    }
}
