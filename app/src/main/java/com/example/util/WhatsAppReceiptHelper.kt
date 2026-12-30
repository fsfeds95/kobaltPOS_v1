package com.example.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.model.CurrencyType
import com.example.data.model.Layaway
import com.example.data.model.LayawayStatus
import com.example.data.model.PaymentMethodType
import com.example.data.model.Sale
import com.example.data.model.Store
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object WhatsAppReceiptHelper {
    const val WHATSAPP_PACKAGE = "com.whatsapp"
    const val WHATSAPP_BUSINESS_PACKAGE = "com.whatsapp.w4b"
    const val PDF_MIME_TYPE = "application/pdf"

    fun sanitizePhoneForWhatsApp(rawPhone: String?): String? {
        if (rawPhone.isNullOrBlank()) return null
        val trimmed = rawPhone.trim()
        val hasInternationalPrefix = trimmed.startsWith("+") || trimmed.startsWith("00")
        var digits = trimmed.filter { it.isDigit() }
        if (digits.startsWith("00") && digits.length > 2) {
            digits = digits.drop(2)
        }
        // Normalize Venezuelan local mobile/landline leading zero (e.g. 0412... -> 58412...)
        if (!hasInternationalPrefix && digits.length == 11 && digits.startsWith("0")) {
            digits = "58" + digits.drop(1)
        } else if (!hasInternationalPrefix && digits.length == 10 && digits.startsWith("4")) {
            digits = "58$digits"
        }
        return if (digits.length >= 7) digits else null
    }

    private fun formatStoreMoney(amountBaseUsd: Double, store: Store): String {
        val isBs = store.primaryCurrency == CurrencyType.BS.name
        return if (isBs) {
            val bs = amountBaseUsd * store.exchangeRateBsPerUsd.coerceAtLeast(0.01)
            "Bs ${"%,.2f".format(Locale.US, bs)} ($${"%,.2f".format(Locale.US, amountBaseUsd)})"
        } else {
            "$${"%,.2f".format(Locale.US, amountBaseUsd)}"
        }
    }

    fun buildSaleReceiptText(store: Store, sale: Sale): String {
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "ES"))
        val dateText = fmt.format(sale.createdAt?.toDate() ?: Date())
        val paymentLabel = PaymentMethodType.entries.firstOrNull { it.name == sale.paymentMethod }?.label
            ?: sale.paymentMethod

        return buildString {
            appendLine("*${store.name}* — Recibo de Compra")
            appendLine("Folio: #${sale.folioNumber}")
            appendLine("Fecha: $dateText")
            appendLine("Cliente: ${sale.customerName}")
            appendLine("--------------------------------")
            sale.items.forEach { item ->
                val variantDesc = listOfNotNull(
                    item.size.takeIf { it.isNotBlank() },
                    item.colorName.takeIf { it.isNotBlank() },
                ).joinToString(" • ")
                val variantSuffix = if (variantDesc.isNotBlank()) " ($variantDesc)" else ""
                if (item.hasProductDiscount) {
                    val orig = formatStoreMoney(item.resolvedOriginalLineTotal(), store)
                    val pct = item.productDiscountPercent.roundToInt()
                    appendLine("• ${item.quantity}x ${item.productName}$variantSuffix — Antes: ~$orig~ (-$pct%) Ahora: ${formatStoreMoney(item.lineTotal, store)}")
                } else {
                    appendLine("• ${item.quantity}x ${item.productName}$variantSuffix — ${formatStoreMoney(item.lineTotal, store)}")
                }
            }
            appendLine("--------------------------------")
            appendLine("Subtotal: ${formatStoreMoney(sale.subtotalExclTax, store)}")
            appendLine("IVA (${sale.taxRatePercent.toInt()}%): ${formatStoreMoney(sale.taxAmount, store)}")
            val productSavingsUsd = sale.items.sumOf {
                if (it.hasProductDiscount) it.productDiscountUsd * it.quantity.coerceAtLeast(1) else 0.0
            }
            if (productSavingsUsd > 0.0) {
                appendLine("Ahorro ofertas en productos: -${formatStoreMoney(productSavingsUsd, store)}")
            }
            if (sale.discountAmount > 0.0) {
                val couponPart = sale.couponCode?.takeIf { it.isNotBlank() }?.let { " • Cupón $it" } ?: ""
                val pct = if (sale.discountPercent > 0.0) " (${"%.1f".format(Locale.US, sale.discountPercent)}%)" else ""
                appendLine("Descuento$couponPart$pct: -${formatStoreMoney(sale.discountAmount, store)}")
            }
            appendLine("*TOTAL PAGADO: ${formatStoreMoney(sale.totalAmount, store)}*")
            if (sale.paymentSplits.isNotEmpty()) {
                appendLine("Método mixto:")
                sale.paymentSplits.forEach { split ->
                    val method = PaymentMethodType.entries.firstOrNull { it.name == split.method }?.label ?: split.method
                    val sym = if (split.currency == CurrencyType.BS.name) "Bs " else "$"
                    val ref = split.reference?.takeIf { it.isNotBlank() }?.let { " • Ref: $it" } ?: ""
                    appendLine("  - $method: $sym${"%,.2f".format(Locale.US, split.originalAmount)}$ref")
                }
            } else {
                appendLine("Método: $paymentLabel")
            }
            if (sale.changeAmount > 0.0) {
                appendLine("Vuelto: ${formatStoreMoney(sale.changeAmount, store)}")
            }
            appendLine()
            append("¡Gracias por su compra en ${store.name}!")
        }
    }

    fun buildLayawayReceiptText(store: Store, layaway: Layaway): String {
        val fmt = SimpleDateFormat("dd/MM/yyyy", Locale("es", "ES"))
        val statusLabel = LayawayStatus.entries.firstOrNull { it.name == layaway.status }?.label ?: layaway.status

        return buildString {
            appendLine("*${store.name}* — Comprobante de Apartado")
            appendLine("Apartado: #${layaway.folioNumber} ($statusLabel)")
            appendLine("Cliente: ${layaway.customerName}")
            if (layaway.dueDateMillis != null) {
                appendLine("Vence: ${fmt.format(Date(layaway.dueDateMillis))}")
            }
            appendLine("--------------------------------")
            layaway.items.forEach { item ->
                val variantDesc = listOfNotNull(
                    item.size.takeIf { it.isNotBlank() },
                    item.colorName.takeIf { it.isNotBlank() },
                ).joinToString(" • ")
                val variantSuffix = if (variantDesc.isNotBlank()) " ($variantDesc)" else ""
                if (item.hasProductDiscount) {
                    val orig = formatStoreMoney(item.resolvedOriginalLineTotal(), store)
                    val pct = item.productDiscountPercent.roundToInt()
                    appendLine("• ${item.quantity}x ${item.productName}$variantSuffix — Antes: ~$orig~ (-$pct%) Ahora: ${formatStoreMoney(item.lineTotal, store)}")
                } else {
                    appendLine("• ${item.quantity}x ${item.productName}$variantSuffix — ${formatStoreMoney(item.lineTotal, store)}")
                }
            }
            appendLine("--------------------------------")
            val layawayOfferSavings = layaway.items.sumOf {
                if (it.hasProductDiscount) it.productDiscountUsd * it.quantity.coerceAtLeast(1) else 0.0
            }
            if (layawayOfferSavings > 0.0) {
                appendLine("Ahorro ofertas en productos: -${formatStoreMoney(layawayOfferSavings, store)}")
            }
            if (layaway.discountAmount > 0.0) {
                val couponPart = layaway.couponCode?.takeIf { it.isNotBlank() }?.let { " (Cupón $it)" } ?: ""
                appendLine("Descuento aplicado$couponPart: -${formatStoreMoney(layaway.discountAmount, store)}")
            }
            appendLine("Total apartado: ${formatStoreMoney(layaway.totalAmountUsd, store)}")
            appendLine("Total abonado (${layaway.payments.size} pagos): ${formatStoreMoney(layaway.paidAmountUsd, store)}")
            appendLine("*SALDO PENDIENTE: ${formatStoreMoney(layaway.remainingBalanceUsd, store)}*")
            appendLine()
            append("Gracias por apartar con ${store.name}.")
        }
    }

    fun buildSaleGreetingText(store: Store, sale: Sale): String {
        val greetingTarget = sale.customerName
            .trim()
            .takeIf { it.isNotBlank() && !it.equals("Consumidor final", ignoreCase = true) }
            ?.let { "¡Hola $it!" }
            ?: "¡Hola!"
        return "$greetingTarget Gracias por tu compra en ${store.name}. Adjunto encontrarás tu recibo #${sale.folioNumber} en PDF por ${formatStoreMoney(sale.totalAmount, store)}."
    }

    fun buildLayawayGreetingText(store: Store, layaway: Layaway): String {
        val greetingTarget = layaway.customerName
            .trim()
            .takeIf { it.isNotBlank() }
            ?.let { "¡Hola $it!" }
            ?: "¡Hola!"
        return if (layaway.remainingBalanceUsd > 0.005) {
            "$greetingTarget Te compartimos el comprobante en PDF de tu apartado #${layaway.folioNumber} en ${store.name}. Saldo pendiente: ${formatStoreMoney(layaway.remainingBalanceUsd, store)}."
        } else {
            val statusLabel = LayawayStatus.entries.firstOrNull { it.name == layaway.status }?.label ?: layaway.status
            "$greetingTarget Te compartimos el comprobante en PDF de tu apartado #${layaway.folioNumber} en ${store.name} ($statusLabel)."
        }
    }

    fun buildFilteredSalesGreetingText(
        store: Store,
        filterSummary: String,
        summary: SalesHistorySummary,
    ): String {
        return buildString {
            appendLine("*${store.name}* — Resumen de ventas")
            appendLine("Filtro: $filterSummary")
            appendLine("Tickets completados: ${summary.completedCount} (${summary.unitsSold} uds)")
            if (summary.voidedCount > 0) {
                appendLine("Tickets anulados: ${summary.voidedCount}")
            }
            appendLine("Total neto: ${formatStoreMoney(summary.netTotalUsd, store)}")
            append("Adjunto resumen detallado en PDF.")
        }
    }

    fun buildSharePdfIntent(
        context: Context,
        pdfFile: File,
        greetingText: String,
        targetPackage: String? = null,
        customerPhone: String? = null,
    ): Intent {
        val uri = PdfReportGenerator.getShareUri(context, pdfFile)
        val normalizedPhone = sanitizePhoneForWhatsApp(customerPhone)
        return Intent(Intent.ACTION_SEND).apply {
            type = PDF_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, greetingText)
            if (!normalizedPhone.isNullOrBlank()) {
                putExtra("jid", "$normalizedPhone@s.whatsapp.net")
            }
            clipData = ClipData.newRawUri(pdfFile.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            if (!targetPackage.isNullOrBlank()) {
                setPackage(targetPackage)
            }
        }
    }

    fun sharePdfToWhatsApp(
        context: Context,
        pdfFile: File,
        greetingText: String,
        chooserTitle: String = "Enviar recibo por WhatsApp",
        customerPhone: String? = null,
    ): Boolean {
        val packageCandidates = listOf(WHATSAPP_PACKAGE, WHATSAPP_BUSINESS_PACKAGE)
        for (pkg in packageCandidates) {
            val targetedIntent = buildSharePdfIntent(
                context = context,
                pdfFile = pdfFile,
                greetingText = greetingText,
                targetPackage = pkg,
                customerPhone = customerPhone,
            )
            val hasHandler = runCatching {
                context.packageManager.resolveActivity(targetedIntent, 0) != null
            }.getOrDefault(false)
            if (hasHandler) {
                val launched = runCatching {
                    context.startActivity(targetedIntent)
                    true
                }.getOrDefault(false)
                if (launched) return true
            }
        }

        val fallbackIntent = buildSharePdfIntent(
            context = context,
            pdfFile = pdfFile,
            greetingText = greetingText,
            targetPackage = null,
            customerPhone = customerPhone,
        )
        val uri = PdfReportGenerator.getShareUri(context, pdfFile)
        val chooser = Intent.createChooser(fallbackIntent, chooserTitle).apply {
            clipData = ClipData.newRawUri(pdfFile.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    fun shareReceiptToWhatsApp(
        context: Context,
        messageText: String,
        customerPhone: String? = null,
    ): Boolean {
        val normalizedPhone = sanitizePhoneForWhatsApp(customerPhone)
        if (!normalizedPhone.isNullOrBlank()) {
            val waUri = Uri.parse("https://wa.me/$normalizedPhone?text=${Uri.encode(messageText)}")
            val waIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val startedDirect = runCatching {
                context.startActivity(waIntent)
                true
            }.getOrDefault(false)
            if (startedDirect) return true
        }

        val whatsappPackageIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, messageText)
            setPackage(WHATSAPP_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val startedPkg = runCatching {
            context.startActivity(whatsappPackageIntent)
            true
        }.getOrDefault(false)
        if (startedPkg) return true

        val fallbackIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, messageText)
        }
        val chooser = Intent.createChooser(fallbackIntent, "Enviar recibo por WhatsApp").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
