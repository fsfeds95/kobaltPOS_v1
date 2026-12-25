package com.example

import com.example.data.model.Customer
import com.example.data.model.Sale
import com.example.ui.screens.CustomerDirectoryLogic
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomerManagementTest {

    private val sampleCustomers = listOf(
        Customer(
            id = "c1",
            name = "Carlos Méndez",
            phone = "0414-1234567",
            email = "carlos@ejemplo.com",
            taxId = "V-12345678",
            address = "Av. Bolívar Norte",
            notes = "Prefiere pago en efectivo",
            vip = true,
        ),
        Customer(
            id = "c2",
            name = "Ana Pérez",
            phone = "0424-9876543",
            email = "ana.perez@correo.com",
            taxId = "J-98765432-1",
            address = "Centro Comercial Este",
            vip = false,
        ),
        Customer(
            id = "c3",
            name = "Beatriz Gómez",
            phone = "0412-5550000",
            email = null,
            taxId = "V-55500000",
            vip = true,
        ),
    )

    @Test
    fun filterCustomersSortsAlphabeticallyWhenQueryEmpty() {
        val result = CustomerDirectoryLogic.filterCustomers(sampleCustomers, "", vipOnly = false)
        assertEquals(listOf("Ana Pérez", "Beatriz Gómez", "Carlos Méndez"), result.map { it.name })
    }

    @Test
    fun filterCustomersSupportsVipOnlyToggle() {
        val result = CustomerDirectoryLogic.filterCustomers(sampleCustomers, "", vipOnly = true)
        assertEquals(listOf("Beatriz Gómez", "Carlos Méndez"), result.map { it.name })
    }

    @Test
    fun filterCustomersMatchesNamePhoneEmailTaxIdAndAddress() {
        assertEquals(
            listOf("c1"),
            CustomerDirectoryLogic.filterCustomers(sampleCustomers, "carlos", false).map { it.id },
        )
        assertEquals(
            listOf("c2"),
            CustomerDirectoryLogic.filterCustomers(sampleCustomers, "9876543", false).map { it.id },
        )
        assertEquals(
            listOf("c2"),
            CustomerDirectoryLogic.filterCustomers(sampleCustomers, "correo.com", false).map { it.id },
        )
        assertEquals(
            listOf("c3"),
            CustomerDirectoryLogic.filterCustomers(sampleCustomers, "V-55500000", false).map { it.id },
        )
        assertEquals(
            listOf("c1"),
            CustomerDirectoryLogic.filterCustomers(sampleCustomers, "Bolívar", false).map { it.id },
        )
    }

    @Test
    fun filterCustomersCombinesSearchAndVipFilter() {
        val result = CustomerDirectoryLogic.filterCustomers(sampleCustomers, "ana", vipOnly = true)
        assertTrue(result.isEmpty())
    }

    @Test
    fun salesForCustomerFiltersAndSortsNewestFirst() {
        val sales = listOf(
            Sale(id = "s1", customerId = "c1", folioNumber = "0001", createdAt = Timestamp(1000L, 0)),
            Sale(id = "s2", customerId = "c2", folioNumber = "0002", createdAt = Timestamp(2000L, 0)),
            Sale(id = "s3", customerId = "c1", folioNumber = "0003", createdAt = Timestamp(3000L, 0)),
            Sale(id = "s4", customerId = "c1", folioNumber = "0004", createdAt = null),
        )
        val result = CustomerDirectoryLogic.salesForCustomer(sales, "c1")
        assertEquals(listOf("s3", "s1", "s4"), result.map { it.id })
    }

    @Test
    fun salesForCustomerReturnsEmptyForBlankId() {
        val sales = listOf(Sale(id = "s1", customerId = ""))
        assertTrue(CustomerDirectoryLogic.salesForCustomer(sales, " ").isEmpty())
    }

    @Test
    fun validateCustomerNameChecksBlankAndMaxLength() {
        assertNotNull(CustomerDirectoryLogic.validateCustomerName(""))
        assertNotNull(CustomerDirectoryLogic.validateCustomerName("   "))
        assertNotNull(
            CustomerDirectoryLogic.validateCustomerName("A".repeat(CustomerDirectoryLogic.MAX_NAME_LENGTH + 1)),
        )
        assertNull(CustomerDirectoryLogic.validateCustomerName("María Rodríguez"))
    }

    @Test
    fun initialsForHandlesSingleMultipleAndBlankNames() {
        assertEquals("CM", CustomerDirectoryLogic.initialsFor("Carlos Méndez"))
        assertEquals("A", CustomerDirectoryLogic.initialsFor("Ana"))
        assertEquals("CL", CustomerDirectoryLogic.initialsFor("   "))
    }
}
