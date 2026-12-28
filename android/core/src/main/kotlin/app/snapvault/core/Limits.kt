package app.snapvault.core

/** The same numbers as in server/src/limits.ts, which counts for real. The app only shows them. */
object Limits {
    const val FREE_ANALYSES = 20
    const val PRO_ANALYSES = 300

    /** Old screenshots that the AI reads once for a new Pro plan. */
    const val PRO_OLD_ONES = 1_500
    const val BONUS_ANALYSES = 5
    const val BONUSES_A_DAY = 2

    /** Read right away on the first start. The rest follows while the phone charges. */
    const val FIRST_SCAN = 200

    fun analyses(pro: Boolean) = if (pro) PRO_ANALYSES else FREE_ANALYSES
}
