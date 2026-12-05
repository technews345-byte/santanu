package com.priceraahi.app.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "store_products", indices = [Index(value = ["identityKey"], unique = true)])
data class StoreProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storeId: String,
    val externalId: String?,
    val url: String?,
    val title: String,
    val brand: String? = null,
    val model: String? = null,
    val imageUrl: String? = null,
    val variant: String? = null,
    val identityKey: String,
    val createdAt: Long,
    /** Id on the PriceRaahi server, when one is configured. */
    val remoteId: Long? = null,
    val targetPrice: Double? = null,
    val alertsEnabled: Boolean = true,
    /** Last reason the server gave for not having a price (shown with "Price unavailable"). */
    val unavailableReason: String? = null,
)

/**
 * One verified observation. [source]: amazon_paapi, flipkart_affiliate, screen, manual.
 * [verification]: api_verified (authorised API), user_confirmed (read from screen, confirmed), user_entered.
 */
@Entity(
    tableName = "price_records",
    foreignKeys = [ForeignKey(entity = StoreProductEntity::class, parentColumns = ["id"], childColumns = ["storeProductId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("storeProductId")],
)
data class PriceRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storeProductId: Long,
    val sellingPrice: Double?,
    val mrp: Double?,
    val availability: String,
    val source: String,
    val verification: String,
    val recordedAt: Long,
    val sourceTimestamp: Long? = null,
    val deliveryCharge: Double? = null,
)

@Entity(
    tableName = "alert_events",
    foreignKeys = [ForeignKey(entity = StoreProductEntity::class, parentColumns = ["id"], childColumns = ["storeProductId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("storeProductId")],
)
data class AlertEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storeProductId: Long,
    val type: String,
    val message: String,
    val price: Double?,
    val createdAt: Long,
    val read: Boolean = false,
)

@Dao
interface PriceDao {
    @Query("SELECT * FROM store_products ORDER BY createdAt DESC") fun observeProducts(): Flow<List<StoreProductEntity>>
    @Query("SELECT * FROM store_products ORDER BY createdAt DESC") suspend fun products(): List<StoreProductEntity>
    @Query("SELECT * FROM store_products WHERE id = :id") suspend fun product(id: Long): StoreProductEntity?
    @Query("SELECT * FROM store_products WHERE identityKey = :key") suspend fun productByKey(key: String): StoreProductEntity?
    @Insert(onConflict = OnConflictStrategy.ABORT) suspend fun insertProduct(p: StoreProductEntity): Long
    @Update suspend fun updateProduct(p: StoreProductEntity)
    @Query("DELETE FROM store_products WHERE id = :id") suspend fun deleteProduct(id: Long)

    @Query("SELECT * FROM price_records ORDER BY recordedAt") fun observeRecords(): Flow<List<PriceRecordEntity>>
    @Query("SELECT * FROM price_records WHERE storeProductId = :productId ORDER BY recordedAt") suspend fun records(productId: Long): List<PriceRecordEntity>
    @Insert suspend fun insertRecord(r: PriceRecordEntity): Long

    @Query("SELECT * FROM alert_events ORDER BY createdAt DESC") fun observeAlerts(): Flow<List<AlertEventEntity>>
    @Query("SELECT * FROM alert_events WHERE storeProductId = :productId AND type = :type ORDER BY createdAt DESC LIMIT 1")
    suspend fun lastAlert(productId: Long, type: String): AlertEventEntity?
    @Insert suspend fun insertAlert(a: AlertEventEntity): Long
    @Query("UPDATE alert_events SET read = 1") suspend fun markAlertsRead()

    @Query("DELETE FROM store_products") suspend fun deleteAll()
}

@Database(entities = [StoreProductEntity::class, PriceRecordEntity::class, AlertEventEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): PriceDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "priceraahi.db").build()
    }
}
