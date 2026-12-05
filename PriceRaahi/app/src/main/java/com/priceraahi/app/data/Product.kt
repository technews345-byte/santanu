package com.priceraahi.app.data

data class Product(
    val title: String,
    val url: String,
    val store: String,
    val currentPrice: Double? = null,
    val currency: String = "INR",
    val note: String = "Price history starts when the first verified price is saved"
)

data class PricePoint(val timestamp: Long, val price: Double, val source: String)

object StoreDetector {
    fun storeFor(url: String): String {
        val host = runCatching { java.net.URI(url).host.orEmpty().lowercase() }.getOrDefault("")
        return when {
            "amazon." in host -> "Amazon"
            "flipkart." in host -> "Flipkart"
            "myntra." in host -> "Myntra"
            "meesho." in host -> "Meesho"
            "ajio." in host -> "AJIO"
            "tatacliq." in host -> "Tata CLiQ"
            "nykaa." in host -> "Nykaa"
            "croma." in host -> "Croma"
            "reliancedigital." in host -> "Reliance Digital"
            else -> host.removePrefix("www.").ifBlank { "Shopping site" }
        }
    }

    fun isSupported(url: String) = listOf("amazon.", "flipkart.", "myntra.", "meesho.", "ajio.", "tatacliq.", "nykaa.", "croma.", "reliancedigital.").any { url.contains(it, true) }
}
