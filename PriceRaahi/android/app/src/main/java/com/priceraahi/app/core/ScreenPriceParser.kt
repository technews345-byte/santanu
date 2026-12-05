package com.priceraahi.app.core

/**
 * Reads the price a shopping app is showing, from the on-screen text the accessibility service
 * collects when the user taps the bubble. The result is shown to the user, who confirms it before
 * it is saved, so a misread is never stored silently.
 *
 * Kept separate: selling price, MRP (labelled or struck-through-style "list" price next to a
 * "% off"), and amounts that are NOT the product price (EMI, coupons, bank offers, exchange,
 * delivery, cashback), which are ignored.
 */
data class ScreenReading(
    val title: String?,
    val sellingPrice: Double?,
    val mrp: Double?,
    val discountPercent: Int?,
    val availability: Availability,
) {
    val hasPrice get() = sellingPrice != null
}

enum class Availability(val id: String, val label: String) {
    IN_STOCK("in_stock", "In stock"), OUT_OF_STOCK("out_of_stock", "Out of stock"), UNKNOWN("unknown", "Availability unknown");

    companion object { fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: UNKNOWN }
}

object ScreenPriceParser {
    private val amountRx = Regex("""(?:₹|(?<![A-Za-z])(?:Rs\.?|INR)(?![A-Za-z]))\s*([0-9]{1,3}(?:,[0-9]{2,3})+(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)""", RegexOption.IGNORE_CASE)
    private val mrpLabel = Regex("""m\.?\s?r\.?\s?p|list price|original price|maximum retail""", RegexOption.IGNORE_CASE)
    private val notProductPrice = Regex(
        """emi|/\s?mo\b|per month|month|\bsave\b|saving|coupon|bank|card|exchange|cashback|delivery|shipping|\bfee\b|reward|wallet|supercoin|\bextra\b|up ?to|\bcod\b|\bfree\b above|or more|minimum|\bmin\b|\bplus\b|club|member""",
        RegexOption.IGNORE_CASE,
    )
    private val percentOff = Regex("""(\d{1,2})\s?%\s?off|-\s?(\d{1,2})\s?%""", RegexOption.IGNORE_CASE)
    private val outOfStock = Regex("""out of stock|currently unavailable|sold out|notify me""", RegexOption.IGNORE_CASE)
    private val inStock = Regex("""\bin stock\b|add to cart|add to bag|buy now|buy at""", RegexOption.IGNORE_CASE)
    private val notTitle = Regex(
        """deliver to|delivering to|search|visit the|ratings?|reviews?|sponsored|add to (cart|bag)|buy now|offers?|sign in|login|wishlist|share|similar|frequently|customers|return|warranty|emi|exchange|seller|sold by|^about|description|highlights|specifications""",
        RegexOption.IGNORE_CASE,
    )

    fun amounts(text: String): List<Double> =
        amountRx.findAll(text).mapNotNull { it.groupValues[1].replace(",", "").toDoubleOrNull() }.filter { it > 0 }.toList()

    fun parse(texts: List<String>): ScreenReading {
        val lines = texts.map { it.replace(' ', ' ').trim() }.filter { it.isNotEmpty() }
        var selling: Double? = null
        var sellingIndex = -1
        var mrp: Double? = null
        for ((i, line) in lines.withIndex()) {
            val found = amounts(line)
            if (found.isEmpty()) continue
            val prev = lines.getOrNull(i - 1).orEmpty()
            val labelledMrp = mrpLabel.containsMatchIn(line) || (mrpLabel.containsMatchIn(prev) && amounts(prev).isEmpty() && prev.length < 25)
            if (labelledMrp) { if (mrp == null) mrp = found.first(); continue }
            if (notProductPrice.containsMatchIn(line)) continue
            if (selling == null) {
                selling = found.first(); sellingIndex = i
                // "₹1,299 ₹1,999 35% off" in one node: the larger second amount is the MRP.
                if (mrp == null && found.size >= 2 && found[1] > found[0]) mrp = found[1]
            }
        }
        // Flipkart-style layout: price, then struck-through MRP, then "35% off" in separate nodes.
        if (selling != null && mrp == null) {
            val window = lines.subList(sellingIndex + 1, minOf(lines.size, sellingIndex + 4))
            val bigger = window.firstNotNullOfOrNull { l -> amounts(l).firstOrNull { it > selling!! }?.takeIf { !notProductPrice.containsMatchIn(l) } }
            val hasOff = lines.subList(sellingIndex, minOf(lines.size, sellingIndex + 5)).any { percentOff.containsMatchIn(it) }
            if (bigger != null && hasOff) mrp = bigger
        }
        if (selling != null && mrp != null && mrp < selling) mrp = null // an MRP below the price is a misread
        val discount = lines.firstNotNullOfOrNull { l -> percentOff.find(l)?.let { m -> (m.groupValues[1].ifEmpty { m.groupValues[2] }).toIntOrNull() } }
        val availability = when {
            lines.any { outOfStock.containsMatchIn(it) } -> Availability.OUT_OF_STOCK
            lines.any { inStock.containsMatchIn(it) } -> Availability.IN_STOCK
            else -> Availability.UNKNOWN
        }
        val title = lines.take(60)
            .filter { it.length in 15..220 && amounts(it).isEmpty() && it.split(' ').size >= 3 && !notTitle.containsMatchIn(it) && !it.startsWith("http") }
            .maxByOrNull { it.length }
        return ScreenReading(title, selling, mrp, discount, availability)
    }
}
