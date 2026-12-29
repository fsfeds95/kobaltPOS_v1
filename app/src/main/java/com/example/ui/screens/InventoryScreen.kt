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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.data.model.MemberPermissions
import com.example.data.model.Product
import com.example.data.model.Store
import com.example.ui.components.BicolorColorSwatch
import com.example.ui.components.BulletedDescriptionList
import com.example.ui.components.DualDiscountPriceBlock
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KobaltProductImage
import com.example.ui.components.KobaltTopBar
import com.example.ui.components.OfferDiscountBadge
import com.example.ui.components.formatProductOfferBadge
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.theme.ManropeFontFamily
import com.example.util.DEFAULT_PRODUCT_CATEGORIES
import com.example.util.uniqueVariantColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InventoryScreen(
    store: Store,
    permissions: MemberPermissions,
    products: List<Product>,
    unreadNotifications: Int,
    availableCategories: List<String> = DEFAULT_PRODUCT_CATEGORIES,
    isPhotoSyncPending: (String) -> Boolean = { false },
    photoSyncError: (String) -> String? = { null },
    onNavigateNotifications: () -> Unit,
    onNavigateNewProduct: () -> Unit,
    onNavigateScanner: () -> Unit,
    onSelectProduct: (Product) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Todos") }
    var isGridView by remember { mutableStateOf(false) }

    val categories = remember(availableCategories) {
        listOf("Todos", "En oferta", "Stock bajo") + availableCategories
    }

    LaunchedEffect(categories) {
        if (categories.none { it.equals(selectedCategory, ignoreCase = true) }) {
            selectedCategory = "Todos"
        }
    }

    val filtered = remember(products, query, selectedCategory) {
        products.filter { p ->
            val matchesQuery = query.isBlank() ||
                p.name.contains(query, ignoreCase = true) ||
                p.sku.contains(query, ignoreCase = true) ||
                p.barcode.contains(query, ignoreCase = true)
            val matchesCat = when (selectedCategory) {
                "Todos" -> true
                "En oferta" -> p.hasActiveDiscount()
                "Stock bajo" -> p.computedTotalStock <= p.lowStockThreshold
                else -> p.category.equals(selectedCategory, ignoreCase = true)
            }
            matchesQuery && matchesCat
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            KobaltTopBar(
                storeName = store.name,
                unreadNotifications = unreadNotifications,
                onNotificationsClick = onNavigateNotifications,
                titleOverride = "Inventario",
                trailingAction = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { isGridView = !isGridView },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("inventory_view_toggle_button"),
                        ) {
                            Icon(
                                imageVector = if (isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                                contentDescription = if (isGridView) "Vista de lista" else "Vista de cuadrícula",
                            )
                        }
                        IconButton(
                            onClick = onNavigateScanner,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("inventory_scan_button"),
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = "Escanear producto")
                        }
                    }
                },
            )

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Buscar por nombre, SKU o código…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("inventory_search_input"),
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(categories, key = { it }) { category ->
                    val isSelected = selectedCategory == category
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedCategory = category },
                        label = { Text(category) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                        ),
                    )
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    EmptyStateCard(
                        icon = { Icon(Icons.Default.Inventory2, null, tint = MaterialTheme.colorScheme.primary) },
                        title = "No hay productos en esta vista",
                        subtitle = "Escanea un código de barras o agrega un nuevo artículo al catálogo.",
                        actionLabel = if (permissions.canCreateProducts) "Nuevo producto" else null,
                        onAction = if (permissions.canCreateProducts) onNavigateNewProduct else null,
                    )
                }
            } else if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 156.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("inventory_grid"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    gridItems(filtered, key = { it.id }) { product ->
                        InventoryGridCard(
                            product = product,
                            store = store,
                            isSyncPending = isPhotoSyncPending(product.id),
                            hasSyncError = photoSyncError(product.id) != null,
                            onClick = { onSelectProduct(product) },
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("inventory_list"),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(filtered, key = { it.id }) { product ->
                        val stock = product.computedTotalStock
                        val (stockColor, stockLabel) = when {
                            stock <= 0 -> MaterialTheme.colorScheme.error to "Agotado"
                            stock <= product.lowStockThreshold -> kobaltColors.warning to "Stock bajo ($stock)"
                            else -> kobaltColors.success to "$stock uds"
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectProduct(product) }
                                .testTag("inventory_item_${product.id}"),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                KobaltProductImage(
                                    photoUri = product.resolvedCoverPhotoUri(),
                                    contentDescription = product.name,
                                    modifier = Modifier.size(64.dp),
                                    cornerRadius = 14.dp,
                                    isSyncPending = isPhotoSyncPending(product.id),
                                    hasSyncError = photoSyncError(product.id) != null,
                                )

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = product.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "SKU: ${product.sku} • ${product.category}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (!product.description.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        BulletedDescriptionList(
                                            rawDescription = product.description,
                                            maxItems = 2,
                                            maxLinesPerItem = 1,
                                            textStyle = MaterialTheme.typography.bodySmall,
                                            bulletSize = 5.dp,
                                            bulletTopOffset = 6.dp,
                                            itemSpacing = 2.dp,
                                            modifier = Modifier.testTag("inventory_item_description_${product.id}"),
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = stockColor.copy(alpha = 0.16f),
                                        ) {
                                            Text(
                                                text = stockLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = stockColor,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                        if (product.hasVariants && product.variants.isNotEmpty()) {
                                            val uniqueColors = remember(product.variants) {
                                                uniqueVariantColors(product.variants)
                                            }
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier
                                                    .weight(1f, fill = false)
                                                    .testTag("inventory_item_colors_${product.id}"),
                                            ) {
                                                uniqueColors.forEach { colorPreset ->
                                                    BicolorColorSwatch(
                                                        primaryHex = colorPreset.primaryHex,
                                                        secondaryHex = colorPreset.secondaryHex,
                                                        size = 16.dp,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                val offerBadge = formatProductOfferBadge(product, store)
                                val hasOffer = product.hasActiveDiscount()
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    if (offerBadge != null) {
                                        OfferDiscountBadge(
                                            label = offerBadge,
                                            modifier = Modifier.testTag("inventory_item_discount_badge_${product.id}"),
                                        )
                                    }
                                    DualDiscountPriceBlock(
                                        originalUsd = product.basePriceExclTax,
                                        effectiveUsd = product.effectiveUnitPriceExclTax(),
                                        hasDiscount = hasOffer,
                                        store = store,
                                        horizontalAlignment = Alignment.End,
                                    )
                                    Text(
                                        text = if (product.taxExempt) "Exento" else "+IVA ${store.taxRatePercent.toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (permissions.canCreateProducts) {
            FloatingActionButton(
                onClick = onNavigateNewProduct,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("inventory_add_product_fab"),
            ) {
                Icon(Icons.Default.Add, contentDescription = "Nuevo producto")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InventoryGridCard(
    product: Product,
    store: Store,
    isSyncPending: Boolean,
    hasSyncError: Boolean,
    onClick: () -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current
    val stock = product.computedTotalStock
    val (stockColor, stockLabel) = when {
        stock <= 0 -> MaterialTheme.colorScheme.error to "Agotado"
        stock <= product.lowStockThreshold -> kobaltColors.warning to "Bajo ($stock)"
        else -> kobaltColors.success to "$stock uds"
    }
    val offerBadge = formatProductOfferBadge(product, store)
    val mediaCount = product.resolvedPhotoUris().size + product.resolvedVideos().size
    val uniqueColors = remember(product.variants) {
        if (product.hasVariants) uniqueVariantColors(product.variants) else emptyList()
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("inventory_grid_item_${product.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, kobaltColors.subtleBorder),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            ) {
                KobaltProductImage(
                    photoUri = product.resolvedCoverPhotoUri(),
                    contentDescription = product.name,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 16.dp,
                    placeholderIconSize = 36.dp,
                    isSyncPending = isSyncPending,
                    hasSyncError = hasSyncError,
                )
                if (offerBadge != null) {
                    OfferDiscountBadge(
                        label = offerBadge,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .testTag("inventory_grid_discount_badge_${product.id}"),
                    )
                }
                if (mediaCount > 1) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = "Galería",
                                tint = Color.White,
                                modifier = Modifier.size(11.dp),
                            )
                            Text(
                                text = mediaCount.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                        }
                    }
                }
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.68f),
                ) {
                    Text(
                        text = stockLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = stockColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = ManropeFontFamily),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = product.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (uniqueColors.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.testTag("inventory_grid_colors_${product.id}"),
                    ) {
                        uniqueColors.take(6).forEach { colorPreset ->
                            BicolorColorSwatch(
                                primaryHex = colorPreset.primaryHex,
                                secondaryHex = colorPreset.secondaryHex,
                                size = 14.dp,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                DualDiscountPriceBlock(
                    originalUsd = product.basePriceExclTax,
                    effectiveUsd = product.effectiveUnitPriceExclTax(),
                    hasDiscount = product.hasActiveDiscount(),
                    store = store,
                    horizontalAlignment = Alignment.Start,
                )
            }
        }
    }
}

