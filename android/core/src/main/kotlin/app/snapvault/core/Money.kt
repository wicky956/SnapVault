package app.snapvault.core

import java.math.BigDecimal

data class Money(val currency: String, val amount: BigDecimal, val text: String) {
    companion object {
        private val AMOUNT = Regex("""((?:US|CA|C|AU|A|NZ)?\$|£|€|\b(?:USD|CAD|AUD|GBP|EUR)\b)\s?(\d{1,3}(?:,\d{3})+(?:\.\d{2})?|\d{1,6}(?:\.\d{2})?)(?![\d%])""")

        /** Every price in [text], in order. */
        fun all(text: String): List<Money> = AMOUNT.findAll(text).map { m ->
            Money(m.groupValues[1], BigDecimal(m.groupValues[2].replace(",", "")), m.value.trim())
        }.toList()

        /** Adds up prices of the same currency, such as "$61.40 and £12.00". */
        fun total(prices: List<String>): String? = prices.mapNotNull { all(it).firstOrNull() }
            .groupBy { it.currency }
            .map { (currency, sums) ->
                val sum = sums.fold(BigDecimal.ZERO) { a, b -> a + b.amount }.setScale(2)
                if (currency.last().isLetter()) "$currency $sum" else "$currency$sum"
            }
            .takeIf { it.isNotEmpty() }?.joinToString(" and ")
    }
}
