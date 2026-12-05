package com.priceraahi.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

/** REST client for the PriceRaahi server (see backend/ and docs/API.md). */
interface PriceRaahiApi {
    @POST("api/v1/auth/device") suspend fun registerDevice(@Body body: DeviceAuthIn): DeviceAuthOut
    @GET("api/v1/stores") suspend fun stores(): List<StoreOut>
    @POST("api/v1/products/identify") suspend fun identify(@Header("Authorization") auth: String, @Body body: UrlIn): IdentifyOut
    @POST("api/v1/products/track") suspend fun track(@Header("Authorization") auth: String, @Body body: TrackIn): ProductOut
    @GET("api/v1/user/tracked-products") suspend fun tracked(@Header("Authorization") auth: String): List<ProductOut>
    @DELETE("api/v1/products/{id}/track") suspend fun untrack(@Header("Authorization") auth: String, @Path("id") id: Long)
    @GET("api/v1/products/{id}/price") suspend fun price(@Header("Authorization") auth: String, @Path("id") id: Long): PriceOut
    @POST("api/v1/products/{id}/refresh") suspend fun refresh(@Header("Authorization") auth: String, @Path("id") id: Long): PriceOut
    @GET("api/v1/products/{id}/history") suspend fun history(@Header("Authorization") auth: String, @Path("id") id: Long, @Query("period") period: String = "all"): HistoryOut
    @POST("api/v1/products/{id}/observations") suspend fun observe(@Header("Authorization") auth: String, @Path("id") id: Long, @Body body: ObservationIn): RecordOut
    @GET("api/v1/products/{id}/compare") suspend fun compare(@Header("Authorization") auth: String, @Path("id") id: Long): CompareOut
    @POST("api/v1/alerts") suspend fun createAlert(@Header("Authorization") auth: String, @Body body: AlertIn): AlertOut
    @DELETE("api/v1/user") suspend fun deleteAccount(@Header("Authorization") auth: String)

    companion object {
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }
        fun create(baseUrl: String): PriceRaahiApi = Retrofit.Builder()
            .baseUrl(baseUrl.trimEnd('/') + "/")
            .client(OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build().create(PriceRaahiApi::class.java)
    }
}

@Serializable data class DeviceAuthIn(@SerialName("device_name") val deviceName: String)
@Serializable data class DeviceAuthOut(val token: String, @SerialName("user_id") val userId: Long)
@Serializable data class UrlIn(val url: String)
@Serializable data class TrackIn(val url: String, val title: String? = null, val variant: String? = null)
@Serializable data class StoreOut(val id: String, val name: String, val domain: String, @SerialName("provider_type") val providerType: String, val status: String, val automated: Boolean, val reason: String? = null)

@Serializable data class IdentifyOut(
    @SerialName("store_id") val storeId: String? = null,
    @SerialName("external_id") val externalId: String? = null,
    @SerialName("canonical_url") val canonicalUrl: String? = null,
    val supported: Boolean,
    val automated: Boolean,
    val reason: String? = null,
)

/** status: live (fetched now), cached (shown with its timestamp), unavailable (with reason). */
@Serializable data class PriceOut(
    @SerialName("store_product_id") val storeProductId: Long,
    val status: String,
    @SerialName("selling_price") val sellingPrice: Double? = null,
    val mrp: Double? = null,
    @SerialName("discount_amount") val discountAmount: Double? = null,
    @SerialName("discount_percent") val discountPercent: Double? = null,
    val availability: String = "unknown",
    @SerialName("delivery_charge") val deliveryCharge: Double? = null,
    val source: String? = null,
    val verification: String? = null,
    @SerialName("fetched_at") val fetchedAt: String? = null,
    val reason: String? = null,
)

@Serializable data class ProductOut(
    val id: Long,
    @SerialName("store_id") val storeId: String,
    @SerialName("external_id") val externalId: String? = null,
    @SerialName("product_url") val productUrl: String? = null,
    val title: String,
    val brand: String? = null,
    val model: String? = null,
    @SerialName("image_url") val imageUrl: String? = null,
    val variant: String? = null,
    val automated: Boolean = false,
    @SerialName("latest_price") val latestPrice: PriceOut? = null,
)

@Serializable data class RecordOut(
    @SerialName("selling_price") val sellingPrice: Double? = null,
    val mrp: Double? = null,
    val availability: String = "unknown",
    val source: String,
    val verification: String,
    @SerialName("recorded_at") val recordedAt: String,
)

@Serializable data class DealOut(val label: String, val reason: String)
@Serializable data class HistoryOut(val records: List<RecordOut>, val deal: DealOut? = null)
@Serializable data class ObservationIn(
    @SerialName("selling_price") val sellingPrice: Double,
    val mrp: Double? = null,
    val availability: String,
    val source: String,
    @SerialName("observed_at") val observedAt: String,
)

@Serializable data class OfferOut(
    @SerialName("store_id") val storeId: String,
    @SerialName("store_name") val storeName: String,
    val title: String,
    @SerialName("product_url") val productUrl: String,
    @SerialName("selling_price") val sellingPrice: Double? = null,
    val mrp: Double? = null,
    val availability: String = "unknown",
    @SerialName("delivery_charge") val deliveryCharge: Double? = null,
    @SerialName("fetched_at") val fetchedAt: String? = null,
    val source: String,
    @SerialName("match_reason") val matchReason: String,
)
@Serializable data class StoreGap(@SerialName("store_id") val storeId: String, @SerialName("store_name") val storeName: String, val reason: String)
@Serializable data class CompareOut(@SerialName("product_id") val productId: Long, val offers: List<OfferOut>, val unavailable: List<StoreGap>)
@Serializable data class AlertIn(@SerialName("store_product_id") val storeProductId: Long, @SerialName("target_price") val targetPrice: Double)
@Serializable data class AlertOut(val id: Long, @SerialName("store_product_id") val storeProductId: Long, @SerialName("target_price") val targetPrice: Double, @SerialName("is_active") val isActive: Boolean)
