package com.priceraahi.app.core

/**
 * Every supported shopping platform. Each store is independent: adding one is a new entry here,
 * a link rule in [ProductLinkParser], and (optionally) an authorised price provider on the server.
 *
 * [hasAuthorisedApi] says whether an official or affiliate price API exists that the PriceRaahi
 * server can use with the owner's credentials. Stores without one get prices only from what the
 * user sees on screen (confirmed by the user) or enters by hand. Nothing is ever estimated.
 */
enum class Store(
    val id: String,
    val displayName: String,
    val domains: List<String>,
    val appPackages: List<String>,
    val priority: Int,
    val hasAuthorisedApi: Boolean,
    val apiName: String?,
) {
    AMAZON("amazon", "Amazon India", listOf("amazon.in", "amzn.in", "amzn.to", "a.co"),
        listOf("in.amazon.mShop.android.shopping", "com.amazon.mShop.android.shopping"), 1, true, "Amazon Product Advertising API"),
    FLIPKART("flipkart", "Flipkart", listOf("flipkart.com", "fkrt.it", "fkrt.co"),
        listOf("com.flipkart.android"), 1, true, "Flipkart Affiliate API"),
    MYNTRA("myntra", "Myntra", listOf("myntra.com", "myntr.it"), listOf("com.myntra.android"), 1, false, null),
    MEESHO("meesho", "Meesho", listOf("meesho.com", "msho.in"), listOf("com.meesho.supply"), 1, false, null),
    AJIO("ajio", "AJIO", listOf("ajio.com", "ajiio.in"), listOf("com.ril.ajio"), 2, false, null),
    TATA_CLIQ("tatacliq", "Tata CLiQ", listOf("tatacliq.com"), listOf("com.tul.tatacliq"), 2, false, null),
    NYKAA("nykaa", "Nykaa", listOf("nykaa.com", "nykaafashion.com"), listOf("com.fsn.nykaa"), 2, false, null),
    CROMA("croma", "Croma", listOf("croma.com"), emptyList(), 2, false, null),
    RELIANCE_DIGITAL("reliancedigital", "Reliance Digital", listOf("reliancedigital.in"), emptyList(), 2, false, null),
    VIJAY_SALES("vijaysales", "Vijay Sales", listOf("vijaysales.com"), emptyList(), 2, false, null);

    companion object {
        fun byId(id: String?): Store? = entries.firstOrNull { it.id == id }

        fun forHost(host: String?): Store? {
            val h = host?.lowercase()?.trimEnd('.') ?: return null
            return entries.firstOrNull { s -> s.domains.any { d -> h == d || h.endsWith(".$d") } }
        }

        fun forPackage(pkg: String?): Store? = entries.firstOrNull { pkg != null && pkg in it.appPackages }

        /** Browsers whose address bar PriceRaahi reads (only the URL, only when the bubble is tapped). */
        val browserPackages = setOf("com.android.chrome", "com.chrome.beta", "com.sec.android.app.sbrowser", "org.mozilla.firefox", "com.microsoft.emmx")

        val allAppPackages: Set<String> get() = entries.flatMap { it.appPackages }.toSet()
    }
}
