package com.example

import com.example.data.model.CartItem
import com.example.data.model.Coupon
import com.example.data.model.CurrencyType
import com.example.data.model.Customer
import com.example.data.model.DiscountType
import com.example.data.model.Layaway
import com.example.data.model.LayawayPayment
import com.example.data.model.LayawayStatus
import com.example.data.model.MemberRole
import com.example.data.model.MemberPermissions
import com.example.data.model.PaymentMethodType
import com.example.data.model.PaymentSplit
import com.example.data.model.Product
import com.example.data.model.ProductVariant
import com.example.data.model.Sale
import com.example.data.model.SaleItem
import com.example.data.model.Store
import com.example.ui.components.formatDualMoney
import com.example.ui.components.formatMoney
import com.example.ui.components.formatProductOfferBadge
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.example.util.CommercialCalculations
import com.example.util.CouponUtils
import com.example.util.CouponValidationResult
import com.example.util.DEFAULT_COLOR_PRESETS
import com.example.util.DEFAULT_PRODUCT_CATEGORIES
import com.example.util.DEFAULT_SIZE_PRESETS
import com.example.util.DescriptionListUtils
import com.example.util.SemVer
import com.example.util.SemVerBump
import com.example.util.VariantColorPreset
import com.example.util.WhatsAppReceiptHelper
import com.example.util.buildAutoColorName
import com.example.util.decodeCategoriesJson
import com.example.util.decodeColorsJson
import com.example.util.decodeSizesJson
import com.example.util.encodeCategoriesJson
import com.example.util.encodeColorsJson
import com.example.util.encodeSizesJson
import com.example.util.isValidHexColor
import com.example.util.mergeProductCategories
import com.example.util.mergeVariantColors
import com.example.util.mergeVariantSizes
import com.example.util.normalizeHexColor
import com.example.util.sanitizeCategoryName
import com.example.util.sanitizeSizeName
import com.example.util.uniqueVariantColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun memberPermissions_defaultsMatchRoles() {
        val owner = MemberPermissions.forRole(MemberRole.OWNER)
        assertTrue(owner.canManageUsers)
        assertTrue(owner.canExportPdf)

        val cashier = MemberPermissions.forRole(MemberRole.CASHIER)
        assertTrue(cashier.canProcessSales)
        assertFalse(cashier.canManageUsers)
        assertFalse(cashier.canEditPrices)
    }

    @Test
    fun product_computedTotalStockSumsVariants() {
        val product = Product(
            id = "p1",
            name = "Gorra Snapback Bicolor",
            hasVariants = true,
            totalStock = 0,
            variants = listOf(
                ProductVariant(variantId = "v1", size = "Única", colorName = "Negro / Rojo", stock = 4),
                ProductVariant(variantId = "v2", size = "Única", colorName = "Azul / Blanco", stock = 7),
            ),
        )
        assertEquals(11, product.computedTotalStock)
    }

    @Test
    fun currencyFormatting_convertsBetweenUsdAndBs() {
        val storeUsd = Store(primaryCurrency = CurrencyType.USD.name, exchangeRateBsPerUsd = 45.0)
        assertEquals("$10.00", formatDualMoney(10.0, storeUsd))

        val storeBs = Store(primaryCurrency = CurrencyType.BS.name, exchangeRateBsPerUsd = 45.0)
        assertEquals("Bs 450.00", formatDualMoney(10.0, storeBs))
        assertEquals("$12.50", formatMoney(12.5, CurrencyType.USD.name))
    }

    @Test
    fun categoryUtils_mergesDeduplicatesAndRoundTripsJson() {
        assertEquals("Calzado Deportivo", sanitizeCategoryName("  Calzado   Deportivo  "))

        val merged = mergeProductCategories(
            customCategories = listOf("Calzado", "gorras", "Todos", "  Bolsos & Mochilas "),
            products = listOf(
                Product(id = "p1", name = "Tenis", category = "calzado"),
                Product(id = "p2", name = "Lentes", category = "Lentes"),
                Product(id = "p3", name = "Stock bajo item", category = "Stock bajo"),
            ),
        )
        assertEquals(
            DEFAULT_PRODUCT_CATEGORIES + listOf("Calzado", "Bolsos & Mochilas", "Lentes"),
            merged,
        )

        val encoded = encodeCategoriesJson(listOf("Calzado", "calzado", "Café, Té & Snacks"))
        val decoded = decodeCategoriesJson(encoded)
        assertEquals(listOf("Calzado", "Café, Té & Snacks"), decoded)
    }

    @Test
    fun variantUtils_customSizesAndColorsMergeAndSerializeCleanly() {
        assertEquals("7 1/4", sanitizeSizeName("  7   1/4 "))
        assertTrue(isValidHexColor("#00e5ff"))
        assertTrue(isValidHexColor("dc2626"))
        assertFalse(isValidHexColor("#12345"))
        assertEquals("#00E5FF", normalizeHexColor("00e5ff"))
        assertEquals("Vino / Dorado", buildAutoColorName("#7F1D1D", "#D97706"))
        assertEquals("Cobalto", buildAutoColorName("#003B95", null))

        val mergedSizes = mergeVariantSizes(
            customSizes = listOf("38", "m", "  40 "),
            products = listOf(
                Product(
                    id = "p1",
                    variants = listOf(
                        ProductVariant(variantId = "v1", size = "7 1/4"),
                        ProductVariant(variantId = "v2", size = "38"),
                    ),
                )
            ),
        )
        assertEquals(DEFAULT_SIZE_PRESETS + listOf("38", "40", "7 1/4"), mergedSizes)

        val customSolid = VariantColorPreset("Vino", "#7f1d1d", null)
        val customBicolor = VariantColorPreset("Vino / Dorado", "7f1d1d", "#d97706")
        val mergedColors = mergeVariantColors(
            customColors = listOf(customSolid, customBicolor),
            products = listOf(
                Product(
                    id = "p2",
                    variants = listOf(
                        ProductVariant(
                            variantId = "v3",
                            colorName = "Negro / Rojo",
                            primaryColorHex = "#121319",
                            secondaryColorHex = "#DC2626",
                        ),
                        ProductVariant(
                            variantId = "v4",
                            colorName = "Cian / Blanco",
                            primaryColorHex = "#00E5FF",
                            secondaryColorHex = "#F8FAFC",
                        ),
                    ),
                )
            ),
        )
        assertEquals(
            DEFAULT_COLOR_PRESETS + listOf(
                VariantColorPreset("Vino", "#7F1D1D", null),
                VariantColorPreset("Vino / Dorado", "#7F1D1D", "#D97706"),
                VariantColorPreset("Cian / Blanco", "#00E5FF", "#F8FAFC"),
            ),
            mergedColors,
        )

        val decodedSizes = decodeSizesJson(encodeSizesJson(listOf("38", "38", " 40 ")))
        assertEquals(listOf("38", "40"), decodedSizes)

        val decodedColors = decodeColorsJson(encodeColorsJson(listOf(customSolid, customBicolor)))
        assertEquals(
            listOf(
                VariantColorPreset("Vino", "#7F1D1D", null),
                VariantColorPreset("Vino / Dorado", "#7F1D1D", "#D97706"),
            ),
            decodedColors,
        )
        assertFalse(decodedColors[0].isBicolor)
        assertTrue(decodedColors[1].isBicolor)
    }

    @Test
    fun variantUtils_uniqueVariantColorsDeduplicatesByColorAcrossSizes() {
        val variants = listOf(
            ProductVariant(
                variantId = "v1",
                size = "S",
                colorName = "Negro",
                primaryColorHex = "#121319",
                secondaryColorHex = null,
            ),
            ProductVariant(
                variantId = "v2",
                size = "M",
                colorName = "Negro",
                primaryColorHex = "121319",
                secondaryColorHex = null,
            ),
            ProductVariant(
                variantId = "v3",
                size = "L",
                colorName = "Negro / Rojo",
                primaryColorHex = "#121319",
                secondaryColorHex = "#dc2626",
            ),
            ProductVariant(
                variantId = "v4",
                size = "XL",
                colorName = "Negro / Rojo",
                primaryColorHex = "#121319",
                secondaryColorHex = "#DC2626",
            ),
            ProductVariant(
                variantId = "v5",
                size = "S",
                colorName = "Azul Cobalto",
                primaryColorHex = "#003B95",
                secondaryColorHex = null,
            ),
            ProductVariant(
                variantId = "v6",
                size = "M",
                colorName = "Blanco",
                primaryColorHex = "#F8FAFC",
                secondaryColorHex = null,
            ),
            ProductVariant(
                variantId = "v7",
                size = "L",
                colorName = "Verde / Crema",
                primaryColorHex = "#15803d",
                secondaryColorHex = "#fef3c7",
            ),
        )

        val unique = uniqueVariantColors(variants)
        assertEquals(
            listOf(
                VariantColorPreset("Negro", "#121319", null),
                VariantColorPreset("Negro / Rojo", "#121319", "#DC2626"),
                VariantColorPreset("Azul Cobalto", "#003B95", null),
                VariantColorPreset("Blanco", "#F8FAFC", null),
                VariantColorPreset("Verde / Crema", "#15803D", "#FEF3C7"),
            ),
            unique,
        )
    }

    @Test
    fun productImageProcessor_dimensionsAndUriClassification() {
        assertEquals(2, com.example.util.ProductImageProcessor.calculateInSampleSize(4000, 3000, 1080))
        assertEquals(1, com.example.util.ProductImageProcessor.calculateInSampleSize(900, 600, 1080))

        assertEquals(1080 to 810, com.example.util.ProductImageProcessor.computeScaledDimensions(2160, 1620, 1080))
        assertEquals(800 to 600, com.example.util.ProductImageProcessor.computeScaledDimensions(800, 600, 1080))

        assertTrue(com.example.util.ProductImageProcessor.isRemoteHttpUrl("https://i.ibb.co/abc/prod.jpg"))
        assertFalse(com.example.util.ProductImageProcessor.isRemoteHttpUrl("file:///data/user/0/app/files/prod.jpg"))
        assertTrue(com.example.util.ProductImageProcessor.isLocalPhotoReference("file:///data/user/0/app/files/prod.jpg"))
        assertTrue(com.example.util.ProductImageProcessor.isLocalPhotoReference("content://media/external/images/1"))
        assertFalse(com.example.util.ProductImageProcessor.isLocalPhotoReference("https://i.ibb.co/abc/prod.jpg"))
        assertEquals(
            "/data/user/0/app/files/prod.jpg",
            com.example.util.ProductImageProcessor.extractLocalFilePath("file:///data/user/0/app/files/prod.jpg"),
        )
    }

    @Test
    fun imgBbUploader_validatesKeyAndParsesResponses() = kotlinx.coroutines.test.runTest {
        val tempFile = java.io.File.createTempFile("kobalt_test_", ".jpg").apply {
            writeBytes(byteArrayOf(1, 2, 3, 4))
            deleteOnExit()
        }

        val fakeServiceSuccess = object : com.example.data.remote.ImgBbApiService {
            override suspend fun uploadImage(
                apiKey: String,
                image: okhttp3.MultipartBody.Part,
                name: okhttp3.RequestBody?,
            ): retrofit2.Response<com.example.data.remote.ImgBbUploadResponse> {
                return retrofit2.Response.success(
                    com.example.data.remote.ImgBbUploadResponse(
                        data = com.example.data.remote.ImgBbData(
                            id = "abc123",
                            url = "https://i.ibb.co/abc123/product.jpg",
                            displayUrl = "https://i.ibb.co/abc123/product.jpg",
                        ),
                        success = true,
                        status = 200,
                    )
                )
            }
        }

        // Placeholder key -> PermanentFailure
        val missingKeyUploader = com.example.data.remote.ImgBbUploader(
            service = fakeServiceSuccess,
            apiKeyProvider = { com.example.data.remote.IMGBB_PLACEHOLDER_KEY },
        )
        val missingOutcome = missingKeyUploader.upload(tempFile, "test_prod")
        assertTrue(missingOutcome is com.example.data.remote.ImgBbUploadOutcome.PermanentFailure)

        // Valid key + 200 OK -> Success
        val validUploader = com.example.data.remote.ImgBbUploader(
            service = fakeServiceSuccess,
            apiKeyProvider = { "valid_test_key" },
        )
        val okOutcome = validUploader.upload(tempFile, "test_prod")
        assertEquals(
            com.example.data.remote.ImgBbUploadOutcome.Success("https://i.ibb.co/abc123/product.jpg"),
            okOutcome,
        )

        // Network IOException -> RetryableFailure
        val ioErrorUploader = com.example.data.remote.ImgBbUploader(
            service = object : com.example.data.remote.ImgBbApiService {
                override suspend fun uploadImage(
                    apiKey: String,
                    image: okhttp3.MultipartBody.Part,
                    name: okhttp3.RequestBody?,
                ): retrofit2.Response<com.example.data.remote.ImgBbUploadResponse> {
                    throw java.io.IOException("Timeout")
                }
            },
            apiKeyProvider = { "valid_test_key" },
        )
        assertTrue(ioErrorUploader.upload(tempFile, "test_prod") is com.example.data.remote.ImgBbUploadOutcome.RetryableFailure)
    }

    @Test
    fun product_unitProfitAndMarginPercentCalculateAccurately() {
        val prod = Product(id = "p_cost", basePriceExclTax = 25.0, unitCostUsd = 15.0)
        assertEquals(10.0, prod.unitProfitUsd(), 0.001)
        assertEquals(40.0, prod.marginPercent(), 0.001)

        val zeroPrice = Product(id = "p_zero", basePriceExclTax = 0.0, unitCostUsd = 5.0)
        assertEquals(0.0, zeroPrice.marginPercent(), 0.001)
    }

    @Test
    fun commercialCalculations_cartDiscountsAndMarginsRespectCapsAndCurrencies() {
        val storeUsd = Store(primaryCurrency = CurrencyType.USD.name, exchangeRateBsPerUsd = 50.0, taxRatePercent = 16.0)
        val cart = listOf(
            CartItem(
                product = Product(id = "p1", basePriceExclTax = 100.0, unitCostUsd = 60.0, taxExempt = true),
                quantity = 2,
            ),
        )

        // 10% discount on $200 = $20 discount, $180 net revenue, $120 cost -> $60 profit (33.33% margin)
        val pctPricing = CommercialCalculations.computeCartPricing(
            cartItems = cart,
            store = storeUsd,
            discountType = DiscountType.PERCENT,
            rawDiscountValue = 10.0,
        )
        assertEquals(200.0, pctPricing.subtotalExclTaxUsd, 0.001)
        assertEquals(0.0, pctPricing.taxUsd, 0.001)
        assertEquals(20.0, pctPricing.discountUsd, 0.001)
        assertEquals(10.0, pctPricing.effectiveDiscountPercent, 0.001)
        assertEquals(180.0, pctPricing.totalUsd, 0.001)
        assertEquals(120.0, pctPricing.totalCostUsd, 0.001)
        assertEquals(60.0, pctPricing.grossProfitUsd, 0.001)
        assertEquals(33.333, pctPricing.marginPercent, 0.01)

        // Over-limit fixed discount clamps to total
        val clampedFixed = CommercialCalculations.computeCartPricing(
            cartItems = cart,
            store = storeUsd,
            discountType = DiscountType.FIXED,
            rawDiscountValue = 500.0,
        )
        assertEquals(200.0, clampedFixed.discountUsd, 0.001)
        assertEquals(0.0, clampedFixed.totalUsd, 0.001)

        // BS store converts fixed discount input from BS to USD
        val storeBs = Store(primaryCurrency = CurrencyType.BS.name, exchangeRateBsPerUsd = 50.0, taxRatePercent = 16.0)
        val bsFixed = CommercialCalculations.computeCartPricing(
            cartItems = cart,
            store = storeBs,
            discountType = DiscountType.FIXED,
            rawDiscountValue = 1000.0, // 1000 Bs / 50 = $20
        )
        assertEquals(20.0, bsFixed.discountUsd, 0.001)
        assertEquals(180.0, bsFixed.totalUsd, 0.001)
    }

    @Test
    fun commercialCalculations_mixedPaymentsValidateCashChangeNonCashAndDeposits() {
        // Multi-currency exact + cash change allowed
        val cashAndMobile = listOf(
            PaymentSplit(method = PaymentMethodType.MOBILE_PAY.name, currency = CurrencyType.BS.name, originalAmount = 2500.0, amountUsd = 50.0),
            PaymentSplit(method = PaymentMethodType.CASH.name, currency = CurrencyType.USD.name, originalAmount = 60.0, amountUsd = 60.0),
        )
        val coveredWithChange = CommercialCalculations.evaluateMixedPayments(cashAndMobile, targetTotalUsd = 100.0)
        assertTrue(coveredWithChange.isCoveredForSale)
        assertEquals(10.0, coveredWithChange.changeUsd, 0.001)
        assertEquals(0.0, coveredWithChange.remainingUsd, 0.001)

        // Non-cash overpayment blocked
        val cardOnlyOverpay = listOf(
            PaymentSplit(method = PaymentMethodType.CARD.name, currency = CurrencyType.USD.name, originalAmount = 120.0, amountUsd = 120.0),
        )
        val blockedOverpay = CommercialCalculations.evaluateMixedPayments(cardOnlyOverpay, targetTotalUsd = 100.0)
        assertFalse(blockedOverpay.isCoveredForSale)

        // Partial layaway deposit valid
        val partialDeposit = listOf(
            PaymentSplit(method = PaymentMethodType.MOBILE_PAY.name, currency = CurrencyType.BS.name, originalAmount = 1500.0, amountUsd = 30.0),
        )
        val depositEval = CommercialCalculations.evaluateMixedPayments(partialDeposit, targetTotalUsd = 100.0)
        assertFalse(depositEval.isCoveredForSale)
        assertTrue(depositEval.isValidForLayawayDeposit)
        assertEquals(70.0, depositEval.remainingUsd, 0.001)
    }

    @Test
    fun whatsAppReceiptHelper_sanitizesPhonesAndBuildsSaleAndLayawayReceipts() {
        assertEquals("584121234567", WhatsAppReceiptHelper.sanitizePhoneForWhatsApp("0412-123-4567"))
        assertEquals("584149876543", WhatsAppReceiptHelper.sanitizePhoneForWhatsApp("+58 414 987 6543"))
        assertNull(WhatsAppReceiptHelper.sanitizePhoneForWhatsApp("12345"))
        assertNull(WhatsAppReceiptHelper.sanitizePhoneForWhatsApp("   "))

        val store = Store(name = "Kobalt Moda", primaryCurrency = CurrencyType.USD.name, exchangeRateBsPerUsd = 50.0)
        val sale = Sale(
            id = "s1",
            folioNumber = "0042",
            customerName = "María Pérez",
            subtotalExclTax = 50.0,
            taxRatePercent = 16.0,
            taxAmount = 8.0,
            discountAmount = 5.8,
            discountPercent = 10.0,
            totalAmount = 52.2,
            paymentMethod = PaymentMethodType.MIXED.name,
            paymentSplits = listOf(
                PaymentSplit(method = PaymentMethodType.CASH.name, currency = CurrencyType.USD.name, originalAmount = 30.0, amountUsd = 30.0),
                PaymentSplit(method = PaymentMethodType.MOBILE_PAY.name, currency = CurrencyType.BS.name, originalAmount = 1110.0, amountUsd = 22.2, reference = "9981"),
            ),
            items = listOf(
                SaleItem(productName = "Franela Oversize", size = "M", colorName = "Negro", quantity = 1, lineTotal = 50.0),
            ),
        )
        val saleText = WhatsAppReceiptHelper.buildSaleReceiptText(store, sale)
        assertTrue(saleText.contains("Kobalt Moda"))
        assertTrue(saleText.contains("#0042"))
        assertTrue(saleText.contains("María Pérez"))
        assertTrue(saleText.contains("Método mixto"))
        assertTrue(saleText.contains("Ref: 9981"))

        val layaway = Layaway(
            id = "l1",
            folioNumber = "AP-0010",
            customerName = "Carlos Ruiz",
            totalAmountUsd = 100.0,
            paidAmountUsd = 40.0,
            remainingBalanceUsd = 60.0,
            status = LayawayStatus.OPEN.name,
            items = listOf(SaleItem(productName = "Chaqueta Denim", quantity = 1, lineTotal = 100.0)),
            payments = listOf(LayawayPayment(paymentId = "pay1", amountUsd = 40.0)),
        )
        val layawayText = WhatsAppReceiptHelper.buildLayawayReceiptText(store, layaway)
        assertTrue(layawayText.contains("#AP-0010"))
        assertTrue(layawayText.contains("Carlos Ruiz"))
        assertTrue(layawayText.contains("SALDO PENDIENTE"))
    }

    @Test
    fun descriptionListUtils_parsesFormatsSerializesAndAutoBulletsOnEnter() {
        val raw = "  • Algodón peinado \n - Corte oversize\n\n<ul><li>Costuras reforzadas</li></ul>  "
        assertEquals(
            listOf("Algodón peinado", "Corte oversize", "Costuras reforzadas"),
            DescriptionListUtils.parseDescriptionLines(raw),
        )
        assertEquals(
            "• Algodón peinado\n• Corte oversize\n• Costuras reforzadas",
            DescriptionListUtils.formatForBulletEditor(raw),
        )
        assertEquals(
            "Algodón peinado\nCorte oversize\nCosturas reforzadas",
            DescriptionListUtils.serializeDescriptionLines("• Algodón peinado\n• \n• Corte oversize\n• Costuras reforzadas"),
        )
        assertNull(DescriptionListUtils.serializeDescriptionLines("• \n  "))

        // Typing first char on empty editor auto-prefixes "• "
        val startEmpty = TextFieldValue("", TextRange(0))
        val typedFirst = DescriptionListUtils.applyBulletEditorChange(
            previous = startEmpty,
            incoming = TextFieldValue("M", TextRange(1)),
        )
        assertEquals("• M", typedFirst.text)
        assertEquals(TextRange(3), typedFirst.selection)

        // Pressing Enter auto-inserts "• " on the new line
        val beforeEnter = TextFieldValue("• Material", TextRange(10))
        val afterEnter = DescriptionListUtils.applyBulletEditorChange(
            previous = beforeEnter,
            incoming = TextFieldValue("• Material\n", TextRange(11)),
        )
        assertEquals("• Material\n• ", afterEnter.text)
        assertEquals(TextRange(13), afterEnter.selection)

        // Backspacing an empty bullet line deletes "\n•" cleanly
        val afterBackspace = DescriptionListUtils.applyBulletEditorChange(
            previous = afterEnter,
            incoming = TextFieldValue("• Material\n•", TextRange(12)),
        )
        assertEquals("• Material", afterBackspace.text)
        assertEquals(TextRange(10), afterBackspace.selection)
    }

    @Test
    fun semVer_parsesFormatsAndBumpsPatchMinorMajorCorrectly() {
        val base = SemVer.parse("V 0.0.1")
        assertEquals(SemVer(0, 0, 1), base)
        assertEquals("V 0.0.2", base!!.bump(SemVerBump.PATCH).format())
        assertEquals("V 0.1.0", base.bump(SemVerBump.MINOR).format())
        assertEquals("V 1.0.0", base.bump(SemVerBump.MAJOR).format())

        val current = SemVer.parse("V 0.0.20")!!
        assertEquals("V 0.0.21", current.bump(SemVerBump.PATCH).format())
        assertEquals("V 0.1.0", current.bump(SemVerBump.MINOR).format())
        assertEquals("V 1.0.0", current.bump(SemVerBump.MAJOR).format())

        assertNull(SemVer.parse("invalid"))
    }

    @Test
    fun product_discountsCalculatePercentFixedVariantsAndProfitAccurately() {
        val storeUsd = Store(primaryCurrency = CurrencyType.USD.name, exchangeRateBsPerUsd = 50.0)
        val percentProd = Product(
            id = "p_pct",
            basePriceExclTax = 20.0,
            unitCostUsd = 10.0,
            discountEnabled = true,
            discountType = DiscountType.PERCENT.name,
            discountValue = 15.0,
        )
        assertTrue(percentProd.hasActiveDiscount())
        assertEquals(3.0, percentProd.unitDiscountUsd(), 0.001)
        assertEquals(17.0, percentProd.effectiveUnitPriceExclTax(), 0.001)
        assertEquals(7.0, percentProd.unitProfitUsd(), 0.001)
        assertEquals(41.176, percentProd.marginPercent(), 0.01)
        assertEquals("-15%", formatProductOfferBadge(percentProd, storeUsd))

        val variant = ProductVariant(
            variantId = "v1",
            size = "L",
            colorName = "Cobalto",
            priceExclTaxOverride = 40.0,
        )
        val cartVariant = CartItem(product = percentProd, variant = variant, quantity = 1)
        assertEquals(40.0, cartVariant.originalUnitPriceExclTax, 0.001)
        assertEquals(6.0, cartVariant.productDiscountPerUnitUsd, 0.001)
        assertEquals(34.0, cartVariant.unitPriceExclTax, 0.001)
        assertEquals(15.0, cartVariant.productDiscountPercent, 0.001)

        val fixedClamped = Product(
            id = "p_fix",
            basePriceExclTax = 20.0,
            discountEnabled = true,
            discountType = DiscountType.FIXED.name,
            discountValue = 30.0,
        )
        assertEquals(20.0, fixedClamped.unitDiscountUsd(), 0.001)
        assertEquals(0.0, fixedClamped.effectiveUnitPriceExclTax(), 0.001)
        assertEquals("-$20.00", formatProductOfferBadge(fixedClamped, storeUsd))

        val disabledProd = percentProd.copy(discountEnabled = false)
        assertFalse(disabledProd.hasActiveDiscount())
        assertEquals(0.0, disabledProd.unitDiscountUsd(), 0.001)
        assertEquals(20.0, disabledProd.effectiveUnitPriceExclTax(), 0.001)
        assertNull(formatProductOfferBadge(disabledProd, storeUsd))
    }

    @Test
    fun commercialCalculations_neverStacksCheckoutDiscountOnProductDiscountedItems() {
        val storeUsd = Store(primaryCurrency = CurrencyType.USD.name, exchangeRateBsPerUsd = 50.0, taxRatePercent = 16.0)
        val offerProd = Product(
            id = "p_offer",
            basePriceExclTax = 20.0,
            unitCostUsd = 10.0,
            discountEnabled = true,
            discountType = DiscountType.PERCENT.name,
            discountValue = 20.0,
            taxExempt = true,
        )
        val regularProd = Product(
            id = "p_reg",
            basePriceExclTax = 50.0,
            unitCostUsd = 25.0,
            discountEnabled = false,
            taxExempt = true,
        )

        // All items discounted -> general checkout discount must remain 0.0
        val allDiscounted = CommercialCalculations.computeCartPricing(
            cartItems = listOf(CartItem(product = offerProd, quantity = 2)),
            store = storeUsd,
            discountType = DiscountType.PERCENT,
            rawDiscountValue = 15.0,
        )
        assertEquals(32.0, allDiscounted.subtotalExclTaxUsd, 0.001)
        assertEquals(8.0, allDiscounted.productDiscountSavingsUsd, 0.001)
        assertEquals(0.0, allDiscounted.discountUsd, 0.001)
        assertEquals(32.0, allDiscounted.totalUsd, 0.001)
        assertTrue(allDiscounted.allItemsHaveProductDiscount)
        assertEquals(2, allDiscounted.discountedItemsCount)
        assertEquals(0, allDiscounted.eligibleItemsCount)

        // Mixed cart -> 10% checkout discount applies ONLY to $50 regular item ($5.00), never on $16 offer item
        val mixedPct = CommercialCalculations.computeCartPricing(
            cartItems = listOf(
                CartItem(product = offerProd, quantity = 1),
                CartItem(product = regularProd, quantity = 1),
            ),
            store = storeUsd,
            discountType = DiscountType.PERCENT,
            rawDiscountValue = 10.0,
        )
        assertEquals(66.0, mixedPct.subtotalExclTaxUsd, 0.001)
        assertEquals(4.0, mixedPct.productDiscountSavingsUsd, 0.001)
        assertEquals(5.0, mixedPct.discountUsd, 0.001)
        assertEquals(61.0, mixedPct.totalUsd, 0.001)
        assertFalse(mixedPct.allItemsHaveProductDiscount)
        assertEquals(1, mixedPct.discountedItemsCount)
        assertEquals(1, mixedPct.eligibleItemsCount)

        // Oversized FIXED checkout discount caps at eligibleGrossUsd ($50) so offer item stays $16
        val mixedFixed = CommercialCalculations.computeCartPricing(
            cartItems = listOf(
                CartItem(product = offerProd, quantity = 1),
                CartItem(product = regularProd, quantity = 1),
            ),
            store = storeUsd,
            discountType = DiscountType.FIXED,
            rawDiscountValue = 100.0,
        )
        assertEquals(50.0, mixedFixed.discountUsd, 0.001)
        assertEquals(16.0, mixedFixed.totalUsd, 0.001)
    }

    @Test
    fun saleItem_andWhatsAppReceiptHelper_preserveOriginalAndDiscountedPrices() {
        val store = Store(name = "Kobalt Moda", primaryCurrency = CurrencyType.USD.name, exchangeRateBsPerUsd = 50.0)
        val item = SaleItem(
            productName = "Gorra Edición",
            quantity = 2,
            unitPriceExclTax = 16.0,
            originalUnitPriceExclTax = 20.0,
            productDiscountPercent = 20.0,
            productDiscountUsd = 4.0,
            lineTotal = 37.12, // 2 * 16 * 1.16
        )
        assertTrue(item.hasProductDiscount)
        assertEquals(46.40, item.resolvedOriginalLineTotal(), 0.01)

        val sale = Sale(
            folioNumber = "0099",
            customerName = "Ana",
            subtotalExclTax = 32.0,
            taxRatePercent = 16.0,
            taxAmount = 5.12,
            totalAmount = 37.12,
            items = listOf(item),
        )
        val msg = WhatsAppReceiptHelper.buildSaleReceiptText(store, sale)
        assertTrue(msg.contains("Antes: ~$46.40~ (-20%) Ahora: $37.12"))
        assertTrue(msg.contains("Ahorro ofertas en productos: -$8.00"))
    }

    @Test
    fun product_multiPhotoGalleryAndCoverResolution() {
        // Legacy product with only photoUri resolves cleanly to 1-element gallery
        val legacy = Product(
            id = "p1",
            storeId = "s1",
            name = "Gorra Clásica",
            photoUri = "https://i.ibb.co/a/front.jpg",
        )
        assertEquals(listOf("https://i.ibb.co/a/front.jpg"), legacy.resolvedPhotoUris())
        assertEquals("https://i.ibb.co/a/front.jpg", legacy.resolvedCoverPhotoUri())

        // Multi-photo product preserves gallery order and distinct entries while honoring non-first cover
        val multi = Product(
            id = "p2",
            storeId = "s1",
            name = "Franela Oversize",
            photoUri = "https://i.ibb.co/b/side.jpg",
            photoUris = listOf(
                "https://i.ibb.co/a/front.jpg",
                "https://i.ibb.co/b/side.jpg",
                "https://i.ibb.co/c/back.jpg",
                "https://i.ibb.co/b/side.jpg",
            ),
        )
        assertEquals(
            listOf(
                "https://i.ibb.co/a/front.jpg",
                "https://i.ibb.co/b/side.jpg",
                "https://i.ibb.co/c/back.jpg",
            ),
            multi.resolvedPhotoUris(),
        )
        assertEquals("https://i.ibb.co/b/side.jpg", multi.resolvedCoverPhotoUri())

        val createMap = multi.toCreateMap()
        assertEquals("https://i.ibb.co/b/side.jpg", createMap["photoUri"])
        @Suppress("UNCHECKED_CAST")
        val mappedGallery = createMap["photoUris"] as List<String>
        assertEquals(3, mappedGallery.size)
    }

    @Test
    fun whatsAppReceiptHelper_buildsShortGreetingsForSalesAndLayaways() {
        val store = Store(name = "Kobalt Moda", primaryCurrency = CurrencyType.USD.name, exchangeRateBsPerUsd = 50.0)
        val namedSale = Sale(
            folioNumber = "0105",
            customerName = "Lucía Méndez",
            totalAmount = 64.50,
        )
        val namedGreeting = WhatsAppReceiptHelper.buildSaleGreetingText(store, namedSale)
        assertTrue(namedGreeting.contains("¡Hola Lucía Méndez!"))
        assertTrue(namedGreeting.contains("Kobalt Moda"))
        assertTrue(namedGreeting.contains("#0105"))
        assertTrue(namedGreeting.contains("$64.50"))
        assertFalse(namedGreeting.contains("--------------------------------"))

        val anonymousSale = namedSale.copy(customerName = "Consumidor final")
        val anonGreeting = WhatsAppReceiptHelper.buildSaleGreetingText(store, anonymousSale)
        assertTrue(anonGreeting.startsWith("¡Hola! Gracias por tu compra"))

        val openLayaway = Layaway(
            folioNumber = "AP-0021",
            customerName = "Carlos Ruiz",
            totalAmountUsd = 120.0,
            paidAmountUsd = 50.0,
            remainingBalanceUsd = 70.0,
            status = LayawayStatus.OPEN.name,
        )
        val openLayawayGreeting = WhatsAppReceiptHelper.buildLayawayGreetingText(store, openLayaway)
        assertTrue(openLayawayGreeting.contains("¡Hola Carlos Ruiz!"))
        assertTrue(openLayawayGreeting.contains("#AP-0021"))
        assertTrue(openLayawayGreeting.contains("$70.00"))

        val settledLayaway = openLayaway.copy(
            paidAmountUsd = 120.0,
            remainingBalanceUsd = 0.0,
            status = LayawayStatus.COMPLETED.name,
        )
        val settledGreeting = WhatsAppReceiptHelper.buildLayawayGreetingText(store, settledLayaway)
        assertTrue(settledGreeting.contains("Completado"))

        assertEquals("Recibo_0088.pdf", com.example.util.PdfReportGenerator.salePdfFileName("0088"))
        assertEquals("Recibo_0088_A.pdf", com.example.util.PdfReportGenerator.salePdfFileName("0088/A"))
        assertEquals("Apartado_AP-0044.pdf", com.example.util.PdfReportGenerator.layawayPdfFileName("AP-0044"))
        assertEquals("Apartado_apartado.pdf", com.example.util.PdfReportGenerator.layawayPdfFileName("   "))
    }

    @Test
    fun couponUtils_sanitizesGeneratesRandomAndValidatesLimitsAndStacking() {
        assertEquals("VERANO-20_VIP", CouponUtils.sanitizeCouponCode("  verano-20_vip!@# "))
        assertTrue(CouponUtils.isValidCouponCodeFormat("VERANO20"))
        assertFalse(CouponUtils.isValidCouponCodeFormat("A"))
        assertEquals("15%", CouponUtils.formatPercentLabel(15.0))
        assertEquals("12.5%", CouponUtils.formatPercentLabel(12.5))

        // Random code avoids ambiguous characters (0, O, 1, I) and avoids duplicates
        val generated = CouponUtils.generateRandomCouponCode(existingCodes = listOf("KBL-AAAAAA"))
        assertTrue(generated.startsWith("KBL-"))
        assertEquals(10, generated.length)
        assertFalse(generated.substringAfter("KBL-").any { it in setOf('0', 'O', '1', 'I') })

        val regularItem = CartItem(
            product = Product(id = "p1", name = "Franela", basePriceExclTax = 50.0, taxExempt = true),
            quantity = 1,
        )
        val discountedItem = CartItem(
            product = Product(
                id = "p2",
                name = "Gorra Oferta",
                basePriceExclTax = 20.0,
                discountEnabled = true,
                discountType = DiscountType.PERCENT.name,
                discountValue = 25.0,
                taxExempt = true,
            ),
            quantity = 1,
        )
        val customer = Customer(id = "cust_ana", name = "Ana López")
        val now = 1_700_000_000_000L

        val baseCoupon = Coupon(
            id = "c1",
            storeId = "s1",
            code = "VIP20",
            discountPercent = 20.0,
            active = true,
            maxUses = 5,
            usedCount = 2,
            maxUsesPerUser = 2,
            userUsageCounts = mapOf("cust_ana" to 1),
            expiresAtMillis = now + 86_400_000L,
        )

        // Paused coupon rejected
        val pausedResult = CouponUtils.validateCouponForCheckout(
            coupons = listOf(baseCoupon.copy(active = false)),
            rawCode = "vip20",
            cartItems = listOf(regularItem),
            selectedCustomer = customer,
            nowMillis = now,
        )
        assertTrue(pausedResult is CouponValidationResult.Invalid)

        // Expired coupon rejected
        val expiredResult = CouponUtils.validateCouponForCheckout(
            coupons = listOf(baseCoupon.copy(expiresAtMillis = now - 1000L)),
            rawCode = "VIP20",
            cartItems = listOf(regularItem),
            selectedCustomer = customer,
            nowMillis = now,
        )
        assertTrue(expiredResult is CouponValidationResult.Invalid)

        // Global usage limit exhausted rejected
        val exhaustedResult = CouponUtils.validateCouponForCheckout(
            coupons = listOf(baseCoupon.copy(usedCount = 5)),
            rawCode = "VIP20",
            cartItems = listOf(regularItem),
            selectedCustomer = customer,
            nowMillis = now,
        )
        assertTrue(exhaustedResult is CouponValidationResult.Invalid)

        // Per-user limit requires registered customer (not consumidor_final / null)
        val anonResult = CouponUtils.validateCouponForCheckout(
            coupons = listOf(baseCoupon),
            rawCode = "VIP20",
            cartItems = listOf(regularItem),
            selectedCustomer = null,
            nowMillis = now,
        )
        assertTrue(anonResult is CouponValidationResult.Invalid)

        // Customer with 2/2 uses already used is rejected
        val capReachedResult = CouponUtils.validateCouponForCheckout(
            coupons = listOf(baseCoupon.copy(userUsageCounts = mapOf("cust_ana" to 2))),
            rawCode = "VIP20",
            cartItems = listOf(regularItem),
            selectedCustomer = customer,
            nowMillis = now,
        )
        assertTrue(capReachedResult is CouponValidationResult.Invalid)

        // Cart with ONLY already-discounted items is rejected
        val allDiscountedResult = CouponUtils.validateCouponForCheckout(
            coupons = listOf(baseCoupon),
            rawCode = "VIP20",
            cartItems = listOf(discountedItem),
            selectedCustomer = customer,
            nowMillis = now,
        )
        assertTrue(allDiscountedResult is CouponValidationResult.Invalid)

        // Mixed cart (1 regular + 1 already discounted) is Valid with partial-application notice
        val mixedResult = CouponUtils.validateCouponForCheckout(
            coupons = listOf(baseCoupon),
            rawCode = " vip20 ",
            cartItems = listOf(regularItem, discountedItem),
            selectedCustomer = customer,
            nowMillis = now,
        )
        assertTrue(mixedResult is CouponValidationResult.Valid)
        val validMixed = mixedResult as CouponValidationResult.Valid
        assertEquals(1, validMixed.eligibleItemsCount)
        assertEquals(1, validMixed.discountedItemsCount)
        assertTrue(validMixed.noticeMessage?.contains("1 artículo(s)") == true)

        // Coupon code appears in WhatsApp receipt summary
        val store = Store(name = "Kobalt Moda", primaryCurrency = CurrencyType.USD.name)
        val saleWithCoupon = Sale(
            folioNumber = "0200",
            customerName = "Ana López",
            subtotalExclTax = 50.0,
            taxRatePercent = 0.0,
            discountType = DiscountType.PERCENT.name,
            discountPercent = 20.0,
            discountAmount = 10.0,
            couponId = "c1",
            couponCode = "VIP20",
            totalAmount = 40.0,
        )
        val receiptText = WhatsAppReceiptHelper.buildSaleReceiptText(store, saleWithCoupon)
        assertTrue(receiptText.contains("Cupón VIP20"))
    }
}
