package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

enum class PhotoSyncAction {
    UPLOAD,
    CLEAR_REMOTE_PHOTO,
}

enum class PhotoSyncStatus {
    PENDING,
    UPLOADING,
    FAILED,
}

@Entity(tableName = "cached_products")
data class CachedProductEntity(
    @PrimaryKey val id: String,
    val storeId: String,
    val name: String,
    val sku: String,
    val barcode: String,
    val category: String,
    val basePriceExclTax: Double,
    val totalStock: Int,
    val lowStockThreshold: Int,
    val variantsJson: String,
    val updatedAtMillis: Long,
    val photoUri: String? = null,
    val photoUrisJson: String = "[]",
    val unitCostUsd: Double = 0.0,
    val discountEnabled: Boolean = false,
    val discountType: String = "PERCENT",
    val discountValue: Double = 0.0,
    val videosJson: String = "[]",
)

@Entity(tableName = "pending_photo_uploads")
data class PendingPhotoUploadEntity(
    @PrimaryKey val uploadId: String,
    val productId: String,
    val storeId: String,
    val localFilePath: String,
    val remoteUrl: String? = null,
    val isCover: Boolean = false,
    val sortOrder: Int = 0,
    val action: String = PhotoSyncAction.UPLOAD.name,
    val status: String = PhotoSyncStatus.PENDING.name,
    val errorMessage: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "pending_video_uploads")
data class PendingVideoUploadEntity(
    @PrimaryKey val uploadId: String,
    val productId: String,
    val storeId: String,
    val localFilePath: String,
    val thumbnailPath: String = "",
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val sortOrder: Int = 0,
    val action: String = PhotoSyncAction.UPLOAD.name,
    val status: String = PhotoSyncStatus.PENDING.name,
    val errorMessage: String? = null,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "cached_sales")
data class CachedSaleEntity(
    @PrimaryKey val id: String,
    val storeId: String,
    val folioNumber: String,
    val customerName: String,
    val totalAmount: Double,
    val currency: String,
    val paymentMethod: String,
    val status: String,
    val createdAtMillis: Long,
)

@Entity(tableName = "encrypted_backups")
data class EncryptedBackupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val storeId: String,
    val storeName: String,
    val digestSha256: String,
    val encryptedPayload: String,
    val createdAtMillis: Long,
)

@Dao
interface KobaltCacheDao {
    @Query("SELECT * FROM cached_products WHERE storeId = :storeId ORDER BY name ASC")
    fun observeProducts(storeId: String): Flow<List<CachedProductEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProducts(items: List<CachedProductEntity>)

    @Query("UPDATE cached_products SET photoUri = :photoUri WHERE id = :productId")
    suspend fun updateProductPhotoUri(productId: String, photoUri: String?)

    @Query("UPDATE cached_products SET photoUri = :photoUri, photoUrisJson = :photoUrisJson WHERE id = :productId")
    suspend fun updateProductGallery(productId: String, photoUri: String?, photoUrisJson: String)

    @Query("UPDATE cached_products SET videosJson = :videosJson WHERE id = :productId")
    suspend fun updateProductVideos(productId: String, videosJson: String)

    @Query("DELETE FROM cached_products WHERE id = :productId")
    suspend fun deleteProductById(productId: String)

    @Query("DELETE FROM cached_products WHERE storeId = :storeId")
    suspend fun clearProductsForStore(storeId: String)

    @Query("SELECT * FROM pending_photo_uploads WHERE storeId = :storeId ORDER BY sortOrder ASC, updatedAtMillis ASC")
    fun observePendingPhotoUploads(storeId: String): Flow<List<PendingPhotoUploadEntity>>

    @Query("SELECT * FROM pending_photo_uploads WHERE productId = :productId ORDER BY sortOrder ASC, updatedAtMillis ASC")
    suspend fun getPendingPhotoUploadsForProduct(productId: String): List<PendingPhotoUploadEntity>

