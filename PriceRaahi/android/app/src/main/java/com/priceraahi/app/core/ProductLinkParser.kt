package com.priceraahi.app.core

import java.net.URI
import java.net.URLDecoder

/** What a product link tells us, before anything is fetched. */
data class LinkInfo(
    val store: Store?,
    val originalUrl: String,
    val canonicalUrl: String,
    val externalId: String?,
    /** Short links (amzn.in, fkrt.it, …) must be resolved by the server before the product is known. */
    val needsResolution: Boolean,
) {
    val isSupported get() = store != null
    val isProductPage get() = externalId != null
}

object ProductLinkParser {
    private val urlInText = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val shortHosts = setOf("amzn.in", "amzn.to", "a.co", "fkrt.it", "fkrt.co", "myntr.it", "msho.in", "ajiio.in")

    /** First http(s) URL in shared text such as "Check this out! https://…". */
    fun extractUrl(text: String): String? = urlInText.find(text)?.value?.trimEnd('.', ',', ')', ']', '!', '?', ';')

    fun parse(text: String): LinkInfo? {
        val raw = extractUrl(text.trim()) ?: return null
        val uri = runCatching { URI(raw.replace(" ", "%20")) }.getOrNull() ?: return null
        val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
        val store = Store.forHost(host)
        val path = uri.rawPath.orEmpty()
        val query = parseQuery(uri.rawQuery)
        if (store == null) return LinkInfo(null, raw, raw, null, false)
        if (host in shortHosts || (store == Store.FLIPKART && host.startsWith("dl.") && path.startsWith("/s/"))) {
            return LinkInfo(store, raw, raw, null, true)
        }
        val id: String? = when (store) {
            Store.AMAZON -> Regex("""/(?:dp|gp/product|gp/aw/d|product|o/ASIN)/([A-Z0-9]{10})(?:[/?]|$)""", RegexOption.IGNORE_CASE)
                .find(path)?.groupValues?.get(1)?.uppercase()
            Store.FLIPKART -> query["pid"]?.takeIf { it.matches(Regex("[A-Za-z0-9]{8,20}")) }?.uppercase()
                ?: Regex("""/p/(itm[a-z0-9]+)""", RegexOption.IGNORE_CASE).find(path)?.groupValues?.get(1)?.lowercase()
            Store.MYNTRA -> Regex("""/(\d{5,})(?:/buy)?/?$""").find(path)?.groupValues?.get(1)
            Store.MEESHO -> Regex("""/p/([a-z0-9]+)/?$""", RegexOption.IGNORE_CASE).find(path)?.groupValues?.get(1)?.lowercase()
            Store.AJIO -> Regex("""/p/([a-z0-9_]+)/?$""", RegexOption.IGNORE_CASE).find(path)?.groupValues?.get(1)?.lowercase()
            Store.TATA_CLIQ -> Regex("""/p-(mp\d+)""", RegexOption.IGNORE_CASE).find(path)?.groupValues?.get(1)?.uppercase()
            Store.NYKAA -> Regex("""/p/(\d+)""").find(path)?.groupValues?.get(1)
            Store.CROMA -> Regex("""/p/(\d+)""").find(path)?.groupValues?.get(1)
            Store.RELIANCE_DIGITAL -> Regex("""/p/(\d+)""").find(path)?.groupValues?.get(1)
                ?: Regex("""-(\d{6,})/?$""").find(path)?.groupValues?.get(1)
            Store.VIJAY_SALES -> Regex("""/p/(\d+)""").find(path)?.groupValues?.get(1)
                ?: Regex("""/(\d{4,})/?$""").find(path)?.groupValues?.get(1)
        }
        val canonical = when {
            store == Store.AMAZON && id != null -> "https://www.amazon.in/dp/$id"
            store == Store.MYNTRA && id != null -> "https://www.myntra.com/$id"
            store == Store.FLIPKART && query["pid"] != null -> "https://www.flipkart.com${path}?pid=${query["pid"]}"
            else -> "https://${uri.host.lowercase()}$path" // tracking parameters dropped
        }
        return LinkInfo(store, raw, canonical, id, false)
    }

    /** Stable local identity: store + product id when known, otherwise store + normalised title. */
    fun identityKey(store: Store, externalId: String?, title: String?): String =
        if (externalId != null) "${store.id}:id:$externalId"
        else "${store.id}:title:" + (title ?: "").lowercase().replace(Regex("[^a-z0-9]+"), " ").trim().take(120)

    private fun parseQuery(q: String?): Map<String, String> = q.orEmpty().split('&').mapNotNull {
        val i = it.indexOf('=')
        if (i <= 0) null else it.substring(0, i) to runCatching { URLDecoder.decode(it.substring(i + 1), "UTF-8") }.getOrDefault("")
    }.toMap()
}
