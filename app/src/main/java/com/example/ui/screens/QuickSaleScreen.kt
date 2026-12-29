package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CartItem
import com.example.data.model.Customer
import com.example.data.model.MemberPermissions
import com.example.data.model.Product
import com.example.data.model.ProductVariant
import com.example.data.model.Store
import com.example.ui.components.BicolorColorSwatch
import com.example.ui.components.BulletedDescriptionList
import com.example.ui.components.DualDiscountPriceBlock
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KobaltProductImage
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.OfferDiscountBadge
import com.example.ui.components.formatDualMoney
import com.example.ui.components.formatProductOfferBadge
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.DEFAULT_PRODUCT_CATEGORIES
import com.example.util.uniqueVariantColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickSaleScreen(
    store: Store,
    permissions: MemberPermissions,
    products: List<Product>,
    customers: List<Customer>,
    cartItems: List<CartItem>,
    selectedCustomer: Customer?,
    cartTotalUsd: Double,
    isBusy: Boolean,
    availableCategories: List<String> = DEFAULT_PRODUCT_CATEGORIES,
    isPhotoSyncPending: (String) -> Boolean = { false },
    photoSyncError: (String) -> String? = { null },
    onAddToCart: (Product, ProductVariant?) -> Unit,
    onUpdateCartQty: (String, Int) -> Unit,
    onRemoveCartItem: (String) -> Unit,
    onClearCart: () -> Unit,
    onSelectCustomer: (Customer?) -> Unit,
    onCreateCustomer: (String, String?, String?, String?, Boolean) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenReports: () -> Unit,
    onProceedToCheckout: () -> Unit,
    onManageCustomers: (() -> Unit)? = null,
) {
    val kobaltColors = LocalKobaltColors.current
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Todos") }
    var variantPickerProduct by remember { mutableStateOf<Product?>(null) }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var showCartDrawer by remember { mutableStateOf(false) }

    val categories = remember(availableCategories) { listOf("Todos", "En oferta") + availableCategories }
    LaunchedEffect(categories) {
        if (categories.none { it.equals(selectedCategory, ignoreCase = true) }) {
            selectedCategory = "Todos"
        }
    }
    val filteredProducts = remember(products, search, selectedCategory) {
        products.filter { p ->
            val matchesQuery = search.isBlank() ||
                p.name.contains(search, ignoreCase = true) ||
                p.sku.contains(search, ignoreCase = true) ||
                p.barcode.contains(search, ignoreCase = true)
            val matchesCat = when (selectedCategory) {
                "Todos" -> true
                "En oferta" -> p.hasActiveDiscount()
                else -> p.category.equals(selectedCategory, ignoreCase = true)
            }
            matchesQuery && matchesCat
        }
    }

    val totalUnitsInCart = cartItems.sumOf { it.quantity }

    Column(modifier = Modifier.fillMaxSize()) {
        KobaltTopBar(
            storeName = store.name,
            unreadNotifications = 0,
            onNotificationsClick = {},
            titleOverride = "Venta rápida",
            trailingAction = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenHistory,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("quick_sale_history_button"),
                    ) {
                        Icon(Icons.Default.History, contentDescription = "Historial de ventas")
                    }
                    if (permissions.canViewReports) {
                        IconButton(
                            onClick = onOpenReports,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("quick_sale_reports_button"),
                        ) {
                            Icon(Icons.Default.Assessment, contentDescription = "Reportes")
                        }
                    }
                    IconButton(
                        onClick = onOpenScanner,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("quick_sale_scan_button"),
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = "Escanear", tint = kobaltColors.cyanHighlight)
                    }
                }
            },
        )

        // Customer badge + Search
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = { showCustomerPicker = true },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, kobaltColors.cyanHighlight.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("quick_sale_customer_button"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Person, null, tint = kobaltColors.cyanHighlight, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Cliente: ${selectedCustomer?.name ?: "Consumidor final"}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "Cambiar",
                        style = MaterialTheme.typography.labelMedium,
                        color = kobaltColors.cyanHighlight,
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Buscar prenda, SKU o código…") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("quick_sale_search_input"),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(categories, key = { it }) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White,
                    ),
                )
            }
        }

        Box(modifier = Modifier.weight(1f)) {
            if (filteredProducts.isEmpty()) {
                Box(modifier = Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        icon = { Icon(Icons.Default.PointOfSale, null, tint = MaterialTheme.colorScheme.primary) },
                        title = "Catálogo vacío en esta vista",
                        subtitle = "Registra productos en Inventario o escanea un código para comenzar a vender.",
                        actionLabel = "Escanear código",
                        onAction = onOpenScanner,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 158.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filteredProducts, key = { it.id }) { product ->
                        val stock = product.computedTotalStock
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = stock > 0) {
                                    if (product.hasVariants && product.variants.isNotEmpty()) {
                                        variantPickerProduct = product
                                    } else {
                                        onAddToCart(product, null)
                                    }
                                }
                                .testTag("quick_sale_product_${product.id}"),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(92.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                ) {
                                    KobaltProductImage(
                                        photoUri = product.resolvedCoverPhotoUri(),
                                        contentDescription = product.name,
                                        modifier = Modifier.fillMaxSize(),
                                        cornerRadius = 12.dp,
                                        isSyncPending = isPhotoSyncPending(product.id),
                                        hasSyncError = photoSyncError(product.id) != null,
                                    )
                                    val offerBadge = formatProductOfferBadge(product, store)
                                    if (offerBadge != null) {
                                        OfferDiscountBadge(
                                            label = offerBadge,
                                            solid = true,
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(6.dp)
                                                .testTag("quick_sale_discount_badge_${product.id}"),
                                        )
                                    }
                                    Surface(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp),
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Black.copy(alpha = 0.7f),
                                    ) {
                                        Text(
                                            text = if (stock <= 0) "Agotado" else "$stock uds",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (stock <= 0) MaterialTheme.colorScheme.error else Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = product.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = product.sku,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (!product.description.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    BulletedDescriptionList(
                                        rawDescription = product.description,
                                        maxItems = 2,
                                        maxLinesPerItem = 1,
                                        textStyle = MaterialTheme.typography.labelSmall,
                                        bulletSize = 4.dp,
                                        bulletTopOffset = 5.dp,
                                        itemSpacing = 2.dp,
                                        modifier = Modifier.testTag("quick_sale_product_description_${product.id}"),
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    DualDiscountPriceBlock(
                                        originalUsd = product.basePriceExclTax,
                                        effectiveUsd = product.effectiveUnitPriceExclTax(),
                                        hasDiscount = product.hasActiveDiscount(),
                                        store = store,
                                        horizontalAlignment = Alignment.Start,
                                    )
                                    if (product.hasVariants && product.variants.isNotEmpty()) {
                                        val uniqueColors = remember(product.variants) {
                                            uniqueVariantColors(product.variants)
                                        }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.End),
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(start = 6.dp)
                                                .testTag("quick_sale_product_colors_${product.id}"),
                                        ) {
                                            uniqueColors.forEach { colorPreset ->
                                                BicolorColorSwatch(
                                                    primaryHex = colorPreset.primaryHex,
                                                    secondaryHex = colorPreset.secondaryHex,
                                                    size = 14.dp,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Sticky Bottom Cart Bar
        if (cartItems.isNotEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 8.dp,
                border = BorderStroke(1.dp, kobaltColors.cyanHighlight.copy(alpha = 0.35f)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showCartDrawer = true }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ShoppingCart, null, tint = kobaltColors.cyanHighlight)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "$totalUnitsInCart artículo(s) • Ver carrito",
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                text = "Total c/IVA: ${formatDualMoney(cartTotalUsd, store)}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = ManropeFontFamily,
                                    fontFeatureSettings = "tnum",
                                ),
                                color = kobaltColors.cyanHighlight,
                            )
                        }
                    }
                    Button(
                        onClick = onProceedToCheckout,
                        enabled = permissions.canProcessSales,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("quick_sale_checkout_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    ) {
                        Text("Cobrar")
                    }
                }
            }
        }
    }

    // Variant selector sheet
    val pickerProd = variantPickerProduct
    if (pickerProd != null) {
        ModalBottomSheet(
            onDismissRequest = { variantPickerProduct = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Selecciona talla y color",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily),
                )
                Text(
                    text = pickerProd.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                pickerProd.variants.forEach { variant ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = variant.stock > 0) {
                                onAddToCart(pickerProd, variant)
                                variantPickerProduct = null
                            },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BicolorColorSwatch(
                                primaryHex = variant.primaryColorHex,
                                secondaryHex = variant.secondaryColorHex,
                                size = 28.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Talla ${variant.size} • ${variant.colorName}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (variant.stock > 0) "${variant.stock} disponibles" else "Sin stock",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (variant.stock > 0) kobaltColors.success else MaterialTheme.colorScheme.error,
                                )
                            }
                            val origVariantUsd = variant.priceExclTaxOverride ?: pickerProd.basePriceExclTax
                            val effVariantUsd = pickerProd.effectiveUnitPriceExclTax(origVariantUsd)
                            val variantOfferBadge = formatProductOfferBadge(pickerProd, store, origVariantUsd)
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (variantOfferBadge != null) {
                                    OfferDiscountBadge(label = variantOfferBadge)
                                }
                                DualDiscountPriceBlock(
                                    originalUsd = origVariantUsd,
                                    effectiveUsd = effVariantUsd,
                                    hasDiscount = pickerProd.hasActiveDiscount(origVariantUsd),
                                    store = store,
                                    horizontalAlignment = Alignment.End,
                                    effectiveStyle = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = ManropeFontFamily,
                                        fontFeatureSettings = "tnum",
                                    ),
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    if (showCartDrawer) {
        ModalBottomSheet(
            onDismissRequest = { showCartDrawer = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Carrito (${cartItems.sumOf { it.quantity }} uds)",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = ManropeFontFamily),
                    )
                    TextButton(onClick = {
                        onClearCart()
                        showCartDrawer = false
                    }) {
                        Text("Vaciar", color = MaterialTheme.colorScheme.error)
                    }
                }

                LazyColumn(
                    modifier = Modifier.heightIn(max = 300.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(cartItems, key = { it.key }) { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = item.product.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier.weight(1f, fill = false),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        if (item.hasProductDiscount) {
                                            OfferDiscountBadge(label = "-${item.productDiscountPercent.roundToInt()}%")
                                        }
                                    }
                                    val sub = listOfNotNull(
                                        item.variant?.size?.takeIf { it.isNotBlank() },
                                        item.variant?.colorName?.takeIf { it.isNotBlank() },
                                    ).joinToString(" • ")
                                    if (sub.isNotBlank()) {
                                        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    DualDiscountPriceBlock(
                                        originalUsd = item.originalUnitPriceExclTax * item.quantity,
                                        effectiveUsd = item.unitPriceExclTax * item.quantity,
                                        hasDiscount = item.hasProductDiscount,
                                        store = store,
                                        horizontalAlignment = Alignment.Start,
                                        effectiveStyle = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = ManropeFontFamily,
                                            fontFeatureSettings = "tnum",
                                        ),
                                    )
                                }
                                IconButton(
                                    onClick = { onUpdateCartQty(item.key, -1) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Quitar uno")
                                }
                                Text(item.quantity.toString(), style = MaterialTheme.typography.titleSmall)
                                IconButton(
                                    onClick = { onUpdateCartQty(item.key, 1) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Agregar uno")
                                }
                                IconButton(
                                    onClick = { onRemoveCartItem(item.key) },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Eliminar línea", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        showCartDrawer = false
                        onProceedToCheckout()
                    },
                    enabled = permissions.canProcessSales && cartItems.isNotEmpty(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Continuar al cobro (${formatDualMoney(cartTotalUsd, store)})")
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    if (showCustomerPicker) {
        CustomerPickerSheet(
            store = store,
            customers = customers,
            selectedCustomer = selectedCustomer,
            isBusy = isBusy,
            onDismiss = { showCustomerPicker = false },
            onSelectCustomer = onSelectCustomer,
            onCreateCustomer = { name, phone, email, taxId, vip ->
                onCreateCustomer(name, phone, email, taxId, vip)
                showCustomerPicker = false
            },
            onManageCustomers = onManageCustomers,
        )
    }
}