    @Query("SELECT * FROM pending_photo_uploads WHERE uploadId = :uploadId LIMIT 1")
    suspend fun getPendingPhotoUploadById(uploadId: String): PendingPhotoUploadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingPhotoUpload(item: PendingPhotoUploadEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingPhotoUploads(items: List<PendingPhotoUploadEntity>)

    @Query("DELETE FROM pending_photo_uploads WHERE uploadId = :uploadId")
    suspend fun deletePendingPhotoUploadById(uploadId: String)

    @Query("DELETE FROM pending_photo_uploads WHERE productId = :productId")
    suspend fun deletePendingPhotoUploadsForProduct(productId: String)

    @Query("DELETE FROM pending_photo_uploads WHERE storeId = :storeId")
    suspend fun clearPendingPhotoUploadsForStore(storeId: String)

    @Query("SELECT * FROM pending_video_uploads WHERE storeId = :storeId ORDER BY sortOrder ASC, updatedAtMillis ASC")
    fun observePendingVideoUploads(storeId: String): Flow<List<PendingVideoUploadEntity>>

    @Query("SELECT * FROM pending_video_uploads WHERE productId = :productId ORDER BY sortOrder ASC, updatedAtMillis ASC")
    suspend fun getPendingVideoUploadsForProduct(productId: String): List<PendingVideoUploadEntity>

    @Query("SELECT * FROM pending_video_uploads WHERE uploadId = :uploadId LIMIT 1")
    suspend fun getPendingVideoUploadById(uploadId: String): PendingVideoUploadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingVideoUpload(item: PendingVideoUploadEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPendingVideoUploads(items: List<PendingVideoUploadEntity>)

    @Query("DELETE FROM pending_video_uploads WHERE uploadId = :uploadId")
    suspend fun deletePendingVideoUploadById(uploadId: String)

    @Query("DELETE FROM pending_video_uploads WHERE productId = :productId")
    suspend fun deletePendingVideoUploadsForProduct(productId: String)

    @Query("DELETE FROM pending_video_uploads WHERE storeId = :storeId")
    suspend fun clearPendingVideoUploadsForStore(storeId: String)

    @Query("SELECT * FROM cached_sales WHERE storeId = :storeId ORDER BY createdAtMillis DESC")
    fun observeSales(storeId: String): Flow<List<CachedSaleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSales(items: List<CachedSaleEntity>)

    @Query("DELETE FROM cached_sales WHERE storeId = :storeId")
    suspend fun clearSalesForStore(storeId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBackup(backup: EncryptedBackupEntity)

    @Query("SELECT * FROM encrypted_backups WHERE storeId = :storeId ORDER BY createdAtMillis DESC LIMIT 10")
    fun observeBackups(storeId: String): Flow<List<EncryptedBackupEntity>>

    @Query("DELETE FROM encrypted_backups WHERE storeId = :storeId")
    suspend fun clearBackupsForStore(storeId: String)
}

@Database(
    entities = [
        CachedProductEntity::class,
        PendingPhotoUploadEntity::class,
        PendingVideoUploadEntity::class,
        CachedSaleEntity::class,
        EncryptedBackupEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class KobaltDatabase : RoomDatabase() {
    abstract fun cacheDao(): KobaltCacheDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_products ADD COLUMN photoUri TEXT")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_photo_uploads (
                        productId TEXT NOT NULL PRIMARY KEY,
                        storeId TEXT NOT NULL,
                        localFilePath TEXT NOT NULL,
                        action TEXT NOT NULL,
                        status TEXT NOT NULL,
                        errorMessage TEXT,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_products ADD COLUMN unitCostUsd REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_products ADD COLUMN discountEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE cached_products ADD COLUMN discountType TEXT NOT NULL DEFAULT 'PERCENT'")
                db.execSQL("ALTER TABLE cached_products ADD COLUMN discountValue REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_products ADD COLUMN photoUrisJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_photo_uploads_new (
                        uploadId TEXT NOT NULL PRIMARY KEY,
                        productId TEXT NOT NULL,
                        storeId TEXT NOT NULL,
                        localFilePath TEXT NOT NULL,
                        remoteUrl TEXT,
                        isCover INTEGER NOT NULL DEFAULT 0,
                        sortOrder INTEGER NOT NULL DEFAULT 0,
                        action TEXT NOT NULL,
                        status TEXT NOT NULL,
                        errorMessage TEXT,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO pending_photo_uploads_new (
                        uploadId, productId, storeId, localFilePath, remoteUrl, isCover, sortOrder, action, status, errorMessage, updatedAtMillis
                    )
                    SELECT productId, productId, storeId, localFilePath, NULL, 1, 0, action, status, errorMessage, updatedAtMillis
                    FROM pending_photo_uploads
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE pending_photo_uploads")
                db.execSQL("ALTER TABLE pending_photo_uploads_new RENAME TO pending_photo_uploads")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cached_products ADD COLUMN videosJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_video_uploads (
                        uploadId TEXT NOT NULL PRIMARY KEY,
                        productId TEXT NOT NULL,
                        storeId TEXT NOT NULL,
                        localFilePath TEXT NOT NULL,
                        thumbnailPath TEXT NOT NULL DEFAULT '',
                        durationMs INTEGER NOT NULL DEFAULT 0,
                        sizeBytes INTEGER NOT NULL DEFAULT 0,
                        sortOrder INTEGER NOT NULL DEFAULT 0,
                        action TEXT NOT NULL,
                        status TEXT NOT NULL,
                        errorMessage TEXT,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var instance: KobaltDatabase? = null

        fun getInstance(context: Context): KobaltDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KobaltDatabase::class.java,
                    "kobaltpos_offline_cache.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
