package app.sada.ui.list

object Milestones {
    val ALL = listOf(10, 50, 100, 250, 500, 1000)

    // Only the highest reached milestone that was never shown, so a first sight of a big library isn't a burst
    fun toShow(count: Int, shown: Set<Int>): Int? = ALL.lastOrNull { it <= count }?.takeIf { it !in shown }

    fun reachedUpTo(milestone: Int): Set<Int> = ALL.filter { it <= milestone }.toSet()
}
