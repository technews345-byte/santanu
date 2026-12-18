package com.priceraahi.app.data

import android.os.Build
import com.priceraahi.app.core.AlertEvaluator
import com.priceraahi.app.core.Availability
import com.priceraahi.app.core.DealClassifier
import com.priceraahi.app.core.DealVerdict
import com.priceraahi.app.core.PriceAnalytics
import com.priceraahi.app.core.PricePoint
import com.priceraahi.app.core.PriceStats
import com.priceraahi.app.core.ProductLinkParser
import com.priceraahi.app.core.ScreenReading
import com.priceraahi.app.core.Snapshot
import com.priceraahi.app.core.Store
import com.priceraahi.app.data.db.AlertEventEntity
import com.priceraahi.app.data.db.PriceDao
import com.priceraahi.app.data.db.PriceRecordEntity
import com.priceraahi.app.data.db.StoreProductEntity
import com.priceraahi.app.data.remote.AlertIn
import com.priceraahi.app.data.remote.CompareOut
import com.priceraahi.app.data.remote.DeviceAuthIn
import com.priceraahi.app.data.remote.ObservationIn
import com.priceraahi.app.data.remote.PriceOut
import com.priceraahi.app.data.remote.PriceRaahiApi
import com.priceraahi.app.data.remote.TrackIn
import com.priceraahi.app.notify.Notifier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.Instant
import java.util.Calendar
import java.util.concurrent.TimeUnit

object Sources {
    const val SCREEN = "screen"
    const val MANUAL = "manual"
    fun label(source: String) = when (source) {
        "amazon_paapi" -> "Amazon Product Advertising API"
        "flipkart_affiliate" -> "Flipkart Affiliate API"
        SCREEN -> "Seen on your screen, confirmed by you"
        MANUAL -> "Entered by you"
        else -> source
    }
}

/** A tracked product with its verified price records and everything derived from them. */
data class TrackedProduct(val product: StoreProductEntity, val store: Store, val records: List<PriceRecordEntity>) {
    val latest: PriceRecordEntity? get() = records.lastOrNull()
    val latestPrice: Double? get() = latest?.sellingPrice
    val available: Boolean get() = latest?.availability != Availability.OUT_OF_STOCK.id
    val points: List<PricePoint> get() = records.filter { it.sellingPrice != null }
        .map { PricePoint(it.recordedAt, it.sellingPrice!!, it.mrp, it.availability != Availability.OUT_OF_STOCK.id) }
    val stats: PriceStats? get() = PriceAnalytics.stats(points)
    val deal: DealVerdict get() = DealClassifier.classify(latestPrice, available, stats)
}

sealed interface Outcome<out T> {
    data class Ok<T>(val value: T) : Outcome<T>
    data class Failed(val message: String) : Outcome<Nothing>
}

class TrackingRepository(private val dao: PriceDao, private val settings: Settings, private val notifier: Notifier) {
    private var apiCache: Pair<String, PriceRaahiApi>? = null

    val serverConfigured: Boolean get() = settings.state.value.serverUrl.startsWith("http")

    fun observeTracked(): Flow<List<TrackedProduct>> = combine(dao.observeProducts(), dao.observeRecords()) { products, records ->
        val byProduct = records.groupBy { it.storeProductId }
        products.mapNotNull { p -> Store.byId(p.storeId)?.let { TrackedProduct(p, it, byProduct[p.id].orEmpty()) } }
    }

    fun observeAlerts() = dao.observeAlerts()

    /** Explains why there is no price, so the UI never shows a blank or a guess. */
    fun unavailableReason(t: TrackedProduct): String = t.product.unavailableReason ?: when {
        t.store.hasAuthorisedApi && !serverConfigured ->
            "${t.store.displayName} prices come from the ${t.store.apiName} through the PriceRaahi server, which is not set up (Profile → Price server). Meanwhile, tap the bubble on the product page or add the price you see."
        t.store.hasAuthorisedApi -> "Waiting for the first check from the ${t.store.apiName}."
        else -> "${t.store.displayName} has no public price API. Tap the PriceRaahi bubble on the product page to read the price shown there, or add it yourself."
    }

    // ---- adding products -------------------------------------------------------------------

    suspend fun trackLink(text: String): Outcome<Long> {
        val link = ProductLinkParser.parse(text) ?: return Outcome.Failed("No link found. Paste a product link that starts with https://")
        val store = link.store ?: return Outcome.Failed("This store is not supported yet. Supported: " + Store.entries.joinToString { it.displayName })
        if (serverConfigured) {
            val remote = runCatching { api()?.let { (api, auth) -> api.track(auth, TrackIn(link.originalUrl)) } }
            remote.getOrNull()?.let { r ->
                val s = Store.byId(r.storeId) ?: store
                val id = upsertProduct(s, r.externalId, r.productUrl ?: link.canonicalUrl, r.title, r.brand, r.model, r.imageUrl, r.variant, r.id)
                r.latestPrice?.let { applyServerPrice(id, it) }
                return Outcome.Ok(id)
            }
            remote.exceptionOrNull()?.let { if (link.needsResolution) return Outcome.Failed("Could not open the short link: ${it.message}") }
        }
        if (link.needsResolution) return Outcome.Failed("Short links need the PriceRaahi server to open. Open the product and share its full link, or set up the server in Profile.")
        val title = "${store.displayName} product" + (link.externalId?.let { " $it" } ?: "")
        return Outcome.Ok(upsertProduct(store, link.externalId, link.canonicalUrl, title))
    }

