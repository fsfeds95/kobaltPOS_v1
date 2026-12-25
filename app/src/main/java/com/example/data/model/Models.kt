package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CurrencyType(val symbol: String, val label: String) {
    USD("$", "USD ($)"),
    BS("Bs ", "Bolívares (Bs)")
}

enum class ThemePreference(val label: String) {
    LIGHT("Claro"),
    DARK("Oscuro"),
    SYSTEM("Sistema")
}

enum class MemberRole(val label: String) {
    OWNER("Dueño"),
    ADMIN("Gerente"),
    CASHIER("Cajero")
}

enum class MemberStatus(val label: String) {
    ACTIVE("Activo"),
    INVITED("Invitado"),
    DISABLED("Deshabilitado")
}

enum class BarcodeFormatType(val label: String) {
    BARCODE("Código de Barras"),
    QR("Código QR")
}

enum class PaymentMethodType(val label: String) {
    CASH("Efectivo"),
    CARD("Tarjeta"),
    MOBILE_PAY("Pago móvil"),
    MIXED("Mixto")
}

enum class SaleStatusType(val label: String) {
    COMPLETED("Completada"),
    VOIDED("Anulada")
}

enum class DiscountType(val label: String) {
    FIXED("Monto"),
    PERCENT("Porcentaje")
}

enum class LayawayStatus(val label: String) {
    OPEN("Activo"),
    COMPLETED("Completado"),
    CANCELLED("Cancelado")
}

enum class NotificationCategory(val label: String) {
    LOW_STOCK("Alertas"),
    SALE("Ventas"),
    SYSTEM("Sistema")
}

