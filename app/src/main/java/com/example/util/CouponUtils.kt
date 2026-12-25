package com.example.util

import com.example.data.model.CartItem
import com.example.data.model.Coupon
import com.example.data.model.Customer
import java.security.SecureRandom
import java.util.Locale

sealed class CouponValidationResult {
    data class Valid(
        val coupon: Coupon,
        val eligibleItemsCount: Int,
        val discountedItemsCount: Int,
        val noticeMessage: String? = null,
    ) : CouponValidationResult()

    data class Invalid(val reason: String) : CouponValidationResult()
}

object CouponUtils {
    private const val RANDOM_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val secureRandom = SecureRandom()

    fun sanitizeCouponCode(raw: String): String =
        raw.trim()
            .uppercase(Locale.US)
            .replace(Regex("""\s+"""), "")
            .replace(Regex("""[^A-Z0-9_-]"""), "")
            .take(32)

    fun isValidCouponCodeFormat(code: String): Boolean =
        code.length in 2..32 && code.matches(Regex("^[A-Z0-9_-]+$"))

    fun generateRandomCouponCode(
        existingCodes: Collection<String> = emptyList(),
        prefix: String = "KBL-",
        randomLength: Int = 6,
    ): String {
        val existingSet = existingCodes.map { sanitizeCouponCode(it) }.toSet()
        repeat(24) {
            val suffix = buildString {
                repeat(randomLength.coerceIn(4, 12)) {
                    append(RANDOM_ALPHABET[secureRandom.nextInt(RANDOM_ALPHABET.length)])
                }
            }
            val candidate = sanitizeCouponCode("$prefix$suffix")
            if (candidate !in existingSet) {
                return candidate
            }
        }
        val fallbackSuffix = (System.currentTimeMillis() % 100_000L).toString().padStart(5, '0')
        return sanitizeCouponCode("$prefix$fallbackSuffix")
    }

    fun formatPercentLabel(percent: Double): String {
        val roundedInt = percent.toInt()
        return if (kotlin.math.abs(percent - roundedInt.toDouble()) < 0.01) {
            "$roundedInt%"
        } else {
            "${"%.1f".format(Locale.US, percent)}%"
        }
    }

    fun validateCouponForCheckout(
        coupons: List<Coupon>,
        rawCode: String,
        cartItems: List<CartItem>,
        selectedCustomer: Customer?,
        nowMillis: Long = System.currentTimeMillis(),
    ): CouponValidationResult {
        val cleanCode = sanitizeCouponCode(rawCode)
        if (cleanCode.isBlank()) {
            return CouponValidationResult.Invalid("Ingresa un código de cupón")
        }
        if (!isValidCouponCodeFormat(cleanCode)) {
            return CouponValidationResult.Invalid("Código inválido. Usa solo letras, números, '-' o '_'.")
        }

        val coupon = coupons.firstOrNull { sanitizeCouponCode(it.code) == cleanCode }
            ?: return CouponValidationResult.Invalid("Cupón '$cleanCode' no encontrado en esta tienda")

        if (!coupon.active) {
            return CouponValidationResult.Invalid("El cupón ${coupon.code} está inactivo o pausado")
        }
        if (coupon.isExpired(nowMillis)) {
            return CouponValidationResult.Invalid("El cupón ${coupon.code} ya venció")
        }
        if (coupon.isExhausted()) {
            return CouponValidationResult.Invalid("El cupón ${coupon.code} alcanzó su límite máximo de usos")
        }

        val perUserCap = coupon.maxUsesPerUser
        if (perUserCap != null) {
            if (selectedCustomer == null || selectedCustomer.id.isBlank() || selectedCustomer.id == "consumidor_final") {
                return CouponValidationResult.Invalid(
                    "Selecciona o registra un cliente para aplicar ${coupon.code} (máx. $perUserCap uso(s) por usuario)"
                )
            }
            val alreadyUsed = coupon.usageCountForCustomer(selectedCustomer.id)
            if (alreadyUsed >= perUserCap) {
                return CouponValidationResult.Invalid(
                    "${selectedCustomer.name} ya alcanzó el máximo de $perUserCap uso(s) para ${coupon.code}"
                )
            }
        }

        if (cartItems.isEmpty()) {
            return CouponValidationResult.Invalid("Agrega productos al carrito para aplicar el cupón")
        }

        val discountedItemsCount = cartItems.sumOf { if (it.hasProductDiscount) it.quantity.coerceAtLeast(1) else 0 }
        val eligibleItemsCount = cartItems.sumOf { if (it.hasProductDiscount) 0 else it.quantity.coerceAtLeast(1) }

        if (eligibleItemsCount == 0) {
            return CouponValidationResult.Invalid(
                "Todos los artículos ya tienen oferta de producto; los cupones no son acumulables"
            )
        }

        val notice = if (discountedItemsCount > 0) {
            "Cupón ${coupon.code} (-${formatPercentLabel(coupon.discountPercent)}) aplica solo a $eligibleItemsCount artículo(s) sin oferta."
        } else {
            null
        }

        return CouponValidationResult.Valid(
            coupon = coupon,
            eligibleItemsCount = eligibleItemsCount,
            discountedItemsCount = discountedItemsCount,
            noticeMessage = notice,
        )
    }
}
