package com.example.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.CurrencyType
import com.example.data.model.Layaway
import com.example.data.model.LayawayStatus
import com.example.data.model.PaymentMethodType
import com.example.data.model.Sale
import com.example.data.model.Store
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class MonthlyReportSummary(
    val monthLabel: String,
    val totalSales: Double,
    val ticketCount: Int,
    val averageTicket: Double,
    val totalTax: Double,
    val totalUnitsSold: Int,
    val salesList: List<Sale>,
    val totalCost: Double = 0.0,
    val grossProfit: Double = 0.0,
    val averageMarginPercent: Double = 0.0,
)

object PdfReportGenerator {
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f

    fun sanitizeFolioForFileName(folioNumber: String, fallback: String): String =
        folioNumber.trim()
            .replace(Regex("""[^A-Za-z0-9_-]+"""), "_")
            .trim('_')
            .ifBlank { fallback }

    fun salePdfFileName(folioNumber: String): String =
        "Recibo_${sanitizeFolioForFileName(folioNumber, "venta")}.pdf"

    fun layawayPdfFileName(folioNumber: String): String =
        "Apartado_${sanitizeFolioForFileName(folioNumber, "apartado")}.pdf"

    fun generateMonthlyReportPdf(
        context: Context,
        store: Store,
        report: MonthlyReportSummary,
        fileName: String,
        includeProfitability: Boolean = false,
    ): File {
        val versionName = VersionUtils.getAppVersionInfo(context).versionName
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportsDir, fileName)