    /** Saves a price the user saw on screen and confirmed in the bubble card. */
    suspend fun saveScreenReading(store: Store, reading: ScreenReading, url: String?): Outcome<Long> {
        val price = reading.sellingPrice ?: return Outcome.Failed("No price found on screen.")
        val link = url?.let { ProductLinkParser.parse(it) }
        val title = reading.title ?: "${store.displayName} product"
        val id = upsertProduct(store, link?.externalId, link?.canonicalUrl, title)
        addRecord(id, price, reading.mrp, reading.availability.id, Sources.SCREEN, "user_confirmed", null, null)
        pushObservation(id, price, reading.mrp, reading.availability.id, Sources.SCREEN)
        return Outcome.Ok(id)
    }

    suspend fun addManualPrice(productId: Long, price: Double, mrp: Double?, availability: Availability = Availability.IN_STOCK) {
        addRecord(productId, price, mrp, availability.id, Sources.MANUAL, "user_entered", null, null)
        pushObservation(productId, price, mrp, availability.id, Sources.MANUAL)
    }

    private suspend fun upsertProduct(store: Store, externalId: String?, url: String?, title: String, brand: String? = null, model: String? = null,
                                      image: String? = null, variant: String? = null, remoteId: Long? = null): Long {
        val key = ProductLinkParser.identityKey(store, externalId, title)
        val existing = dao.productByKey(key)
        if (existing != null) {
            val generic = existing.title.endsWith("product") || existing.title.startsWith("${store.displayName} product")
            dao.updateProduct(existing.copy(
                url = url ?: existing.url, title = if (generic) title else existing.title, brand = brand ?: existing.brand,
                model = model ?: existing.model, imageUrl = image ?: existing.imageUrl, variant = variant ?: existing.variant,
                remoteId = remoteId ?: existing.remoteId,
            ))
            return existing.id
        }
        return dao.insertProduct(StoreProductEntity(storeId = store.id, externalId = externalId, url = url, title = title, brand = brand, model = model,
            imageUrl = image, variant = variant, identityKey = key, createdAt = System.currentTimeMillis(), remoteId = remoteId))
    }

    // ---- prices ----------------------------------------------------------------------------

    /** Refreshes one product from the server (authorised providers only). Returns a user-facing message. */
    suspend fun refresh(productId: Long, force: Boolean = true): String {
        val p = dao.product(productId) ?: return "Product not found."
        if (!serverConfigured) return "Automatic prices need the PriceRaahi server (Profile → Price server)."
        val (api, auth) = api() ?: return "Could not reach the price server."
        val remoteId = p.remoteId ?: runCatching { api.track(auth, TrackIn(p.url ?: return "This product has no link; share the product link to PriceRaahi.", p.title)).id }
            .getOrElse { return "Server error: ${it.message}" }.also { dao.updateProduct(p.copy(remoteId = it)) }
        val price = runCatching { if (force) api.refresh(auth, remoteId) else api.price(auth, remoteId) }.getOrElse { return "Server error: ${it.message}" }
        return applyServerPrice(productId, price)
    }

    private suspend fun applyServerPrice(productId: Long, price: PriceOut): String {
        val p = dao.product(productId) ?: return ""
        if (price.status == "unavailable" || price.sellingPrice == null && price.availability != Availability.OUT_OF_STOCK.id) {
            dao.updateProduct(p.copy(unavailableReason = price.reason ?: "Price unavailable."))
            return price.reason ?: "Price unavailable."
        }
        dao.updateProduct(p.copy(unavailableReason = null))
        val fetched = price.fetchedAt?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: System.currentTimeMillis()
        val last = dao.records(productId).lastOrNull()
        // A cached server value is only stored once: same source timestamp means same observation.
        if (last != null && last.sourceTimestamp == fetched && last.source == price.source) return "No change since ${java.util.Date(fetched)}."
        addRecord(productId, price.sellingPrice, price.mrp, price.availability, price.source ?: "server", price.verification ?: "api_verified", fetched, price.deliveryCharge)
        return if (price.status == "live") "Price updated." else "Showing the last verified price."
    }

