package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.Customer
import com.example.data.model.Sale
import com.example.data.model.Store
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.formatDualMoney
import com.example.ui.theme.LocalKobaltColors

object CustomerDirectoryLogic {
    const val MAX_NAME_LENGTH = 120
    const val MAX_PHONE_LENGTH = 40
    const val MAX_EMAIL_LENGTH = 200
    const val MAX_TAX_ID_LENGTH = 40
    const val MAX_ADDRESS_LENGTH = 300
    const val MAX_NOTES_LENGTH = 1000

    fun filterCustomers(
        customers: List<Customer>,
        query: String,
        vipOnly: Boolean,
    ): List<Customer> {
        val trimmed = query.trim()
        return customers
            .asSequence()
            .filter { !vipOnly || it.vip }
            .filter { cust ->
                trimmed.isEmpty() ||
                    cust.name.contains(trimmed, ignoreCase = true) ||
                    (cust.phone?.contains(trimmed, ignoreCase = true) == true) ||
                    (cust.email?.contains(trimmed, ignoreCase = true) == true) ||
                    (cust.taxId?.contains(trimmed, ignoreCase = true) == true) ||
                    (cust.address?.contains(trimmed, ignoreCase = true) == true)
            }
            .sortedBy { it.name.lowercase() }
            .toList()
    }

    fun salesForCustomer(
        sales: List<Sale>,
        customerId: String,
    ): List<Sale> {
        if (customerId.isBlank()) return emptyList()
        return sales
            .filter { it.customerId == customerId }
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    fun validateCustomerName(raw: String): String? {
        val trimmed = raw.trim()
        return when {
            trimmed.isBlank() -> "El nombre del cliente es obligatorio"
            trimmed.length > MAX_NAME_LENGTH -> "El nombre no puede superar $MAX_NAME_LENGTH caracteres"
            else -> null
        }
    }

    fun initialsFor(name: String): String =
        name.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "CL" }
}