enum class DashboardWidgetType(val id: String, val title: String, val subtitle: String) {
    SALES_KPI("sales_kpi", "Resumen de ventas hoy", "Total cobrado, tickets y comparativa"),
    QUICK_ACTIONS("quick_actions", "Accesos rápidos", "Venta rápida, Escanear, Nuevo producto y Reportes"),
    LOW_STOCK_ALERTS("low_stock", "Alertas de stock bajo", "Prendas y gorras por debajo del mínimo"),
    RECENT_SALES("recent_sales", "Últimas ventas", "Tickets recientes y estado de sincronización"),
    INVENTORY_SNAPSHOT("inventory_snapshot", "Estado del inventario", "SKUs activos y unidades totales")
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val activeStoreId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("userId", userId)
        put("displayName", displayName.ifBlank { "Usuario" }.take(100))
        email?.takeIf { it.isNotBlank() }?.let { put("email", it.take(200)) }
        photoUrl?.takeIf { it.isNotBlank() }?.let { put("photoUrl", it.take(1000)) }
        activeStoreId?.takeIf { it.isNotBlank() }?.let { put("activeStoreId", it.take(128)) }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class StoreCode(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val storeName: String = "",
    val joinCode: String = "",
    val ownerUid: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = mapOf(
        "storeId" to storeId,
        "storeName" to storeName.take(100),
        "joinCode" to joinCode,
        "ownerUid" to ownerUid,
        "active" to active,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
    )
}

@Keep
@IgnoreExtraProperties
data class Store(
    @DocumentId val id: String = "",
    val joinCode: String = "",
    val name: String = "Mi Tienda kobaltPOS",
    val ownerUid: String = "",
    val memberUids: List<String> = emptyList(),
    val primaryCurrency: String = CurrencyType.USD.name,
    val exchangeRateBsPerUsd: Double = 45.0,
    val taxRatePercent: Double = 16.0,
    val lowStockDefaultThreshold: Int = 5,
    val autoBackupEnabled: Boolean = true,
    val encryptedBackupDigest: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("joinCode", joinCode)
        put("name", name.ifBlank { "Mi Tienda kobaltPOS" }.take(100))
        put("ownerUid", ownerUid)
        put("memberUids", memberUids.distinct().take(25))
        put("primaryCurrency", primaryCurrency)
        put("exchangeRateBsPerUsd", exchangeRateBsPerUsd.coerceAtLeast(0.01))
        put("taxRatePercent", taxRatePercent.coerceIn(0.0, 100.0))
        put("lowStockDefaultThreshold", lowStockDefaultThreshold.coerceIn(0, 10000))
        put("autoBackupEnabled", autoBackupEnabled)
        encryptedBackupDigest?.takeIf { it.isNotBlank() }?.let { put("encryptedBackupDigest", it.take(512)) }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class MemberPermissions(
    val canCreateProducts: Boolean = true,
    val canEditPrices: Boolean = false,
    val canAdjustStock: Boolean = true,
    val canProcessSales: Boolean = true,
    val canViewReports: Boolean = false,
    val canExportPdf: Boolean = false,
    val canManageUsers: Boolean = false,
) {
    fun toMap(): Map<String, Any> = mapOf(
        "canCreateProducts" to canCreateProducts,
        "canEditPrices" to canEditPrices,
        "canAdjustStock" to canAdjustStock,
        "canProcessSales" to canProcessSales,
        "canViewReports" to canViewReports,
        "canExportPdf" to canExportPdf,
        "canManageUsers" to canManageUsers,
    )

    companion object {
        fun forRole(role: MemberRole): MemberPermissions = when (role) {
            MemberRole.OWNER -> MemberPermissions(
                canCreateProducts = true,
                canEditPrices = true,
                canAdjustStock = true,
                canProcessSales = true,
                canViewReports = true,
                canExportPdf = true,
                canManageUsers = true,
            )
            MemberRole.ADMIN -> MemberPermissions(
                canCreateProducts = true,
                canEditPrices = true,
                canAdjustStock = true,
                canProcessSales = true,
                canViewReports = true,
                canExportPdf = false,
                canManageUsers = false,
            )
            MemberRole.CASHIER -> MemberPermissions(
                canCreateProducts = false,
                canEditPrices = false,
                canAdjustStock = false,
                canProcessSales = true,
                canViewReports = false,
                canExportPdf = false,
                canManageUsers = false,
            )
        }
    }
}

@Keep
@IgnoreExtraProperties
data class StoreMember(
    @DocumentId val id: String = "",
    val uid: String = "",
    val storeId: String = "",
    val memberUids: List<String> = emptyList(),
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    val role: String = MemberRole.CASHIER.name,
    val status: String = MemberStatus.ACTIVE.name,
    val permissions: MemberPermissions = MemberPermissions(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("uid", uid)
        put("storeId", storeId)
        put("memberUids", memberUids.distinct().take(25))
        put("displayName", displayName.ifBlank { "Miembro" }.take(100))
        email?.takeIf { it.isNotBlank() }?.let { put("email", it.take(200)) }
        photoUrl?.takeIf { it.isNotBlank() }?.let { put("photoUrl", it.take(1000)) }
        put("role", role)
        put("status", status)
        put("permissions", permissions.toMap())
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class ProductVariant(
    val variantId: String = "",
    val size: String = "Única",
    val colorName: String = "Negro",
    val primaryColorHex: String = "#121319",
    val secondaryColorHex: String? = null,
    val stock: Int = 0,
    val priceExclTaxOverride: Double? = null,
) {
    fun toMap(): Map<String, Any> = buildMap {
        put("variantId", variantId)
        put("size", this@ProductVariant.size.take(32))
        put("colorName", colorName.take(40))
        put("primaryColorHex", primaryColorHex)
        secondaryColorHex?.takeIf { it.isNotBlank() }?.let { put("secondaryColorHex", it) }
        put("stock", stock.coerceAtLeast(0))
        priceExclTaxOverride?.let { put("priceExclTaxOverride", it.coerceAtLeast(0.0)) }
    }
}

@Keep
@IgnoreExtraProperties
data class ProductVideo(
    val url: String = "",
    val thumbnailUrl: String = "",
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
) {
    fun toMap(): Map<String, Any> = buildMap {
        put("url", url.trim().take(2000))
        thumbnailUrl.trim().takeIf { it.isNotBlank() }?.let { put("thumbnailUrl", it.take(2000)) }
        put("durationMs", durationMs.coerceIn(1L, MAX_PRODUCT_VIDEO_DURATION_MS))
        put("sizeBytes", sizeBytes.coerceIn(1L, MAX_PRODUCT_VIDEO_SIZE_BYTES))
    }

    companion object {
        const val MAX_VIDEOS_PER_PRODUCT = 5
        const val MAX_PRODUCT_VIDEO_DURATION_MS = 30_000L
        const val MAX_PRODUCT_VIDEO_SIZE_BYTES = 15L * 1024L * 1024L
    }
}

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val memberUids: List<String> = emptyList(),
    val barcode: String = "",
    val barcodeFormat: String = BarcodeFormatType.BARCODE.name,
    val sku: String = "",
    val name: String = "",
    val description: String? = null,
    val category: String = "Franelas",
    val photoUri: String? = null,
    val photoUris: List<String> = emptyList(),
    val videos: List<ProductVideo> = emptyList(),
    val basePriceExclTax: Double = 0.0,
    val unitCostUsd: Double = 0.0,
    val discountEnabled: Boolean = false,
    val discountType: String = DiscountType.PERCENT.name,
    val discountValue: Double = 0.0,
    val taxExempt: Boolean = false,
    val lowStockThreshold: Int = 5,
    val hasVariants: Boolean = false,
    val variants: List<ProductVariant> = emptyList(),
    val totalStock: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val computedTotalStock: Int
        get() = if (hasVariants && variants.isNotEmpty()) variants.sumOf { it.stock } else totalStock

    fun resolvedPhotoUris(): List<String> {
        val cleanList = photoUris.asSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
        val cover = photoUri?.trim()?.takeIf { it.isNotBlank() }
        return buildList {
            if (cover != null && cover !in cleanList) {
                add(cover)
            }
            addAll(cleanList)
        }.distinct()
    }

    fun resolvedCoverPhotoUri(): String? {
        return photoUri?.trim()?.takeIf { it.isNotBlank() }
            ?: photoUris.firstOrNull { it.isNotBlank() }?.trim()
    }

    fun resolvedVideos(): List<ProductVideo> {
        return videos
            .asSequence()
            .filter { it.url.isNotBlank() }
            .map {
                it.copy(
                    url = it.url.trim(),
                    thumbnailUrl = it.thumbnailUrl.trim(),
                )
            }
            .distinctBy { it.url }
            .take(ProductVideo.MAX_VIDEOS_PER_PRODUCT)
            .toList()
    }

    fun resolvedDiscountType(): DiscountType =
        DiscountType.entries.firstOrNull { it.name == discountType } ?: DiscountType.PERCENT

    fun unitDiscountUsd(unitPriceExclTaxUsd: Double = basePriceExclTax): Double {
        val cleanBase = unitPriceExclTaxUsd.coerceAtLeast(0.0)
        if (!discountEnabled || cleanBase <= 0.0 || discountValue <= 0.0) return 0.0
        return when (resolvedDiscountType()) {
            DiscountType.PERCENT -> {
                val pct = discountValue.coerceIn(0.0, 100.0)
                (cleanBase * (pct / 100.0)).coerceIn(0.0, cleanBase)
            }
            DiscountType.FIXED -> {
                discountValue.coerceAtLeast(0.0).coerceIn(0.0, cleanBase)
            }
        }
    }

    fun hasActiveDiscount(unitPriceExclTaxUsd: Double = basePriceExclTax): Boolean =
        unitDiscountUsd(unitPriceExclTaxUsd) > 0.0001

    fun effectiveUnitPriceExclTax(unitPriceExclTaxUsd: Double = basePriceExclTax): Double =
        (unitPriceExclTaxUsd.coerceAtLeast(0.0) - unitDiscountUsd(unitPriceExclTaxUsd)).coerceAtLeast(0.0)

    fun effectiveDiscountPercent(unitPriceExclTaxUsd: Double = basePriceExclTax): Double {
        val cleanBase = unitPriceExclTaxUsd.coerceAtLeast(0.0)
        if (cleanBase <= 0.0) return 0.0
        return ((unitDiscountUsd(cleanBase) / cleanBase) * 100.0).coerceIn(0.0, 100.0)
    }

    fun unitProfitUsd(sellingPriceExclTaxUsd: Double = effectiveUnitPriceExclTax()): Double =
        sellingPriceExclTaxUsd - unitCostUsd

    fun marginPercent(sellingPriceExclTaxUsd: Double = effectiveUnitPriceExclTax()): Double =
        if (sellingPriceExclTaxUsd > 0.0) ((sellingPriceExclTaxUsd - unitCostUsd) / sellingPriceExclTaxUsd) * 100.0
        else 0.0

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("storeId", storeId)
        put("memberUids", memberUids.distinct().take(25))
        put("barcode", barcode.take(128))
        put("barcodeFormat", barcodeFormat)
        put("sku", sku.ifBlank { "SKU-001" }.take(64))
        put("name", name.ifBlank { "Producto" }.take(140))
        description?.takeIf { it.isNotBlank() }?.let { put("description", it.take(1000)) }
        put("category", category.ifBlank { "General" }.take(64))
        val cleanGallery = resolvedPhotoUris().take(500).map { it.take(2000) }
        val cleanCover = resolvedCoverPhotoUri()
        cleanCover?.let { put("photoUri", it.take(2000)) }
        if (cleanGallery.isNotEmpty()) {
            put("photoUris", cleanGallery)
        }
        val cleanVideos = resolvedVideos()
            .filter { it.url.startsWith("https://", ignoreCase = true) && it.durationMs in 1L..ProductVideo.MAX_PRODUCT_VIDEO_DURATION_MS && it.sizeBytes in 1L..ProductVideo.MAX_PRODUCT_VIDEO_SIZE_BYTES }
        if (cleanVideos.isNotEmpty()) {
            put("videos", cleanVideos.map { it.toMap() })
        }
        put("basePriceExclTax", basePriceExclTax.coerceAtLeast(0.0))
        if (unitCostUsd > 0.0) {
            put("unitCostUsd", unitCostUsd.coerceAtLeast(0.0))
        }
        if (discountEnabled && discountValue > 0.0) {
            val cleanType = resolvedDiscountType().name
            val cleanVal = if (cleanType == DiscountType.PERCENT.name) {
                discountValue.coerceIn(0.0, 100.0)
            } else {
                discountValue.coerceAtLeast(0.0)
            }
            put("discountEnabled", true)
            put("discountType", cleanType)
            put("discountValue", cleanVal)
        }
        put("taxExempt", taxExempt)
        put("lowStockThreshold", lowStockThreshold.coerceIn(0, 10000))
        put("hasVariants", hasVariants)
        put("variants", variants.take(40).map { it.toMap() })
        put("totalStock", computedTotalStock.coerceIn(0, 1000000))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val phone: String? = null,
    val email: String? = null,
    val taxId: String? = null,
    val address: String? = null,
    val notes: String? = null,
    val vip: Boolean = false,
    val totalSpent: Double = 0.0,
    val purchasesCount: Int = 0,
    val lastPurchaseAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("storeId", storeId)
        put("memberUids", memberUids.distinct().take(25))
        put("name", name.ifBlank { "Cliente" }.take(120))
        phone?.takeIf { it.isNotBlank() }?.let { put("phone", it.take(40)) }
        email?.takeIf { it.isNotBlank() }?.let { put("email", it.take(200)) }
        taxId?.takeIf { it.isNotBlank() }?.let { put("taxId", it.take(40)) }
        address?.takeIf { it.isNotBlank() }?.let { put("address", it.take(300)) }
        notes?.takeIf { it.isNotBlank() }?.let { put("notes", it.take(1000)) }
        put("vip", vip)
        put("totalSpent", totalSpent.coerceAtLeast(0.0))
        put("purchasesCount", purchasesCount.coerceAtLeast(0))
        lastPurchaseAt?.let { put("lastPurchaseAt", it) }
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class PaymentSplit(
    val method: String = PaymentMethodType.CASH.name,
    val currency: String = CurrencyType.USD.name,
    val originalAmount: Double = 0.0,
    val amountUsd: Double = 0.0,
    val reference: String? = null,
) {
    fun toMap(): Map<String, Any> = buildMap {
        put("method", method)
        put("currency", currency)
        put("originalAmount", originalAmount.coerceAtLeast(0.0))
        put("amountUsd", amountUsd.coerceAtLeast(0.0))
        reference?.takeIf { it.isNotBlank() }?.let { put("reference", it.take(120)) }
    }
}

@Keep
@IgnoreExtraProperties
data class SaleItem(
    val productId: String = "",
    val variantId: String = "",
    val productName: String = "",
    val sku: String = "",
    val size: String = "",
    val colorName: String = "",
    val quantity: Int = 1,
    val unitPriceExclTax: Double = 0.0,
    val originalUnitPriceExclTax: Double = 0.0,
    val productDiscountPercent: Double = 0.0,
    val productDiscountUsd: Double = 0.0,
    val unitCostUsd: Double = 0.0,
    val lineTotal: Double = 0.0,
) {
    val hasProductDiscount: Boolean
        get() = productDiscountUsd > 0.0001 || (originalUnitPriceExclTax > unitPriceExclTax + 0.0001)

    fun resolvedOriginalUnitPriceExclTax(): Double =
        if (originalUnitPriceExclTax > unitPriceExclTax + 0.0001) originalUnitPriceExclTax
        else unitPriceExclTax

    fun resolvedOriginalLineTotal(): Double {
        if (!hasProductDiscount) return lineTotal
        val qty = quantity.coerceAtLeast(1)
        val origUnit = resolvedOriginalUnitPriceExclTax()
        val discountedSub = unitPriceExclTax * qty
        val taxMultiplier = if (discountedSub > 0.0001) (lineTotal / discountedSub).coerceAtLeast(1.0) else 1.0
        return origUnit * qty * taxMultiplier
    }

    fun toMap(): Map<String, Any> = buildMap {
        put("productId", productId)
        put("variantId", variantId)
        put("productName", productName.take(140))
        put("sku", sku.take(64))
        put("size", this@SaleItem.size.take(32))
        put("colorName", colorName.take(40))
        put("quantity", quantity.coerceAtLeast(1))
        put("unitPriceExclTax", unitPriceExclTax.coerceAtLeast(0.0))
        if (hasProductDiscount) {
            put("originalUnitPriceExclTax", resolvedOriginalUnitPriceExclTax().coerceAtLeast(0.0))
            put("productDiscountPercent", productDiscountPercent.coerceIn(0.0, 100.0))
            put("productDiscountUsd", productDiscountUsd.coerceAtLeast(0.0))
        }
        if (unitCostUsd > 0.0) {
            put("unitCostUsd", unitCostUsd.coerceAtLeast(0.0))
        }
        put("lineTotal", lineTotal.coerceAtLeast(0.0))
    }
}

@Keep
@IgnoreExtraProperties
data class Sale(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val memberUids: List<String> = emptyList(),
    val folioNumber: String = "0001",
    val cashierUid: String = "",
    val cashierName: String = "",
    val customerId: String = "consumidor_final",
    val customerName: String = "Consumidor final",
    val currency: String = CurrencyType.USD.name,
    val exchangeRateUsed: Double = 45.0,
    val subtotalExclTax: Double = 0.0,
    val taxRatePercent: Double = 16.0,
    val taxAmount: Double = 0.0,
    val discountType: String = DiscountType.FIXED.name,
    val discountPercent: Double = 0.0,
    val discountAmount: Double = 0.0,
    val couponId: String? = null,
    val couponCode: String? = null,
    val totalAmount: Double = 0.0,
    val totalCostUsd: Double = 0.0,
    val grossProfitUsd: Double = 0.0,
    val paymentMethod: String = PaymentMethodType.CASH.name,
    val amountTendered: Double = 0.0,
    val changeAmount: Double = 0.0,
    val paymentReference: String? = null,
    val paymentSplits: List<PaymentSplit> = emptyList(),
    val status: String = SaleStatusType.COMPLETED.name,
    val items: List<SaleItem> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("storeId", storeId)
        put("memberUids", memberUids.distinct().take(25))
        put("folioNumber", folioNumber.take(40))
        put("cashierUid", cashierUid)
        put("cashierName", cashierName.ifBlank { "Cajero" }.take(100))
        put("customerId", customerId.ifBlank { "consumidor_final" }.take(128))
        put("customerName", customerName.ifBlank { "Consumidor final" }.take(120))
        put("currency", currency)
        put("exchangeRateUsed", exchangeRateUsed.coerceAtLeast(0.01))
        put("subtotalExclTax", subtotalExclTax.coerceAtLeast(0.0))
        put("taxRatePercent", taxRatePercent.coerceIn(0.0, 100.0))
        put("taxAmount", taxAmount.coerceAtLeast(0.0))
        put("discountType", discountType)
        put("discountPercent", discountPercent.coerceIn(0.0, 100.0))
        put("discountAmount", discountAmount.coerceAtLeast(0.0))
        couponId?.takeIf { it.isNotBlank() }?.let { put("couponId", it.take(128)) }
        couponCode?.takeIf { it.isNotBlank() }?.let { put("couponCode", it.take(32)) }
        put("totalAmount", totalAmount.coerceAtLeast(0.0))
        put("totalCostUsd", totalCostUsd.coerceAtLeast(0.0))
        put("grossProfitUsd", grossProfitUsd)
        put("paymentMethod", paymentMethod)
        put("amountTendered", amountTendered.coerceAtLeast(0.0))
        put("changeAmount", changeAmount.coerceAtLeast(0.0))
        paymentReference?.takeIf { it.isNotBlank() }?.let { put("paymentReference", it.take(120)) }
        if (paymentSplits.isNotEmpty()) {
            put("paymentSplits", paymentSplits.take(10).map { it.toMap() })
        }
        put("status", SaleStatusType.COMPLETED.name)
        put("items", items.take(100).map { it.toMap() })
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class LayawayPayment(
    val paymentId: String = "",
    val amountUsd: Double = 0.0,
    val paymentMethod: String = PaymentMethodType.CASH.name,
    val paymentSplits: List<PaymentSplit> = emptyList(),
    val reference: String? = null,
    val collectedByUid: String = "",
    val collectedByName: String = "",
    val createdAtMillis: Long = 0L,
) {
    fun toMap(): Map<String, Any> = buildMap {
        put("paymentId", paymentId.take(64))
        put("amountUsd", amountUsd.coerceAtLeast(0.0))
        put("paymentMethod", paymentMethod)
        if (paymentSplits.isNotEmpty()) {
            put("paymentSplits", paymentSplits.take(10).map { it.toMap() })
        }
        reference?.takeIf { it.isNotBlank() }?.let { put("reference", it.take(120)) }
        put("collectedByUid", collectedByUid.take(128))
        put("collectedByName", collectedByName.ifBlank { "Admin" }.take(100))
        put("createdAtMillis", createdAtMillis)
    }
}

@Keep
@IgnoreExtraProperties
data class Layaway(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val memberUids: List<String> = emptyList(),
    val folioNumber: String = "AP-0001",
    val createdByUid: String = "",
    val createdByName: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String? = null,
    val currency: String = CurrencyType.USD.name,
    val exchangeRateUsed: Double = 45.0,
    val subtotalExclTax: Double = 0.0,
    val taxRatePercent: Double = 16.0,
    val taxAmount: Double = 0.0,
    val discountType: String = DiscountType.FIXED.name,
    val discountPercent: Double = 0.0,
    val discountAmount: Double = 0.0,
    val couponId: String? = null,
    val couponCode: String? = null,
    val totalAmountUsd: Double = 0.0,
    val paidAmountUsd: Double = 0.0,
    val remainingBalanceUsd: Double = 0.0,
    val totalCostUsd: Double = 0.0,
    val dueDateMillis: Long? = null,
    val status: String = LayawayStatus.OPEN.name,
    val linkedSaleId: String? = null,
    val linkedTelegramOrderId: String? = null,
    val items: List<SaleItem> = emptyList(),
    val payments: List<LayawayPayment> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("storeId", storeId)
        put("memberUids", memberUids.distinct().take(25))
        put("folioNumber", folioNumber.take(40))
        put("createdByUid", createdByUid)
        put("createdByName", createdByName.ifBlank { "Administrador" }.take(100))
        put("customerId", customerId.take(128))
        put("customerName", customerName.ifBlank { "Cliente" }.take(120))
        customerPhone?.takeIf { it.isNotBlank() }?.let { put("customerPhone", it.take(40)) }
        put("currency", currency)
        put("exchangeRateUsed", exchangeRateUsed.coerceAtLeast(0.01))
        put("subtotalExclTax", subtotalExclTax.coerceAtLeast(0.0))
        put("taxRatePercent", taxRatePercent.coerceIn(0.0, 100.0))
        put("taxAmount", taxAmount.coerceAtLeast(0.0))
        put("discountType", discountType)
        put("discountPercent", discountPercent.coerceIn(0.0, 100.0))
        put("discountAmount", discountAmount.coerceAtLeast(0.0))
        couponId?.takeIf { it.isNotBlank() }?.let { put("couponId", it.take(128)) }
        couponCode?.takeIf { it.isNotBlank() }?.let { put("couponCode", it.take(32)) }
        put("totalAmountUsd", totalAmountUsd.coerceAtLeast(0.0))
        put("paidAmountUsd", paidAmountUsd.coerceAtLeast(0.0))
        put("remainingBalanceUsd", remainingBalanceUsd.coerceAtLeast(0.0))
        put("totalCostUsd", totalCostUsd.coerceAtLeast(0.0))
        dueDateMillis?.let { put("dueDateMillis", it) }
        put("status", LayawayStatus.OPEN.name)
        linkedSaleId?.takeIf { it.isNotBlank() }?.let { put("linkedSaleId", it.take(128)) }
        linkedTelegramOrderId?.takeIf { it.isNotBlank() }?.let { put("linkedTelegramOrderId", it.take(128)) }
        put("items", items.take(100).map { it.toMap() })
        put("payments", payments.take(50).map { it.toMap() })
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val memberUids: List<String> = emptyList(),
    val type: String = NotificationCategory.LOW_STOCK.name,
    val title: String = "",
    val message: String = "",
    val productId: String? = null,
    val variantId: String? = null,
    val sku: String? = null,
    val currentStock: Int? = null,
    val minThreshold: Int? = null,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toCreateMap(): Map<String, Any> = buildMap {
        put("storeId", storeId)
        put("memberUids", memberUids.distinct().take(25))
        put("type", type)
        put("title", title.ifBlank { "Aviso" }.take(140))
        put("message", message.ifBlank { "Notificación de tienda" }.take(500))
        productId?.takeIf { it.isNotBlank() }?.let { put("productId", it.take(128)) }
        variantId?.takeIf { it.isNotBlank() }?.let { put("variantId", it.take(128)) }
        sku?.takeIf { it.isNotBlank() }?.let { put("sku", it.take(64)) }
        currentStock?.let { put("currentStock", it.coerceAtLeast(0)) }
        minThreshold?.let { put("minThreshold", it.coerceAtLeast(0)) }
        put("read", read)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

data class CartItem(
    val product: Product,
    val variant: ProductVariant? = null,
    val quantity: Int = 1,
) {
    val originalUnitPriceExclTax: Double
        get() = (variant?.priceExclTaxOverride ?: product.basePriceExclTax).coerceAtLeast(0.0)

    val productDiscountPerUnitUsd: Double
        get() = product.unitDiscountUsd(originalUnitPriceExclTax)

    val hasProductDiscount: Boolean
        get() = productDiscountPerUnitUsd > 0.0001

    val productDiscountPercent: Double
        get() = product.effectiveDiscountPercent(originalUnitPriceExclTax)

    val unitPriceExclTax: Double
        get() = product.effectiveUnitPriceExclTax(originalUnitPriceExclTax)

    val unitCostUsd: Double
        get() = product.unitCostUsd

    val key: String
        get() = "${product.id}::${variant?.variantId ?: "default"}"

    val availableStock: Int
        get() = variant?.stock ?: product.computedTotalStock
}

@Keep
@IgnoreExtraProperties
data class Coupon(
    @DocumentId val id: String = "",
    val storeId: String = "",
    val memberUids: List<String> = emptyList(),
    val code: String = "",
    val discountPercent: Double = 10.0,
    val active: Boolean = true,
    val maxUses: Int? = null,
    val usedCount: Int = 0,
    val maxUsesPerUser: Int? = null,
    val userUsageCounts: Map<String, Int> = emptyMap(),
    val lastUsageKey: String? = null,
    val expiresAtMillis: Long? = null,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean =
        expiresAtMillis != null && expiresAtMillis < nowMillis

    fun isExhausted(): Boolean =
        maxUses != null && usedCount >= maxUses

    fun usageCountForCustomer(customerId: String?): Int {
        if (customerId.isNullOrBlank()) return 0
        return userUsageCounts[customerId] ?: 0
    }

    fun remainingCustomerUses(customerId: String?): Int? {
        val cap = maxUsesPerUser ?: return null
        return (cap - usageCountForCustomer(customerId)).coerceAtLeast(0)
    }

    fun toCreateMap(): Map<String, Any> = buildMap {
        put("storeId", storeId)
        put("memberUids", memberUids.distinct().take(25))
        put("code", code.trim().uppercase().take(32))
        put("discountPercent", discountPercent.coerceIn(0.01, 100.0))
        put("active", active)
        maxUses?.takeIf { it >= 1 }?.let { put("maxUses", it.coerceIn(1, 1_000_000)) }
        put("usedCount", usedCount.coerceIn(0, 1_000_000))
        maxUsesPerUser?.takeIf { it == 1 || it == 2 }?.let { put("maxUsesPerUser", it) }
        put("userUsageCounts", userUsageCounts)
        expiresAtMillis?.takeIf { it > 0L }?.let { put("expiresAtMillis", it) }
        put("createdByUid", createdByUid)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

