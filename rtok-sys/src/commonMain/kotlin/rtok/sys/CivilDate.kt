package rtok.sys

/** A calendar day (proleptic Gregorian), printed `YYYY-MM-DD` like jiff's `Date`. */
data class CivilDate(
    val year: Int,
    val month: Int,
    val day: Int,
) {
    override fun toString() = "${year.toString().padStart(YEAR_DIGITS, '0')}-${pad(month)}-${pad(day)}"

    companion object {
        private const val YEAR_DIGITS = 4
        private const val MONTHS = 12
        private const val FEB = 2
        private val DAYS = intArrayOf(31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31)
        private val SHAPE = Regex("""(\d{4})-(\d{2})-(\d{2})""")

        private fun pad(n: Int) = n.toString().padStart(2, '0')

        private const val LEAP = 4
        private const val CENTURY = 100
        private const val QUAD_CENTURY = 400

        private fun leap(y: Int) = (y % LEAP == 0 && y % CENTURY != 0) || y % QUAD_CENTURY == 0

        fun daysIn(
            year: Int,
            month: Int,
        ) = if (month == FEB && leap(year)) DAYS[1] + 1 else DAYS[month - 1]

        fun parse(s: String): CivilDate? {
            val (y, m, d) = SHAPE.matchEntire(s)?.destructured ?: return null
            val date = CivilDate(y.toInt(), m.toInt(), d.toInt())
            return date.takeIf { it.month in 1..MONTHS && it.day in 1..daysIn(it.year, it.month) }
        }
    }

    fun tomorrow(): CivilDate =
        when {
            day < daysIn(year, month) -> copy(day = day + 1)
            month < MONTHS -> CivilDate(year, month + 1, 1)
            else -> CivilDate(year + 1, 1, 1)
        }
}
