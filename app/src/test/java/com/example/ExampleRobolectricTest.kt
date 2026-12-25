package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.util.CryptoAes256
import com.example.util.VersionUtils
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read kobaltPOS app name and PackageManager version from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("kobaltPOS", appName)

        val versionInfo = VersionUtils.getAppVersionInfo(context)
        assertTrue(versionInfo.versionName.startsWith("V "))
        assertEquals(BuildConfig.VERSION_NAME, versionInfo.versionName)
        assertEquals(BuildConfig.VERSION_CODE.toLong(), versionInfo.versionCode)
        assertTrue(versionInfo.versionCode >= 20L)
    }

    @Test
    fun `aes256 gcm round trip encryption and digest`() {
        val storeId = "store_test_8225"
        val secretJson = """{"store":"kobaltPOS","total":4820.50}"""
        val encrypted = CryptoAes256.encrypt(secretJson, storeId)
        val decrypted = CryptoAes256.decrypt(encrypted, storeId)
        assertEquals(secretJson, decrypted)

        val digest = CryptoAes256.sha256Digest(encrypted)
        assertEquals(64, digest.length)
    }

    @Test
    fun `stageProductPhoto scales oversized image down to 1080px jpeg in filesDir`() = kotlinx.coroutines.test.runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val srcFile = java.io.File(context.cacheDir, "raw_oversized_test.jpg")
        val rawBmp = android.graphics.Bitmap.createBitmap(2160, 1440, android.graphics.Bitmap.Config.ARGB_8888)
        java.io.FileOutputStream(srcFile).use { fos ->
            rawBmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, fos)
        }
        rawBmp.recycle()

        val result = com.example.util.ProductImageProcessor.stageProductPhoto(
            context = context,
            storeId = "store_test",
            sourceUri = android.net.Uri.fromFile(srcFile),
        )
        assertTrue(result.isSuccess)
        val staged = result.getOrThrow()
        assertTrue(staged.width <= 1080)
        assertTrue(staged.height <= 1080)
        assertTrue(java.io.File(staged.filePath).exists())
        com.example.util.ProductImageProcessor.deleteStagedFile(staged.filePath)
        srcFile.delete()
    }

    @Test
    fun `room v2 database stores product photoUri and pending photo upload queue`() = kotlinx.coroutines.test.runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = androidx.room.Room.inMemoryDatabaseBuilder(
            context,
            com.example.data.local.KobaltDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            val dao = db.cacheDao()
            dao.upsertProducts(
                listOf(
                    com.example.data.local.CachedProductEntity(
                        id = "prod_1",
                        storeId = "store_1",
                        name = "Gorra Prueba",
                        sku = "SKU-1",
                        barcode = "123",
                        category = "Gorras",
                        basePriceExclTax = 15.0,
                        totalStock = 5,
                        lowStockThreshold = 2,
                        variantsJson = "[]",
                        updatedAtMillis = 1000L,
                        photoUri = "https://i.ibb.co/demo/gorra.jpg",
                    )
                )
            )
            dao.upsertPendingPhotoUpload(
                com.example.data.local.PendingPhotoUploadEntity(
                    uploadId = "prod_1::0::prod_1.jpg",
                    productId = "prod_1",
                    storeId = "store_1",
                    localFilePath = "/tmp/prod_1.jpg",
                    isCover = true,
                    sortOrder = 0,
                    action = com.example.data.local.PhotoSyncAction.UPLOAD.name,
                    status = com.example.data.local.PhotoSyncStatus.PENDING.name,
                )
            )
            val pending = dao.getPendingPhotoUploadsForProduct("prod_1")
            assertEquals(1, pending.size)
            assertEquals("store_1", pending.first().storeId)
            assertEquals("/tmp/prod_1.jpg", pending.first().localFilePath)

            dao.updateProductGallery("prod_1", null, "[]")
            dao.deletePendingPhotoUploadsForProduct("prod_1")
            assertTrue(dao.getPendingPhotoUploadsForProduct("prod_1").isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun `room v4 persists product discount fields and migrates cleanly from v3`() = kotlinx.coroutines.test.runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "kobalt_migration_3_4_test.db"
        context.deleteDatabase(dbName)

        // Create a v3 SQLite schema manually without product discount columns
        val openHelper = object : android.database.sqlite.SQLiteOpenHelper(context, dbName, null, 3) {
            override fun onCreate(sqLite: android.database.sqlite.SQLiteDatabase) {
                sqLite.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_products (
                        id TEXT NOT NULL PRIMARY KEY,
                        storeId TEXT NOT NULL,
                        name TEXT NOT NULL,
                        sku TEXT NOT NULL,
                        barcode TEXT NOT NULL,
                        category TEXT NOT NULL,
                        basePriceExclTax REAL NOT NULL,
                        totalStock INTEGER NOT NULL,
                        lowStockThreshold INTEGER NOT NULL,
                        variantsJson TEXT NOT NULL,
                        updatedAtMillis INTEGER NOT NULL,
                        photoUri TEXT,
                        unitCostUsd REAL NOT NULL
                    )
                    """.trimIndent()
                )
                sqLite.execSQL(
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
                sqLite.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_sales (
                        id TEXT NOT NULL PRIMARY KEY,
                        storeId TEXT NOT NULL,
                        folioNumber TEXT NOT NULL,
                        customerName TEXT NOT NULL,
                        totalAmount REAL NOT NULL,
                        currency TEXT NOT NULL,
                        paymentMethod TEXT NOT NULL,
                        status TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                sqLite.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS encrypted_backups (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        storeId TEXT NOT NULL,
                        storeName TEXT NOT NULL,
                        digestSha256 TEXT NOT NULL,
                        encryptedPayload TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                sqLite.execSQL(
                    """
                    INSERT INTO cached_products (id, storeId, name, sku, barcode, category, basePriceExclTax, totalStock, lowStockThreshold, variantsJson, updatedAtMillis, photoUri, unitCostUsd)
                    VALUES ('p_legacy', 'store_1', 'Franela Clásica', 'SKU-9', '7501', 'Franelas', 18.0, 12, 3, '[]', 1000, NULL, 9.0)
                    """.trimIndent()
                )
            }
            override fun onUpgrade(sqLite: android.database.sqlite.SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        openHelper.writableDatabase.close()
        openHelper.close()

        val roomDb = androidx.room.Room.databaseBuilder(
            context,
            com.example.data.local.KobaltDatabase::class.java,
            dbName,
        )
            .addMigrations(
                com.example.data.local.KobaltDatabase.MIGRATION_3_4,
                com.example.data.local.KobaltDatabase.MIGRATION_4_5,
                com.example.data.local.KobaltDatabase.MIGRATION_5_6,
            )
            .allowMainThreadQueries()
            .build()
        try {
            val dao = roomDb.cacheDao()
            val migrated = dao.observeProducts("store_1").first()
            assertEquals(1, migrated.size)
            assertEquals(false, migrated[0].discountEnabled)
            assertEquals("PERCENT", migrated[0].discountType)
            assertEquals(0.0, migrated[0].discountValue, 0.001)

            dao.upsertProducts(
                listOf(
                    migrated[0].copy(
                        discountEnabled = true,
                        discountType = "FIXED",
                        discountValue = 3.5,
                    )
                )
            )
            val updated = dao.observeProducts("store_1").first().first()
            assertTrue(updated.discountEnabled)
            assertEquals("FIXED", updated.discountType)
            assertEquals(3.5, updated.discountValue, 0.001)
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `room v5 supports multiple photo uploads per product and migrates cleanly from v4`() = kotlinx.coroutines.test.runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "kobalt_migration_4_5_test.db"
        context.deleteDatabase(dbName)

        // Create a v4 SQLite schema manually
        val openHelper = object : android.database.sqlite.SQLiteOpenHelper(context, dbName, null, 4) {
            override fun onCreate(sqLite: android.database.sqlite.SQLiteDatabase) {
                sqLite.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_products (
                        id TEXT NOT NULL PRIMARY KEY,
                        storeId TEXT NOT NULL,
                        name TEXT NOT NULL,
                        sku TEXT NOT NULL,
                        barcode TEXT NOT NULL,
                        category TEXT NOT NULL,
                        basePriceExclTax REAL NOT NULL,
                        totalStock INTEGER NOT NULL,
                        lowStockThreshold INTEGER NOT NULL,
                        variantsJson TEXT NOT NULL,
                        updatedAtMillis INTEGER NOT NULL,
                        photoUri TEXT,
                        unitCostUsd REAL NOT NULL,
                        discountEnabled INTEGER NOT NULL,
                        discountType TEXT NOT NULL,
                        discountValue REAL NOT NULL
                    )
                    """.trimIndent()
                )
                sqLite.execSQL(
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
                sqLite.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_sales (
                        id TEXT NOT NULL PRIMARY KEY,
                        storeId TEXT NOT NULL,
                        folioNumber TEXT NOT NULL,
                        customerName TEXT NOT NULL,
                        totalAmount REAL NOT NULL,
                        currency TEXT NOT NULL,
                        paymentMethod TEXT NOT NULL,
                        status TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                sqLite.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS encrypted_backups (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        storeId TEXT NOT NULL,
                        storeName TEXT NOT NULL,
                        digestSha256 TEXT NOT NULL,
                        encryptedPayload TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                sqLite.execSQL(
                    """
                    INSERT INTO cached_products (id, storeId, name, sku, barcode, category, basePriceExclTax, totalStock, lowStockThreshold, variantsJson, updatedAtMillis, photoUri, unitCostUsd, discountEnabled, discountType, discountValue)
                    VALUES ('p_v4', 'store_1', 'Camisa V4', 'SKU-4', '7504', 'Franelas', 20.0, 5, 2, '[]', 2000, 'file:///tmp/v4.jpg', 10.0, 0, 'PERCENT', 0.0)
                    """.trimIndent()
                )
                sqLite.execSQL(
                    """
                    INSERT INTO pending_photo_uploads (productId, storeId, localFilePath, action, status, errorMessage, updatedAtMillis)
                    VALUES ('p_v4', 'store_1', '/tmp/v4.jpg', 'UPLOAD', 'PENDING', NULL, 2000)
                    """.trimIndent()
                )
            }
            override fun onUpgrade(sqLite: android.database.sqlite.SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        openHelper.writableDatabase.close()
        openHelper.close()

        val roomDb = androidx.room.Room.databaseBuilder(
            context,
            com.example.data.local.KobaltDatabase::class.java,
            dbName,
        )
            .addMigrations(
                com.example.data.local.KobaltDatabase.MIGRATION_4_5,
                com.example.data.local.KobaltDatabase.MIGRATION_5_6,
            )
            .allowMainThreadQueries()
            .build()
        try {
            val dao = roomDb.cacheDao()
            val migratedProducts = dao.observeProducts("store_1").first()
            assertEquals(1, migratedProducts.size)
            assertEquals("[]", migratedProducts[0].photoUrisJson)

            val migratedQueue = dao.getPendingPhotoUploadsForProduct("p_v4")
            assertEquals(1, migratedQueue.size)
            assertEquals(true, migratedQueue[0].isCover)
            assertEquals("/tmp/v4.jpg", migratedQueue[0].localFilePath)

            // Now add a second queued photo for the same product
            dao.upsertPendingPhotoUpload(
                com.example.data.local.PendingPhotoUploadEntity(
                    uploadId = "p_v4::1::extra.jpg",
                    productId = "p_v4",
                    storeId = "store_1",
                    localFilePath = "/tmp/extra.jpg",
                    isCover = false,
                    sortOrder = 1,
                )
            )
            assertEquals(2, dao.getPendingPhotoUploadsForProduct("p_v4").size)
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `room v6 preserves product photos and migrates cleanly from v5`() = kotlinx.coroutines.test.runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "kobalt_migration_5_6_test.db"
        context.deleteDatabase(dbName)

        val openHelper = object : android.database.sqlite.SQLiteOpenHelper(context, dbName, null, 5) {
            override fun onCreate(sqLite: android.database.sqlite.SQLiteDatabase) {
                sqLite.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_products (
                        id TEXT NOT NULL PRIMARY KEY,
                        storeId TEXT NOT NULL,
                        name TEXT NOT NULL,
                        sku TEXT NOT NULL,
                        barcode TEXT NOT NULL,
                        category TEXT NOT NULL,
                        basePriceExclTax REAL NOT NULL,
                        totalStock INTEGER NOT NULL,
                        lowStockThreshold INTEGER NOT NULL,
                        variantsJson TEXT NOT NULL,
                        updatedAtMillis INTEGER NOT NULL,
                        photoUri TEXT,
                        photoUrisJson TEXT NOT NULL,
                        unitCostUsd REAL NOT NULL,
                        discountEnabled INTEGER NOT NULL,
                        discountType TEXT NOT NULL,
                        discountValue REAL NOT NULL
                    )
                    """.trimIndent()
                )
                sqLite.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS pending_photo_uploads (
                        uploadId TEXT NOT NULL PRIMARY KEY,
                        productId TEXT NOT NULL,
                        storeId TEXT NOT NULL,
                        localFilePath TEXT NOT NULL,
                        remoteUrl TEXT,
                        isCover INTEGER NOT NULL,
                        sortOrder INTEGER NOT NULL,
                        action TEXT NOT NULL,
                        status TEXT NOT NULL,
                        errorMessage TEXT,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                sqLite.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_sales (
                        id TEXT NOT NULL PRIMARY KEY,
                        storeId TEXT NOT NULL,
                        folioNumber TEXT NOT NULL,
                        customerName TEXT NOT NULL,
                        totalAmount REAL NOT NULL,
                        currency TEXT NOT NULL,
                        paymentMethod TEXT NOT NULL,
                        status TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                sqLite.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS encrypted_backups (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        storeId TEXT NOT NULL,
                        storeName TEXT NOT NULL,
                        digestSha256 TEXT NOT NULL,
                        encryptedPayload TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                sqLite.execSQL(
                    """
                    INSERT INTO cached_products (id, storeId, name, sku, barcode, category, basePriceExclTax, totalStock, lowStockThreshold, variantsJson, updatedAtMillis, photoUri, photoUrisJson, unitCostUsd, discountEnabled, discountType, discountValue)
                    VALUES ('p_v5', 'store_1', 'Gorra V5', 'SKU-5', '7505', 'Gorras', 25.0, 9, 2, '[]', 3000, 'https://i.ibb.co/demo/v5.jpg', '["https://i.ibb.co/demo/v5.jpg"]', 12.0, 0, 'PERCENT', 0.0)
                    """.trimIndent()
                )
            }
            override fun onUpgrade(sqLite: android.database.sqlite.SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        openHelper.writableDatabase.close()
        openHelper.close()

        val roomDb = androidx.room.Room.databaseBuilder(
            context,
            com.example.data.local.KobaltDatabase::class.java,
            dbName,
        )
            .addMigrations(com.example.data.local.KobaltDatabase.MIGRATION_5_6)
            .allowMainThreadQueries()
            .build()
        try {
            val dao = roomDb.cacheDao()
            val migratedProducts = dao.observeProducts("store_1").first()
            assertEquals(1, migratedProducts.size)
            assertEquals("https://i.ibb.co/demo/v5.jpg", migratedProducts[0].photoUri)
            assertEquals("[]", migratedProducts[0].videosJson)
            assertTrue(dao.observePendingVideoUploads("store_1").first().isEmpty())
        } finally {
            roomDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun `sharePdfToWhatsApp prefers WhatsApp, falls back to Business, then system chooser with FileProvider URI`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val shadowApp = org.robolectric.Shadows.shadowOf(app)
        val shadowPm = org.robolectric.Shadows.shadowOf(app.packageManager)

        val exportsDir = java.io.File(app.cacheDir, "exports").apply { mkdirs() }
        val pdfFile = java.io.File(exportsDir, com.example.util.PdfReportGenerator.layawayPdfFileName("AP-TEST")).apply {
            writeBytes("%PDF-1.4\n%%EOF".toByteArray())
        }

        try {
            val uri = com.example.util.PdfReportGenerator.getShareUri(app, pdfFile)
            assertEquals("content", uri.scheme)
            assertEquals("${app.packageName}.fileprovider", uri.authority)
            assertTrue(uri.path?.contains("Apartado_AP-TEST.pdf") == true)

            com.example.util.PdfReportGenerator.shareFileIntent(
                context = app,
                file = pdfFile,
                mimeType = "application/pdf",
                chooserTitle = "Compartir comprobante",
            )
            val directChooser = shadowApp.nextStartedActivity
            assertEquals(android.content.Intent.ACTION_CHOOSER, directChooser.action)
            assertTrue((directChooser.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)

            val greeting = "¡Hola! Adjunto tu comprobante en PDF."

            // 1. Neither WhatsApp nor Business installed -> Android chooser
            val launchedChooser = com.example.util.WhatsAppReceiptHelper.sharePdfToWhatsApp(
                context = app,
                pdfFile = pdfFile,
                greetingText = greeting,
                chooserTitle = "Enviar comprobante por WhatsApp",
                customerPhone = "0412-555-0199",
            )
            assertTrue(launchedChooser)
            val chooserIntent = shadowApp.nextStartedActivity
            assertEquals(android.content.Intent.ACTION_CHOOSER, chooserIntent.action)
            @Suppress("DEPRECATION")
            val wrapped = chooserIntent.getParcelableExtra<android.content.Intent>(android.content.Intent.EXTRA_INTENT)!!
            assertEquals(android.content.Intent.ACTION_SEND, wrapped.action)
            assertEquals("application/pdf", wrapped.type)
            assertEquals(greeting, wrapped.getStringExtra(android.content.Intent.EXTRA_TEXT))
            assertEquals("584125550199@s.whatsapp.net", wrapped.getStringExtra("jid"))
            assertTrue((wrapped.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
            @Suppress("DEPRECATION")
            val streamUri = wrapped.getParcelableExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM)!!
            assertEquals("${app.packageName}.fileprovider", streamUri.authority)

            // 2. Register WhatsApp Business only -> resolves directly to com.whatsapp.w4b
            val businessProbe = com.example.util.WhatsAppReceiptHelper.buildSharePdfIntent(
                context = app,
                pdfFile = pdfFile,
                greetingText = greeting,
                targetPackage = com.example.util.WhatsAppReceiptHelper.WHATSAPP_BUSINESS_PACKAGE,
                customerPhone = "0412-555-0199",
            )
            val businessResolve = android.content.pm.ResolveInfo().apply {
                activityInfo = android.content.pm.ActivityInfo().apply {
                    packageName = com.example.util.WhatsAppReceiptHelper.WHATSAPP_BUSINESS_PACKAGE
                    name = "com.whatsapp.ContactPicker"
                }
            }
            shadowPm.addResolveInfoForIntent(businessProbe, businessResolve)

            assertTrue(
                com.example.util.WhatsAppReceiptHelper.sharePdfToWhatsApp(
                    context = app,
                    pdfFile = pdfFile,
                    greetingText = greeting,
                    customerPhone = "0412-555-0199",
                )
            )
            val launchedBusiness = shadowApp.nextStartedActivity
            assertEquals(android.content.Intent.ACTION_SEND, launchedBusiness.action)
            assertEquals(com.example.util.WhatsAppReceiptHelper.WHATSAPP_BUSINESS_PACKAGE, launchedBusiness.`package`)

            // 3. Register standard WhatsApp as well -> standard WhatsApp wins priority
            val waProbe = com.example.util.WhatsAppReceiptHelper.buildSharePdfIntent(
                context = app,
                pdfFile = pdfFile,
                greetingText = greeting,
                targetPackage = com.example.util.WhatsAppReceiptHelper.WHATSAPP_PACKAGE,
                customerPhone = "0412-555-0199",
            )
            val waResolve = android.content.pm.ResolveInfo().apply {
                activityInfo = android.content.pm.ActivityInfo().apply {
                    packageName = com.example.util.WhatsAppReceiptHelper.WHATSAPP_PACKAGE
                    name = "com.whatsapp.ContactPicker"
                }
            }
            shadowPm.addResolveInfoForIntent(waProbe, waResolve)

            assertTrue(
                com.example.util.WhatsAppReceiptHelper.sharePdfToWhatsApp(
                    context = app,
                    pdfFile = pdfFile,
                    greetingText = greeting,
                    customerPhone = "0412-555-0199",
                )
            )
            val launchedWa = shadowApp.nextStartedActivity
            assertEquals(android.content.Intent.ACTION_SEND, launchedWa.action)
            assertEquals(com.example.util.WhatsAppReceiptHelper.WHATSAPP_PACKAGE, launchedWa.`package`)
        } finally {
            pdfFile.delete()
        }
    }
}