    private suspend fun addRecord(productId: Long, price: Double?, mrp: Double?, availability: String, source: String, verification: String,
                                  sourceTs: Long?, delivery: Double?) {
        val before = dao.records(productId)
        val prevSnap = before.lastOrNull()?.let { Snapshot(it.sellingPrice, it.availability != Availability.OUT_OF_STOCK.id) }
        val prevLowest = before.mapNotNull { it.sellingPrice }.minOrNull()
        dao.insertRecord(PriceRecordEntity(storeProductId = productId, sellingPrice = price, mrp = mrp, availability = availability, source = source,
            verification = verification, recordedAt = System.currentTimeMillis(), sourceTimestamp = sourceTs, deliveryCharge = delivery))
        val product = dao.product(productId) ?: return
        if (!product.alertsEnabled) return
        val events = AlertEvaluator.evaluate(prevSnap, Snapshot(price, availability != Availability.OUT_OF_STOCK.id), prevLowest, product.targetPrice)
        for (e in events) {
            val last = dao.lastAlert(productId, e.type.id)
            val duplicate = last != null && last.price == e.price && System.currentTimeMillis() - last.createdAt < TimeUnit.HOURS.toMillis(12)
            if (duplicate) continue
            dao.insertAlert(AlertEventEntity(storeProductId = productId, type = e.type.id, message = e.message, price = e.price, createdAt = System.currentTimeMillis()))
            val quiet = settings.isQuietNow(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
            notifier.priceAlert(productId, "${e.type.title}: ${product.title.take(60)}", e.message, quiet)
        }
    }

    suspend fun setTarget(productId: Long, target: Double?): String {
        val p = dao.product(productId) ?: return "Product not found."
        dao.updateProduct(p.copy(targetPrice = target, alertsEnabled = true))
        if (target != null && serverConfigured && p.remoteId != null) {
            runCatching { api()?.let { (api, auth) -> api.createAlert(auth, AlertIn(p.remoteId, target)) } }
        }
        return if (target == null) "Target removed." else "We'll alert you at ${AlertEvaluator.rupees(target)} or lower."
    }

    suspend fun setAlertsEnabled(productId: Long, enabled: Boolean) { dao.product(productId)?.let { dao.updateProduct(it.copy(alertsEnabled = enabled)) } }

    suspend fun compare(productId: Long): Outcome<CompareOut> {
        val p = dao.product(productId) ?: return Outcome.Failed("Product not found.")
        if (!serverConfigured) return Outcome.Failed("Comparison searches other stores through their authorised APIs on the PriceRaahi server. Set it up in Profile → Price server.")
        val remoteId = p.remoteId ?: return Outcome.Failed("Refresh this product once so the server knows it.")
        return runCatching { api()!!.let { (api, auth) -> api.compare(auth, remoteId) } }.fold({ Outcome.Ok(it) }, { Outcome.Failed("Server error: ${it.message}") })
    }

    suspend fun delete(productId: Long) {
        val p = dao.product(productId)
        if (p?.remoteId != null && serverConfigured) runCatching { api()?.let { (api, auth) -> api.untrack(auth, p.remoteId) } }
        dao.deleteProduct(productId)
    }

    suspend fun deleteEverything(): String {
        var msg = "All data on this phone deleted."
        if (serverConfigured && settings.token != null) {
            runCatching { api()?.let { (api, auth) -> api.deleteAccount(auth) } }
                .onSuccess { msg = "Your server account and all data on this phone were deleted." }
                .onFailure { msg = "Phone data deleted, but the server account could not be deleted: ${it.message}" }
        }
        dao.deleteAll(); settings.clearAll()
        return msg
    }

    suspend fun markAlertsRead() = dao.markAlertsRead()

    /** Background refresh of products with automated providers (WorkManager). */
    suspend fun refreshAll() {
        if (!serverConfigured) return
        for (p in dao.products()) {
            val store = Store.byId(p.storeId) ?: continue
            if (store.hasAuthorisedApi && p.remoteId != null) refresh(p.id, force = false)
        }
    }

    private suspend fun pushObservation(productId: Long, price: Double, mrp: Double?, availability: String, source: String) {
        if (!serverConfigured) return
        val p = dao.product(productId) ?: return
        runCatching {
            val (api, auth) = api() ?: return
            val remoteId = p.remoteId ?: p.url?.let { url -> api.track(auth, TrackIn(url, p.title)).id.also { dao.updateProduct(p.copy(remoteId = it)) } } ?: return
            api.observe(auth, remoteId, ObservationIn(price, mrp, availability, source, Instant.now().toString()))
        }
    }

    private suspend fun api(): Pair<PriceRaahiApi, String>? {
        val url = settings.state.value.serverUrl
        if (!url.startsWith("http")) return null
        val api = apiCache?.takeIf { it.first == url }?.second ?: PriceRaahiApi.create(url).also { apiCache = url to it }
        val token = settings.token ?: api.registerDevice(DeviceAuthIn("${Build.MANUFACTURER} ${Build.MODEL}")).token.also { settings.token = it }
        return api to "Bearer $token"
    }
}