        val document = PdfDocument()
        val cobaltColor = Color.rgb(0, 59, 149)
        val darkInk = Color.rgb(18, 19, 25)
        val mutedInk = Color.rgb(92, 99, 118)
        val surfaceTint = Color.rgb(241, 244, 251)
        val dividerColor = Color.rgb(216, 222, 234)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = cobaltColor
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = 10f
        }
        val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedInk
            textSize = 9f
        }
        val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = surfaceTint
            style = Paint.Style.FILL
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dividerColor
            strokeWidth = 1f
        }
        val kpiValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val currencySymbol = if (store.primaryCurrency == CurrencyType.BS.name) "Bs " else "$"
        val dateFormat = SimpleDateFormat("dd MMM", Locale("es", "ES"))

        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        var page = document.startPage(pageInfo)
        var canvas = page.canvas
        var y = MARGIN + 18f

        fun drawHeader(c: Canvas): Float {
            var curY = MARGIN + 16f
            c.drawText("kobaltPOS — ${store.name}", MARGIN, curY, titlePaint)
            curY += 16f
            c.drawText("REPORTE MENSUAL DE VENTAS • ${report.monthLabel.uppercase()}", MARGIN, curY, subtitlePaint)
            curY += 14f
            c.drawText(
                "ID Tienda: ${store.joinCode}  |  Moneda: ${store.primaryCurrency}  |  IVA: ${store.taxRatePercent}%",
                MARGIN,
                curY,
                mutedPaint
            )
            curY += 12f
            c.drawLine(MARGIN, curY, PAGE_WIDTH - MARGIN, curY, linePaint)
            return curY + 18f
        }

        fun drawFooter(c: Canvas, pageNum: Int) {
            val footerY = PAGE_HEIGHT - MARGIN
            c.drawLine(MARGIN, footerY - 14f, PAGE_WIDTH - MARGIN, footerY - 14f, linePaint)
            c.drawText(
                "Generado automáticamente por kobaltPOS ($versionName) • Página $pageNum",
                MARGIN,
                footerY,
                mutedPaint
            )
        }

        y = drawHeader(canvas)

        // 4 KPI Summary Cards
        val cardWidth = (PAGE_WIDTH - MARGIN * 2 - 24f) / 3f
        val kpis = listOf(
            Triple("Ventas Totales", "$currencySymbol${"%.2f".format(Locale.US, report.totalSales)}", "${report.ticketCount} tickets"),
            Triple("Ticket Promedio", "$currencySymbol${"%.2f".format(Locale.US, report.averageTicket)}", "${report.totalUnitsSold} uds vendidas"),
            Triple("IVA Acumulado", "$currencySymbol${"%.2f".format(Locale.US, report.totalTax)}", "Tasa ${store.taxRatePercent}%")
        )
        kpis.forEachIndexed { idx, (label, value, sub) ->
            val left = MARGIN + idx * (cardWidth + 12f)
            val rect = RectF(left, y, left + cardWidth, y + 66f)
            canvas.drawRoundRect(rect, 10f, 10f, cardFillPaint)
            canvas.drawText(label, left + 10f, y + 18f, mutedPaint)
            canvas.drawText(value, left + 10f, y + 38f, kpiValuePaint)
            canvas.drawText(sub, left + 10f, y + 54f, mutedPaint)
        }
        y += if (includeProfitability) 76f else 88f

        if (includeProfitability) {
            val profitKpis = listOf(
                Triple("Costo de Ventas", "$currencySymbol${"%.2f".format(Locale.US, report.totalCost)}", "Costo registrado"),
                Triple("Utilidad Bruta", "$currencySymbol${"%.2f".format(Locale.US, report.grossProfit)}", "Ventas netas - costo"),
                Triple("Margen Promedio", "${"%.1f".format(Locale.US, report.averageMarginPercent)}%", "Rentabilidad del mes")
            )
            profitKpis.forEachIndexed { idx, (label, value, sub) ->
                val left = MARGIN + idx * (cardWidth + 12f)
                val rect = RectF(left, y, left + cardWidth, y + 66f)
                canvas.drawRoundRect(rect, 10f, 10f, cardFillPaint)
                canvas.drawText(label, left + 10f, y + 18f, mutedPaint)
                canvas.drawText(value, left + 10f, y + 38f, kpiValuePaint)
                canvas.drawText(sub, left + 10f, y + 54f, mutedPaint)
            }
            y += 88f
        }

        // Table Header
        canvas.drawText("Resumen de Operaciones", MARGIN, y, boldBodyPaint)
        y += 14f
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
        y += 14f
        canvas.drawText("Fecha / Folio", MARGIN, y, mutedPaint)
        canvas.drawText("Cliente", MARGIN + 95f, y, mutedPaint)
        canvas.drawText("Artículos", MARGIN + 230f, y, mutedPaint)
        canvas.drawText("Pago", MARGIN + 390f, y, mutedPaint)
        canvas.drawText("Total", PAGE_WIDTH - MARGIN - 55f, y, mutedPaint)
        y += 8f
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
        y += 16f

        if (report.salesList.isEmpty()) {
            canvas.drawText("No hay ventas completadas registradas en este período.", MARGIN, y, mutedPaint)
            y += 22f
        } else {
            report.salesList.forEach { sale ->
                if (y > PAGE_HEIGHT - 120f) {
                    drawFooter(canvas, pageNumber)
                    document.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                    page = document.startPage(pageInfo)
                    canvas = page.canvas
                    y = drawHeader(canvas)
                }

                val saleDate = sale.createdAt?.toDate() ?: Date()
                val itemsSummary = sale.items.joinToString(", ") { "${it.quantity}x ${it.productName}" }.take(28)
                val customerLabel = sale.customerName.take(22)
                canvas.drawText("${dateFormat.format(saleDate)} #${sale.folioNumber}", MARGIN, y, bodyPaint)
                canvas.drawText(customerLabel, MARGIN + 95f, y, bodyPaint)
                canvas.drawText(itemsSummary, MARGIN + 230f, y, bodyPaint)
                canvas.drawText(sale.paymentMethod, MARGIN + 390f, y, mutedPaint)
                canvas.drawText(
                    "$currencySymbol${"%.2f".format(Locale.US, sale.totalAmount)}",
                    PAGE_WIDTH - MARGIN - 55f,
                    y,
                    boldBodyPaint
                )
                y += 18f
            }
        }

        // Totals Block
        y += 10f
        if (y > PAGE_HEIGHT - 110f) {
            drawFooter(canvas, pageNumber)
            document.finishPage(page)
            pageNumber++
            pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            page = document.startPage(pageInfo)
            canvas = page.canvas
            y = drawHeader(canvas)
        }
        canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
        y += 18f
        val subtotal = (report.totalSales - report.totalTax).coerceAtLeast(0.0)
        canvas.drawText("Subtotal sin IVA:", PAGE_WIDTH - MARGIN - 180f, y, mutedPaint)
        canvas.drawText("$currencySymbol${"%.2f".format(Locale.US, subtotal)}", PAGE_WIDTH - MARGIN - 65f, y, bodyPaint)
        y += 16f
        canvas.drawText("IVA (${store.taxRatePercent}%):", PAGE_WIDTH - MARGIN - 180f, y, mutedPaint)
        canvas.drawText("$currencySymbol${"%.2f".format(Locale.US, report.totalTax)}", PAGE_WIDTH - MARGIN - 65f, y, bodyPaint)
        y += 20f
        canvas.drawText("Total Neto:", PAGE_WIDTH - MARGIN - 180f, y, boldBodyPaint)
        canvas.drawText("$currencySymbol${"%.2f".format(Locale.US, report.totalSales)}", PAGE_WIDTH - MARGIN - 65f, y, subtitlePaint)

        drawFooter(canvas, pageNumber)
        document.finishPage(page)
        try {
            FileOutputStream(outFile).use { document.writeTo(it) }
        } finally {
            document.close()
        }
        return outFile
    }

    fun generateSaleReceiptPdf(
        context: Context,
        store: Store,
        sale: Sale,
    ): File {
        val versionName = VersionUtils.getAppVersionInfo(context).versionName
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportsDir, salePdfFileName(sale.folioNumber))

        val extraHeight = (sale.items.size * 44) + (sale.paymentSplits.size * 18)
        val pageHeight = (640 + extraHeight).coerceAtLeast(640)

        val document = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(380, pageHeight, 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 59, 149)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 19, 25)
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(32, 36, 48)
            textSize = 10f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 106, 124)
            textSize = 9f
        }
        val strikePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(120, 126, 144)
            textSize = 9f
            flags = flags or Paint.STRIKE_THRU_TEXT_FLAG
        }
        val offerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(180, 105, 0)
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(212, 218, 230)
            strokeWidth = 1f
        }

        val isBs = store.primaryCurrency == CurrencyType.BS.name
        val rate = if (sale.exchangeRateUsed > 0.0) sale.exchangeRateUsed else store.exchangeRateBsPerUsd
        val scale = if (isBs && rate > 0.0) rate else 1.0
        val sym = if (isBs) "Bs " else "$"
        var y = 34f
        canvas.drawText("kobaltPOS", 24f, y, titlePaint)
        y += 18f
        canvas.drawText(store.name, 24f, y, boldPaint)
        y += 14f
        canvas.drawText("Recibo #${sale.folioNumber} • Estado: ${sale.status}", 24f, y, mutedPaint)
        y += 14f
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
        canvas.drawText("Fecha: ${fmt.format(sale.createdAt?.toDate() ?: Date())}", 24f, y, mutedPaint)
        y += 14f
        canvas.drawText("Cliente: ${sale.customerName}", 24f, y, bodyPaint)
        y += 14f
        canvas.drawText("Cajero: ${sale.cashierName}", 24f, y, mutedPaint)
        y += 12f
        canvas.drawLine(24f, y, 356f, y, linePaint)
        y += 18f

        sale.items.forEach { item ->
            val variantInfo = listOfNotNull(
                item.size.takeIf { it.isNotBlank() },
                item.colorName.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            canvas.drawText("${item.quantity}x ${item.productName.take(26)}", 24f, y, boldPaint)
            canvas.drawText("$sym${"%.2f".format(Locale.US, item.lineTotal * scale)}", 280f, y, boldPaint)
            y += 13f
            if (variantInfo.isNotBlank()) {
                canvas.drawText(variantInfo, 32f, y, mutedPaint)
                y += 12f
            }
            if (item.hasProductDiscount) {
                val offerLabel = "Oferta -${item.productDiscountPercent.roundToInt()}% • Antes: "
                canvas.drawText(offerLabel, 32f, y, offerPaint)
                val labelWidth = offerPaint.measureText(offerLabel)
                val origText = "$sym${"%.2f".format(Locale.US, item.resolvedOriginalLineTotal() * scale)}"
                canvas.drawText(origText, 32f + labelWidth, y, strikePaint)
                y += 13f
            }
        }

        y += 6f
        canvas.drawLine(24f, y, 356f, y, linePaint)
        y += 18f
        canvas.drawText("Subtotal:", 24f, y, bodyPaint)
        canvas.drawText("$sym${"%.2f".format(Locale.US, sale.subtotalExclTax * scale)}", 280f, y, bodyPaint)
        y += 15f
        canvas.drawText("IVA (${sale.taxRatePercent}%):", 24f, y, bodyPaint)
        canvas.drawText("$sym${"%.2f".format(Locale.US, sale.taxAmount * scale)}", 280f, y, bodyPaint)
        y += 15f
        val productSavingsUsd = sale.items.sumOf {
            if (it.hasProductDiscount) it.productDiscountUsd * it.quantity.coerceAtLeast(1) else 0.0
        }
        if (productSavingsUsd > 0.0) {
            canvas.drawText("Ahorro ofertas:", 24f, y, offerPaint)
            canvas.drawText("-$sym${"%.2f".format(Locale.US, productSavingsUsd * scale)}", 280f, y, offerPaint)
            y += 15f
        }
        if (sale.discountAmount > 0.0) {
            val pctLabel = if (sale.discountPercent > 0.0) " (${"%.1f".format(Locale.US, sale.discountPercent)}%)" else ""
            val labelText = sale.couponCode?.takeIf { it.isNotBlank() }?.let { "Cupón $it$pctLabel:" } ?: "Descuento$pctLabel:"
            canvas.drawText(labelText, 24f, y, bodyPaint)
            canvas.drawText("-$sym${"%.2f".format(Locale.US, sale.discountAmount * scale)}", 280f, y, bodyPaint)
            y += 15f
        }
        canvas.drawText("TOTAL:", 24f, y, titlePaint)
        canvas.drawText("$sym${"%.2f".format(Locale.US, sale.totalAmount * scale)}", 270f, y, titlePaint)
        y += 18f
        canvas.drawText("Pago: ${sale.paymentMethod} • Vuelto: $sym${"%.2f".format(Locale.US, sale.changeAmount * scale)}", 24f, y, mutedPaint)
        if (sale.paymentSplits.isNotEmpty()) {
            y += 14f
            canvas.drawText("Desglose de pago:", 24f, y, bodyPaint)
            sale.paymentSplits.forEach { split ->
                y += 13f
                val splitSym = if (split.currency == CurrencyType.BS.name) "Bs " else "$"
                val methodName = com.example.data.model.PaymentMethodType.entries.firstOrNull { it.name == split.method }?.label ?: split.method
                val refPart = split.reference?.takeIf { it.isNotBlank() }?.let { " (Ref $it)" } ?: ""
                canvas.drawText("• $methodName: $splitSym${"%.2f".format(Locale.US, split.originalAmount)}$refPart", 28f, y, mutedPaint)
            }
        }
        y += 28f
        canvas.drawText("Gracias por su compra • kobaltPOS $versionName", 24f, y, mutedPaint)

        document.finishPage(page)
        FileOutputStream(outFile).use { document.writeTo(it) }
        } finally {
            document.close()
        }
        return outFile
    }

    fun generateLayawayReceiptPdf(
        context: Context,
        store: Store,
        layaway: Layaway,
    ): File {
        val versionName = VersionUtils.getAppVersionInfo(context).versionName
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportsDir, layawayPdfFileName(layaway.folioNumber))

        val extraHeight = (layaway.items.size * 44) + (layaway.payments.size * 26)
        val pageHeight = (700 + extraHeight).coerceAtLeast(700)

        val document = PdfDocument()
        try {
            val pageInfo = PdfDocument.PageInfo.Builder(380, pageHeight, 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 59, 149)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 19, 25)
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(32, 36, 48)
            textSize = 10f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 106, 124)
            textSize = 9f
        }
        val strikePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(120, 126, 144)
            textSize = 9f
            flags = flags or Paint.STRIKE_THRU_TEXT_FLAG
        }
        val offerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(180, 105, 0)
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val successPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 122, 69)
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(212, 218, 230)
            strokeWidth = 1f
        }

        val isBs = store.primaryCurrency == CurrencyType.BS.name
        val rate = if (layaway.exchangeRateUsed > 0.0) layaway.exchangeRateUsed else store.exchangeRateBsPerUsd
        val scale = if (isBs && rate > 0.0) rate else 1.0
        val sym = if (isBs) "Bs " else "$"
        val statusLabel = LayawayStatus.entries.firstOrNull { it.name == layaway.status }?.label ?: layaway.status
        val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "ES"))
        val dueFmt = SimpleDateFormat("dd/MM/yyyy", Locale("es", "ES"))

        var y = 34f
        canvas.drawText("kobaltPOS", 24f, y, titlePaint)
        y += 18f
        canvas.drawText(store.name, 24f, y, boldPaint)
        y += 14f
        canvas.drawText("Apartado #${layaway.folioNumber} • Estado: $statusLabel", 24f, y, mutedPaint)
        y += 14f
        canvas.drawText("Fecha: ${dateFmt.format(layaway.createdAt?.toDate() ?: Date())}", 24f, y, mutedPaint)
        if (layaway.dueDateMillis != null) {
            y += 14f
            canvas.drawText("Vencimiento: ${dueFmt.format(Date(layaway.dueDateMillis))}", 24f, y, mutedPaint)
        }
        y += 14f
        val phoneSuffix = layaway.customerPhone?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
        canvas.drawText("Cliente: ${layaway.customerName}$phoneSuffix", 24f, y, bodyPaint)
        y += 14f
        canvas.drawText("Registrado por: ${layaway.createdByName.ifBlank { "Administrador" }}", 24f, y, mutedPaint)
        y += 12f
        canvas.drawLine(24f, y, 356f, y, linePaint)
        y += 18f

        layaway.items.forEach { item ->
            val variantInfo = listOfNotNull(
                item.size.takeIf { it.isNotBlank() },
                item.colorName.takeIf { it.isNotBlank() },
            ).joinToString(" • ")
            canvas.drawText("${item.quantity}x ${item.productName.take(26)}", 24f, y, boldPaint)
            canvas.drawText("$sym${"%.2f".format(Locale.US, item.lineTotal * scale)}", 280f, y, boldPaint)
            y += 13f
            if (variantInfo.isNotBlank()) {
                canvas.drawText(variantInfo, 32f, y, mutedPaint)
                y += 12f
            }
            if (item.hasProductDiscount) {
                val offerLabel = "Oferta -${item.productDiscountPercent.roundToInt()}% • Antes: "
                canvas.drawText(offerLabel, 32f, y, offerPaint)
                val labelWidth = offerPaint.measureText(offerLabel)
                val origText = "$sym${"%.2f".format(Locale.US, item.resolvedOriginalLineTotal() * scale)}"
                canvas.drawText(origText, 32f + labelWidth, y, strikePaint)
                y += 13f
            }
        }

        y += 6f
        canvas.drawLine(24f, y, 356f, y, linePaint)
        y += 18f
        canvas.drawText("Subtotal:", 24f, y, bodyPaint)
        canvas.drawText("$sym${"%.2f".format(Locale.US, layaway.subtotalExclTax * scale)}", 280f, y, bodyPaint)
        y += 15f
        canvas.drawText("IVA (${layaway.taxRatePercent}%):", 24f, y, bodyPaint)
        canvas.drawText("$sym${"%.2f".format(Locale.US, layaway.taxAmount * scale)}", 280f, y, bodyPaint)
        y += 15f
        val productSavingsUsd = layaway.items.sumOf {
            if (it.hasProductDiscount) it.productDiscountUsd * it.quantity.coerceAtLeast(1) else 0.0
        }
        if (productSavingsUsd > 0.0) {
            canvas.drawText("Ahorro ofertas:", 24f, y, offerPaint)
            canvas.drawText("-$sym${"%.2f".format(Locale.US, productSavingsUsd * scale)}", 280f, y, offerPaint)
            y += 15f
        }
        if (layaway.discountAmount > 0.0) {
            val pctLabel = if (layaway.discountPercent > 0.0) " (${"%.1f".format(Locale.US, layaway.discountPercent)}%)" else ""
            val labelText = layaway.couponCode?.takeIf { it.isNotBlank() }?.let { "Cupón $it$pctLabel:" } ?: "Descuento$pctLabel:"
            canvas.drawText(labelText, 24f, y, bodyPaint)
            canvas.drawText("-$sym${"%.2f".format(Locale.US, layaway.discountAmount * scale)}", 280f, y, bodyPaint)
            y += 15f
        }

        canvas.drawText("Total apartado:", 24f, y, boldPaint)
        canvas.drawText("$sym${"%.2f".format(Locale.US, layaway.totalAmountUsd * scale)}", 276f, y, boldPaint)
        y += 16f
        canvas.drawText("Abonado (${layaway.payments.size} pagos):", 24f, y, successPaint)
        canvas.drawText("$sym${"%.2f".format(Locale.US, layaway.paidAmountUsd * scale)}", 276f, y, successPaint)
        y += 18f
        canvas.drawText("SALDO PENDIENTE:", 24f, y, titlePaint)
        canvas.drawText("$sym${"%.2f".format(Locale.US, layaway.remainingBalanceUsd * scale)}", 270f, y, titlePaint)

        if (layaway.payments.isNotEmpty()) {
            y += 16f
            canvas.drawLine(24f, y, 356f, y, linePaint)
            y += 16f
            canvas.drawText("Historial de abonos:", 24f, y, boldPaint)
            layaway.payments.forEach { payment ->
                y += 14f
                val methodName = PaymentMethodType.entries.firstOrNull { it.name == payment.paymentMethod }?.label
                    ?: payment.paymentMethod
                val refPart = payment.reference?.takeIf { it.isNotBlank() }?.let { " • Ref $it" } ?: ""
                val pDate = if (payment.createdAtMillis > 0L) dueFmt.format(Date(payment.createdAtMillis)) else ""
                val leftText = listOfNotNull(
                    pDate.takeIf { it.isNotBlank() },
                    "$methodName$refPart",
                ).joinToString(" • ")
                canvas.drawText("• ${leftText.take(38)}", 28f, y, mutedPaint)
                canvas.drawText("$sym${"%.2f".format(Locale.US, payment.amountUsd * scale)}", 284f, y, bodyPaint)
            }
        }

        y += 28f
        canvas.drawText("Gracias por apartar con ${store.name} • kobaltPOS $versionName", 24f, y, mutedPaint)

        document.finishPage(page)
        FileOutputStream(outFile).use { document.writeTo(it) }
        } finally {
            document.close()
        }
        return outFile
    }

    fun generateFilteredSalesSummaryPdf(
        context: Context,
        store: Store,
        reportTitle: String,
        filterSummary: String,
        summary: SalesHistorySummary,
        sales: List<Sale>,
    ): File {
        val versionName = VersionUtils.getAppVersionInfo(context).versionName
        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val fileName = "Resumen_Ventas_${sanitizeFolioForFileName(reportTitle, "ventas")}.pdf"
        val outFile = File(exportsDir, fileName)

        val document = PdfDocument()
        try {
            val cobaltColor = Color.rgb(0, 59, 149)
            val darkInk = Color.rgb(18, 19, 25)
            val mutedInk = Color.rgb(92, 99, 118)
            val surfaceTint = Color.rgb(241, 244, 251)
            val dividerColor = Color.rgb(216, 222, 234)
            val errorColor = Color.rgb(186, 26, 26)

            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkInk
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = cobaltColor
                textSize = 10.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkInk
                textSize = 9.5f
            }
            val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkInk
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = mutedInk
                textSize = 8.5f
            }
            val kpiValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = darkInk
                textSize = 13.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = surfaceTint
                style = Paint.Style.FILL
            }
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = dividerColor
                strokeWidth = 1f
            }

            val isBs = store.primaryCurrency == CurrencyType.BS.name
            val sym = if (isBs) "Bs " else "$"
            val rate = if (isBs) store.exchangeRateBsPerUsd.coerceAtLeast(1.0) else 1.0
            val fmtMoney: (Double) -> String = { usd -> "$sym${"%,.2f".format(Locale.US, usd * rate)}" }
            val dateFmt = SimpleDateFormat("dd/MM HH:mm", Locale("es", "ES"))
            val generatedFmt = SimpleDateFormat("dd MMM yyyy • HH:mm", Locale("es", "ES"))

            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            var page = document.startPage(pageInfo)
            var canvas = page.canvas
            var y = MARGIN + 18f

            // Header
            canvas.drawText(store.name, MARGIN, y, subtitlePaint)
            y += 22f
            canvas.drawText(reportTitle, MARGIN, y, titlePaint)
            y += 16f
            canvas.drawText("Filtros: $filterSummary", MARGIN, y, bodyPaint)
            y += 13f
            canvas.drawText("Generado: ${generatedFmt.format(Date())} • kobaltPOS $versionName", MARGIN, y, mutedPaint)
            y += 18f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 16f

            // KPI row (3 cards)
            val cardWidth = (PAGE_WIDTH - MARGIN * 2 - 20f) / 3f
            val cardHeight = 52f
            val kpis = listOf(
                "Total neto cobrado" to fmtMoney(summary.netTotalUsd),
                "Tickets (${summary.voidedCount} anul.)" to "${summary.completedCount} comp.",
                "Unidades / Ticket prom." to "${summary.unitsSold} / ${fmtMoney(summary.averageTicketUsd)}",
            )
            kpis.forEachIndexed { idx, (label, value) ->
                val left = MARGIN + idx * (cardWidth + 10f)
                canvas.drawRoundRect(RectF(left, y, left + cardWidth, y + cardHeight), 10f, 10f, cardFillPaint)
                canvas.drawText(label, left + 10f, y + 18f, mutedPaint)
                canvas.drawText(value, left + 10f, y + 38f, kpiValuePaint)
            }
            y += cardHeight + 18f

            // Breakdown by payment method
            if (summary.byPaymentMethodUsd.isNotEmpty()) {
                canvas.drawText("Desglose por método de pago (ventas completadas)", MARGIN, y, subtitlePaint)
                y += 14f
                summary.byPaymentMethodUsd.forEach { (methodKey, amountUsd) ->
                    val label = PaymentMethodType.entries.firstOrNull { it.name == methodKey }?.label ?: methodKey
                    canvas.drawText(label, MARGIN, y, bodyPaint)
                    canvas.drawText(fmtMoney(amountUsd), PAGE_WIDTH - MARGIN - 90f, y, boldBodyPaint)
                    y += 14f
                }
                y += 6f
                canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
                y += 16f
            }

            // Table header helper
            fun drawTableHeader() {
                canvas.drawText("Folio", MARGIN, y, boldBodyPaint)
                canvas.drawText("Fecha", MARGIN + 58f, y, boldBodyPaint)
                canvas.drawText("Cliente", MARGIN + 128f, y, boldBodyPaint)
                canvas.drawText("Cajero", MARGIN + 260f, y, boldBodyPaint)
                canvas.drawText("Método", MARGIN + 345f, y, boldBodyPaint)
                canvas.drawText("Total", PAGE_WIDTH - MARGIN - 65f, y, boldBodyPaint)
                y += 6f
                canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
                y += 13f
            }

            canvas.drawText("Detalle de tickets (${sales.size})", MARGIN, y, subtitlePaint)
            y += 14f
            drawTableHeader()

            sales.forEach { sale ->
                if (y > PAGE_HEIGHT - MARGIN - 30f) {
                    document.finishPage(page)
                    pageNumber += 1
                    pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                    page = document.startPage(pageInfo)
                    canvas = page.canvas
                    y = MARGIN + 18f
                    drawTableHeader()
                }
                val isVoided = sale.status == com.example.data.model.SaleStatusType.VOIDED.name
                val methodLabel = PaymentMethodType.entries.firstOrNull { it.name == sale.paymentMethod }?.label ?: sale.paymentMethod
                val rowPaint = if (isVoided) Paint(bodyPaint).apply { color = errorColor } else bodyPaint

                canvas.drawText("#${sale.folioNumber}${if (isVoided) "*" else ""}", MARGIN, y, rowPaint)
                canvas.drawText(dateFmt.format(sale.createdAt?.toDate() ?: Date()), MARGIN + 58f, y, mutedPaint)
                canvas.drawText(sale.customerName.take(20), MARGIN + 128f, y, rowPaint)
                canvas.drawText(sale.cashierName.take(14), MARGIN + 260f, y, mutedPaint)
                canvas.drawText(methodLabel.take(14), MARGIN + 345f, y, mutedPaint)
                canvas.drawText(fmtMoney(sale.totalAmount), PAGE_WIDTH - MARGIN - 65f, y, rowPaint)
                y += 14f
            }

            if (summary.voidedCount > 0) {
                y += 8f
                canvas.drawText("* Tickets anulados (${summary.voidedCount}) por ${fmtMoney(summary.voidedTotalUsd)} excluidos del total neto.", MARGIN, y, mutedPaint)
            }

            document.finishPage(page)
            FileOutputStream(outFile).use { document.writeTo(it) }
        } finally {
            document.close()
        }
        return outFile
    }

    fun getShareUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun shareFileIntent(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = getShareUri(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            clipData = ClipData.newRawUri(file.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }
}