@Composable
fun CustomersScreen(
    store: Store,
    customers: List<Customer>,
    sales: List<Sale>,
    unreadNotifications: Int,
    isBusy: Boolean,
    onBack: () -> Unit,
    onNavigateNotifications: () -> Unit,
    onCreateCustomer: (
        name: String,
        phone: String?,
        email: String?,
        taxId: String?,
        address: String?,
        notes: String?,
        vip: Boolean,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) -> Unit,
    onUpdateCustomer: (
        customerId: String,
        name: String,
        phone: String?,
        email: String?,
        taxId: String?,
        address: String?,
        notes: String?,
        vip: Boolean,
        onError: (String) -> Unit,
        onSuccess: () -> Unit,
    ) -> Unit,
    onDeleteCustomer: (
        customer: Customer,
        onSuccess: () -> Unit,
    ) -> Unit,
    onOpenReceipt: (saleId: String) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current

    var searchQuery by remember { mutableStateOf("") }
    var vipOnly by remember { mutableStateOf(false) }

    var selectedCustomerId by remember { mutableStateOf<String?>(null) }
    var showFormSheet by remember { mutableStateOf(false) }
    var editingCustomer by remember { mutableStateOf<Customer?>(null) }
    var formError by remember { mutableStateOf<String?>(null) }
    var customerPendingDelete by remember { mutableStateOf<Customer?>(null) }

    val vipCount = remember(customers) { customers.count { it.vip } }
    val filteredCustomers = remember(customers, searchQuery, vipOnly) {
        CustomerDirectoryLogic.filterCustomers(customers, searchQuery, vipOnly)
    }
    val selectedCustomer = remember(customers, selectedCustomerId) {
        selectedCustomerId?.let { id -> customers.firstOrNull { it.id == id } }
    }
    val selectedCustomerSales = remember(sales, selectedCustomer?.id) {
        selectedCustomer?.let { CustomerDirectoryLogic.salesForCustomer(sales, it.id) }.orEmpty()
    }

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingCustomer = null
                    formError = null
                    showFormSheet = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
                modifier = Modifier.testTag("customers_add_fab"),
            ) {
                Icon(
                    imageVector = Icons.Default.PersonAdd,
                    contentDescription = "Agregar cliente",
                )
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            KobaltTopBar(
                storeName = store.name,
                unreadNotifications = unreadNotifications,
                onNotificationsClick = onNavigateNotifications,
                titleOverride = "Clientes",
                onBackClick = onBack,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Buscar por nombre, teléfono, correo o ID…") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("customers_search_clear"),
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customers_search_input"),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = !vipOnly,
                        onClick = { vipOnly = false },
                        label = { Text("Todos (${customers.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                            selectedLabelColor = kobaltColors.cyanHighlight,
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("customers_filter_all"),
                    )
                    FilterChip(
                        selected = vipOnly,
                        onClick = { vipOnly = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text("VIP ($vipCount)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = kobaltColors.cyanHighlight.copy(alpha = 0.2f),
                            selectedLabelColor = kobaltColors.cyanHighlight,
                            selectedLeadingIconColor = kobaltColors.cyanHighlight,
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("customers_filter_vip"),
                    )
                }
            }

            if (filteredCustomers.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 24.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val emptyTitle = when {
                        customers.isEmpty() -> "Aún no hay clientes registrados"
                        vipOnly && vipCount == 0 -> "Aún no tienes clientes VIP"
                        else -> "Sin resultados para la búsqueda"
                    }
                    val emptySubtitle = when {
                        customers.isEmpty() -> "Agrega clientes para llevar su información, notas e historial de compras."
                        vipOnly && vipCount == 0 -> "Marca un cliente como VIP desde su ficha para encontrarlo rápido."
                        else -> "Prueba con otro nombre, teléfono, correo o documento."
                    }
                    EmptyStateCard(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.People,
                                contentDescription = null,
                                tint = kobaltColors.cyanHighlight,
                                modifier = Modifier.size(32.dp),
                            )
                        },
                        title = emptyTitle,
                        subtitle = emptySubtitle,
                        actionLabel = if (customers.isEmpty()) "Agregar cliente" else null,
                        onAction = if (customers.isEmpty()) {
                            {
                                editingCustomer = null
                                formError = null
                                showFormSheet = true
                            }
                        } else {
                            null
                        },
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 96.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filteredCustomers, key = { it.id }) { customer ->
                        CustomerListCard(
                            customer = customer,
                            store = store,
                            onClick = { selectedCustomerId = customer.id },
                        )
                    }
                }
            }
        }
    }

    if (selectedCustomer != null && !showFormSheet) {
        CustomerDetailSheet(
            customer = selectedCustomer,
            sales = selectedCustomerSales,
            store = store,
            onDismiss = { selectedCustomerId = null },
            onEdit = {
                editingCustomer = selectedCustomer
                formError = null
                showFormSheet = true
            },
            onDelete = { customerPendingDelete = selectedCustomer },
            onOpenReceipt = { saleId ->
                selectedCustomerId = null
                onOpenReceipt(saleId)
            },
        )
    }

    if (showFormSheet) {
        CustomerFormSheet(
            initialCustomer = editingCustomer,
            isBusy = isBusy,
            errorMessage = formError,
            onDismiss = {
                if (!isBusy) {
                    showFormSheet = false
                    formError = null
                }
            },
            onSave = { name, phone, email, taxId, address, notes, vip ->
                val validationError = CustomerDirectoryLogic.validateCustomerName(name)
                if (validationError != null) {
                    formError = validationError
                    return@CustomerFormSheet
                }
                formError = null
                val target = editingCustomer
                if (target == null) {
                    onCreateCustomer(
                        name,
                        phone,
                        email,
                        taxId,
                        address,
                        notes,
                        vip,
                        { err -> formError = err },
                        {
                            showFormSheet = false
                            formError = null
                        },
                    )
                } else {
                    onUpdateCustomer(
                        target.id,
                        name,
                        phone,
                        email,
                        taxId,
                        address,
                        notes,
                        vip,
                        { err -> formError = err },
                        {
                            showFormSheet = false
                            formError = null
                        },
                    )
                }
            },
        )
    }

    val pendingDelete = customerPendingDelete
    if (pendingDelete != null) {
        AlertDialog(
            onDismissRequest = { if (!isBusy) customerPendingDelete = null },
            title = { Text("Eliminar cliente") },
            text = {
                Text(
                    "Se eliminará la ficha de ${pendingDelete.name}. Los recibos y ventas históricas se conservarán sin cambios."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCustomer(pendingDelete) {
                            customerPendingDelete = null
                            if (selectedCustomerId == pendingDelete.id) {
                                selectedCustomerId = null
                            }
                        }
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("customer_delete_confirm_button"),
                ) {
                    Text(if (isBusy) "Eliminando…" else "Eliminar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { customerPendingDelete = null },
                    enabled = !isBusy,
                    modifier = Modifier.testTag("customer_delete_cancel_button"),
                ) {
                    Text("Cancelar")
                }
            },
        )
    }
}

@Composable
private fun CustomerListCard(
    customer: Customer,
    store: Store,
    onClick: () -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    val initials = remember(customer.name) { CustomerDirectoryLogic.initialsFor(customer.name) }
    val subtitle = remember(customer.phone, customer.taxId, customer.email) {
        listOfNotNull(
            customer.phone?.takeIf { it.isNotBlank() },
            customer.taxId?.takeIf { it.isNotBlank() },
            customer.email?.takeIf { it.isNotBlank() },
        ).joinToString(" • ").ifBlank { "Sin datos de contacto" }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("customer_card_${customer.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            1.dp,
            if (customer.vip) kobaltColors.cyanHighlight.copy(alpha = 0.45f) else kobaltColors.subtleBorder,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                color = if (customer.vip) {
                    kobaltColors.cyanHighlight.copy(alpha = 0.2f)
                } else {
                    MaterialTheme.colorScheme.primary
                },
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (customer.vip) kobaltColors.cyanHighlight else Color.White,
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = customer.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (customer.vip) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = kobaltColors.cyanHighlight.copy(alpha = 0.2f),
                        ) {
                            Text(
                                text = "VIP",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = kobaltColors.cyanHighlight,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${customer.purchasesCount} compras • ${formatDualMoney(customer.totalSpent, store)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = kobaltColors.cyanHighlight,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Ver detalle de ${customer.name}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
