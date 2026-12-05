package com.priceraahi.app.core

enum class AlertType(val id: String, val title: String) {
    TARGET_REACHED("target_reached", "Target price reached"),
    PRICE_DROPPED("price_dropped", "Price dropped"),
    NEW_LOWEST("new_lowest", "New lowest recorded price"),
    BACK_IN_STOCK("back_in_stock", "Back in stock"),
    PRICE_INCREASE("price_increase", "Significant price increase"),
    UNAVAILABLE("unavailable", "Product unavailable");

    companion object { fun byId(id: String) = entries.firstOrNull { it.id == id } }
}

data class Snapshot(val price: Double?, val available: Boolean)
data class AlertEvent(val type: AlertType, val message: String, val price: Double?)

object AlertEvaluator {
    const val DROP_MIN_PERCENT = 1.0
    const val INCREASE_MIN_PERCENT = 10.0

    /**
     * Compares a new verified observation with the previous one.
     * [previousLowest] is the lowest recorded before this observation; [target] the user's buy price.
     */
    fun evaluate(previous: Snapshot?, new: Snapshot, previousLowest: Double?, target: Double?): List<AlertEvent> {
        val out = mutableListOf<AlertEvent>()
        val p = new.price
        val old = previous?.price
        if (previous != null && previous.available && !new.available) out += AlertEvent(AlertType.UNAVAILABLE, "No longer available.", p)
        if (previous != null && !previous.available && new.available) out += AlertEvent(AlertType.BACK_IN_STOCK, "Available again${p?.let { " at ${rupees(it)}" } ?: ""}.", p)
        if (p == null || !new.available) return out
        if (target != null && p <= target && (old == null || old > target)) {
            out += AlertEvent(AlertType.TARGET_REACHED, "Now ${rupees(p)}, at or below your target of ${rupees(target)}.", p)
        }
        if (old != null) {
            val change = (p - old) / old * 100
            if (change <= -DROP_MIN_PERCENT) out += AlertEvent(AlertType.PRICE_DROPPED, "Down from ${rupees(old)} to ${rupees(p)} (${"%.1f".format(-change)}% less).", p)
            if (change >= INCREASE_MIN_PERCENT) out += AlertEvent(AlertType.PRICE_INCREASE, "Up from ${rupees(old)} to ${rupees(p)} (${"%.0f".format(change)}% more).", p)
        }
        if (previousLowest != null && p < previousLowest - 0.009) out += AlertEvent(AlertType.NEW_LOWEST, "${rupees(p)} is the lowest price recorded (was ${rupees(previousLowest)}).", p)
        return out
    }

    fun rupees(v: Double): String = Money.format(v)
}

object Money {
    /** Indian grouping: ₹1,23,456 or ₹1,299.50 */
    fun format(v: Double): String {
        val rounded = Math.round(v * 100) / 100.0
        val whole = rounded.toLong()
        val paise = Math.round((rounded - whole) * 100)
        val s = whole.toString()
        val grouped = if (s.length <= 3) s else {
            val last3 = s.takeLast(3)
            val rest = s.dropLast(3).reversed().chunked(2).joinToString(",").reversed()
            "$rest,$last3"
        }
        return "₹" + grouped + if (paise > 0) ".%02d".format(paise) else ""
    }
}
