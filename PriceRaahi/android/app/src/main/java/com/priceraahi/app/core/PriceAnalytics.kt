package com.priceraahi.app.core

import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** One verified observation: an API price, or a price the user confirmed or entered. Never estimated. */
data class PricePoint(val time: Long, val price: Double, val mrp: Double? = null, val available: Boolean = true)

enum class Period(val label: String, val days: Int?) {
    D7("7D", 7), D30("30D", 30), D90("90D", 90), M6("6M", 182), Y1("1Y", 365), ALL("All", null)
}

data class PriceStats(
    val current: Double,
    val previous: Double?,
    val lowest: Double,
    val lowestAt: Long,
    val highest: Double,
    val highestAt: Long,
    val average: Double,
    /** Current versus the previous different recorded price, in percent (negative = cheaper). */
    val movementPercent: Double?,
    val changes: Int,
    val observations: Int,
    val distinctDays: Int,
    val firstAt: Long,
    val lastAt: Long,
) {
    val spanDays: Long get() = TimeUnit.MILLISECONDS.toDays(lastAt - firstAt)
}

object PriceAnalytics {
    fun filter(points: List<PricePoint>, period: Period, now: Long = System.currentTimeMillis()): List<PricePoint> {
        val days = period.days ?: return points.sortedBy { it.time }
        val from = now - TimeUnit.DAYS.toMillis(days.toLong())
        return points.filter { it.time >= from }.sortedBy { it.time }
    }

    fun stats(points: List<PricePoint>): PriceStats? {
        val p = points.sortedBy { it.time }
        if (p.isEmpty()) return null
        val low = p.minBy { it.price }
        val high = p.maxBy { it.price }
        val current = p.last().price
        val previous = p.dropLast(1).lastOrNull { it.price != current }?.price
        val changes = p.zipWithNext().count { (a, b) -> abs(a.price - b.price) > 0.009 }
        val days = p.map { TimeUnit.MILLISECONDS.toDays(it.time) }.distinct().size
        return PriceStats(
            current = current,
            previous = previous,
            lowest = low.price, lowestAt = p.last { it.price == low.price }.time,
            highest = high.price, highestAt = p.last { it.price == high.price }.time,
            average = p.sumOf { it.price } / p.size,
            movementPercent = previous?.let { (current - it) / it * 100 },
            changes = changes, observations = p.size, distinctDays = days,
            firstAt = p.first().time, lastAt = p.last().time,
        )
    }

    /** Points where the price fell compared with the observation before it. */
    fun dropEvents(points: List<PricePoint>): List<PricePoint> =
        points.sortedBy { it.time }.zipWithNext().filter { (a, b) -> b.price < a.price - 0.009 }.map { it.second }

    fun discount(mrp: Double?, price: Double?): Pair<Double, Double>? {
        if (mrp == null || price == null || mrp <= 0 || price > mrp) return null
        val amount = mrp - price
        return amount to amount / mrp * 100
    }
}

enum class DealLabel(val label: String) {
    EXCELLENT("Excellent Deal"), GOOD("Good Deal"), AVERAGE("Average Price"),
    EXPENSIVE("Expensive Right Now"), UNAVAILABLE("Price Unavailable"), LEARNING("Not enough history yet"),
}

data class DealVerdict(val label: DealLabel, val reason: String)

/**
 * Transparent rules, based only on recorded observations. The retailer's advertised discount is
 * deliberately ignored: a big "% off" against an inflated MRP is not a deal.
 */
object DealClassifier {
    const val MIN_OBSERVATIONS = 3
    const val MIN_DAYS = 3
    const val LOWEST_NEEDS_DAYS = 14

    fun classify(current: Double?, available: Boolean, history: PriceStats?): DealVerdict {
        if (current == null) return DealVerdict(DealLabel.UNAVAILABLE, "No verified current price.")
        if (!available) return DealVerdict(DealLabel.UNAVAILABLE, "Product is not available right now.")
        if (history == null || history.observations < MIN_OBSERVATIONS || history.distinctDays < MIN_DAYS) {
            val n = history?.distinctDays ?: 0
            return DealVerdict(DealLabel.LEARNING, "Needs prices recorded on at least $MIN_DAYS different days to judge (has $n).")
        }
        val vsAvg = (current - history.average) / history.average * 100
        return when {
            current <= history.lowest && history.spanDays >= LOWEST_NEEDS_DAYS ->
                DealVerdict(DealLabel.EXCELLENT, "Lowest price recorded in ${history.spanDays} days of tracking.")
            vsAvg <= -5 -> DealVerdict(DealLabel.GOOD, "${"%.0f".format(-vsAvg)}% below the recorded average.")
            vsAvg <= 3 -> DealVerdict(DealLabel.AVERAGE, "Within 3% of the recorded average.")
            else -> DealVerdict(DealLabel.EXPENSIVE, "${"%.0f".format(vsAvg)}% above the recorded average.")
        }
    }
}
