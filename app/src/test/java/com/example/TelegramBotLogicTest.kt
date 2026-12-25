package com.example

import com.example.data.model.TelegramConfig
import com.example.data.model.TelegramOrder
import com.example.data.model.TelegramOrderStatus
import com.example.util.TelegramBotLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramBotLogicTest {

    @Test
    fun computeMinLayawayDepositUsd_roundsUpToCent() {
        assertEquals(30.0, TelegramBotLogic.computeMinLayawayDepositUsd(100.0, 30.0), 0.001)
        assertEquals(10.0, TelegramBotLogic.computeMinLayawayDepositUsd(33.33, 30.0), 0.001)
        assertEquals(20.0, TelegramBotLogic.computeMinLayawayDepositUsd(50.0, 40.0), 0.001)
        assertEquals(0.0, TelegramBotLogic.computeMinLayawayDepositUsd(0.0, 30.0), 0.001)
    }

    @Test
    fun parseAdminChatIds_filtersInvalidAndDeduplicates() {
        val parsed = TelegramBotLogic.parseAdminChatIds("123456, -100987654321; abc 123456\n555111")
        assertEquals(listOf("123456", "-100987654321", "555111"), parsed)
        assertTrue(TelegramBotLogic.isValidChatId("987654321"))
        assertTrue(TelegramBotLogic.isValidChatId("-1001234567890"))
        assertFalse(TelegramBotLogic.isValidChatId("12"))
        assertFalse(TelegramBotLogic.isValidChatId("not_a_number"))
    }

    @Test
    fun validateConfig_enforcesPaymentMethodAdminChatsAndDepositRange() {
        val badPct = TelegramConfig(
            storeId = "s1",
            memberUids = listOf("u1"),
            enabled = false,
            minLayawayDepositPercent = 0.0,
        )
        assertNotNull(TelegramBotLogic.validateConfig(badPct))

        val enabledNoPay = TelegramConfig(
            storeId = "s1",
            memberUids = listOf("u1"),
            enabled = true,
            minLayawayDepositPercent = 30.0,
            adminChatIds = listOf("123456"),
        )
        assertNotNull(TelegramBotLogic.validateConfig(enabledNoPay))

        val enabledNoAdmin = TelegramConfig(
            storeId = "s1",
            memberUids = listOf("u1"),
            enabled = true,
            minLayawayDepositPercent = 30.0,
            pagoMovilBank = "Banesco",
            pagoMovilPhone = "04121234567",
            pagoMovilTaxId = "V-12345678",
        )
        assertNotNull(TelegramBotLogic.validateConfig(enabledNoAdmin))

        val valid = enabledNoAdmin.copy(adminChatIds = listOf("123456789"))
        assertNull(TelegramBotLogic.validateConfig(valid))
    }

    @Test
    fun filterOrders_andTransitionGuards_workCorrectly() {
        val orders = listOf(
            TelegramOrder(
                id = "o1",
                folioNumber = "TG-1001",
                customerName = "María López",
                paymentReference = "884422",
                payerPhone = "04141112233",
                status = TelegramOrderStatus.PENDING_PAYMENT.name,
            ),
            TelegramOrder(
                id = "o2",
                folioNumber = "TG-1002",
                customerName = "Carlos Pérez",
                paymentReference = "995511",
                payerPhone = "04245556677",
                status = TelegramOrderStatus.APPROVED.name,
            ),
        )

        assertEquals(1, TelegramBotLogic.filterOrders(orders, TelegramOrderStatus.PENDING_PAYMENT, "").size)
        assertEquals(1, TelegramBotLogic.filterOrders(orders, null, "8844").size)
        assertEquals(1, TelegramBotLogic.filterOrders(orders, TelegramOrderStatus.APPROVED, "carlos").size)
        assertTrue(TelegramBotLogic.canApprove(orders[0]))
        assertFalse(TelegramBotLogic.canApprove(orders[1]))
        assertTrue(TelegramBotLogic.canReject(orders[0]))
        assertFalse(TelegramBotLogic.canReject(orders[1]))
    }

    @Test
    fun botToken_validationAndMasking_workCorrectly() {
        val valid = "7123456789:AAHdqTcvCH1vGWJxfSeofSAs0K5PALDsaw"
        assertTrue(TelegramBotLogic.isValidBotToken(valid))
        assertTrue(TelegramBotLogic.isValidBotToken("  $valid  "))
        assertFalse(TelegramBotLogic.isValidBotToken(""))
        assertFalse(TelegramBotLogic.isValidBotToken("not_a_token"))
        assertFalse(TelegramBotLogic.isValidBotToken("123:short"))
        assertEquals("7123456789:••••••••Dsaw", TelegramBotLogic.maskBotToken(valid))
    }

    @Test
    fun validateConfig_checksAssistantFieldLimits() {
        val valid = TelegramConfig(
            storeId = "s1",
            memberUids = listOf("u1"),
            enabled = true,
            minLayawayDepositPercent = 30.0,
            pagoMovilBank = "Banesco",
            pagoMovilPhone = "04121234567",
            pagoMovilTaxId = "V-12345678",
            adminChatIds = listOf("123456789"),
            assistantEnabled = true,
            businessSector = "Moda urbana",
            businessHours = "Lun-Sáb 9am-6pm",
            returnPolicy = "Cambios en 48h con etiqueta.",
            advisorContact = "@asesor_tienda",
            pickupInfo = "Entregas personales en tienda.",
        )
        assertNull(TelegramBotLogic.validateConfig(valid))
        assertNotNull(TelegramBotLogic.validateConfig(valid.copy(businessSector = "a".repeat(101))))
        assertNotNull(TelegramBotLogic.validateConfig(valid.copy(returnPolicy = "a".repeat(401))))
        assertNotNull(TelegramBotLogic.validateConfig(valid.copy(advisorContact = "a".repeat(161))))
    }
}

