package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalKobaltColors
import com.example.util.MAX_VARIANT_COLOR_NAME_LENGTH
import com.example.util.MAX_VARIANT_SIZE_LENGTH
import com.example.util.SwatchPaletteItem
import com.example.util.VARIANT_COLOR_PALETTE
import com.example.util.VariantColorPreset
import com.example.util.buildAutoColorName
import com.example.util.isValidHexColor
import com.example.util.normalizeHexColor
import com.example.util.sanitizeColorName
import com.example.util.sanitizeSizeName

@Composable
fun CustomSizeDialog(
    existingSizes: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var sizeInput by remember { mutableStateOf("") }
    val cleanCandidate = sanitizeSizeName(sizeInput)
    val matchingExisting = existingSizes.firstOrNull { it.equals(cleanCandidate, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("Nueva talla") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Agrega una talla personalizada para tus prendas, gorras o calzado.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = sizeInput,
                    onValueChange = { if (it.length <= MAX_VARIANT_SIZE_LENGTH) sizeInput = it },
                    label = { Text("Talla personalizada") },
                    placeholder = { Text("Ej. 38, 7 1/4, Infantil 10, 3XL") },
                    singleLine = true,
                    supportingText = if (matchingExisting != null) {
                        { Text("Ya existe como \"$matchingExisting\"; se seleccionará al confirmar.") }
                    } else null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_size_input"),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val resolved = matchingExisting ?: cleanCandidate
                    onConfirm(resolved)
                },
                enabled = cleanCandidate.isNotBlank(),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("custom_size_confirm_button"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text(if (matchingExisting != null) "Seleccionar" else "Agregar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("custom_size_cancel_button"),
            ) {
                Text("Cancelar")
            }
        },
    )
}

@Composable
fun CustomColorDialog(
    onDismiss: () -> Unit,
    onConfirm: (VariantColorPreset) -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current

    var isBicolor by remember { mutableStateOf(false) }
    var primaryHexInput by remember { mutableStateOf("#003B95") }
    var secondaryHexInput by remember { mutableStateOf("#00E5FF") }
    var hasCustomName by remember { mutableStateOf(false) }
    var colorNameInput by remember { mutableStateOf(buildAutoColorName("#003B95", null)) }

    val primaryValid = isValidHexColor(primaryHexInput)
    val secondaryValid = !isBicolor || isValidHexColor(secondaryHexInput)
    val effectivePrimaryHex = normalizeHexColor(primaryHexInput, "#003B95")
    val effectiveSecondaryHex = if (isBicolor) normalizeHexColor(secondaryHexInput, "#00E5FF") else null
    val autoSuggestedName = buildAutoColorName(effectivePrimaryHex, effectiveSecondaryHex)
    val resolvedName = sanitizeColorName(colorNameInput).ifBlank { autoSuggestedName }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = { Text("Color personalizado") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Live preview card
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, kobaltColors.subtleBorder),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BicolorColorSwatch(
                            primaryHex = effectivePrimaryHex,
                            secondaryHex = effectiveSecondaryHex,
                            size = 42.dp,
                            selected = true,
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = resolvedName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = if (isBicolor) {
                                    "Bicolor • $effectivePrimaryHex / $effectiveSecondaryHex"
                                } else {
                                    "Un solo color • $effectivePrimaryHex"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Single color vs Bicolor toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = !isBicolor,
                        onClick = {
                            isBicolor = false
                            if (!hasCustomName) {
                                colorNameInput = buildAutoColorName(effectivePrimaryHex, null)
                            }
                        },
                        label = { Text("Un solo color") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_color_mode_single"),
                    )
                    FilterChip(
                        selected = isBicolor,
                        onClick = {
                            isBicolor = true
                            val sec = normalizeHexColor(secondaryHexInput, "#00E5FF")
                            if (!hasCustomName) {
                                colorNameInput = buildAutoColorName(effectivePrimaryHex, sec)
                            }
                        },
                        label = { Text("Bicolor") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_color_mode_bicolor"),
                    )
                }

                OutlinedTextField(
                    value = colorNameInput,
                    onValueChange = {
                        if (it.length <= MAX_VARIANT_COLOR_NAME_LENGTH) {
                            hasCustomName = it.isNotBlank()
                            colorNameInput = it
                        }
                    },
                    label = { Text("Nombre del color") },
                    placeholder = { Text(autoSuggestedName) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_color_name_input"),
                )

                Text(
                    text = if (isBicolor) "Color principal" else "Selecciona el color",
                    style = MaterialTheme.typography.labelLarge,
                )
                ColorPaletteGrid(
                    palette = VARIANT_COLOR_PALETTE,
                    selectedHex = effectivePrimaryHex,
                    onSelect = { item ->
                        primaryHexInput = item.hex
                        if (!hasCustomName) {
                            colorNameInput = buildAutoColorName(item.hex, effectiveSecondaryHex)
                        }
                    },
                    tagPrefix = "primary_palette",
                )

                OutlinedTextField(
                    value = primaryHexInput,
                    onValueChange = { raw ->
                        if (raw.length <= 7) {
                            primaryHexInput = raw.uppercase()
                            if (isValidHexColor(raw) && !hasCustomName) {
                                colorNameInput = buildAutoColorName(normalizeHexColor(raw), effectiveSecondaryHex)
                            }
                        }
                    },
                    label = { Text(if (isBicolor) "Código HEX principal (opcional)" else "Código HEX (opcional)") },
                    placeholder = { Text("#003B95") },
                    singleLine = true,
                    isError = primaryHexInput.isNotBlank() && !primaryValid,
                    supportingText = if (primaryHexInput.isNotBlank() && !primaryValid) {
                        { Text("Usa formato #RRGGBB (ej. #003B95)") }
                    } else null,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_color_primary_hex_input"),
                )

                AnimatedVisibility(visible = isBicolor) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Color secundario",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        ColorPaletteGrid(
                            palette = VARIANT_COLOR_PALETTE,
                            selectedHex = effectiveSecondaryHex ?: "#00E5FF",
                            onSelect = { item ->
                                secondaryHexInput = item.hex
                                if (!hasCustomName) {
                                    colorNameInput = buildAutoColorName(effectivePrimaryHex, item.hex)
                                }
                            },
                            tagPrefix = "secondary_palette",
                        )
                        OutlinedTextField(
                            value = secondaryHexInput,
                            onValueChange = { raw ->
                                if (raw.length <= 7) {
                                    secondaryHexInput = raw.uppercase()
                                    if (isValidHexColor(raw) && !hasCustomName) {
                                        colorNameInput = buildAutoColorName(effectivePrimaryHex, normalizeHexColor(raw))
                                    }
                                }
                            },
                            label = { Text("Código HEX secundario (opcional)") },
                            placeholder = { Text("#00E5FF") },
                            singleLine = true,
                            isError = secondaryHexInput.isNotBlank() && !secondaryValid,
                            supportingText = if (secondaryHexInput.isNotBlank() && !secondaryValid) {
                                { Text("Usa formato #RRGGBB (ej. #00E5FF)") }
                            } else null,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_color_secondary_hex_input"),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        VariantColorPreset(
                            name = resolvedName,
                            primaryHex = effectivePrimaryHex,
                            secondaryHex = effectiveSecondaryHex,
                        )
                    )
                },
                enabled = resolvedName.isNotBlank() && primaryValid && secondaryValid,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("custom_color_confirm_button"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Agregar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("custom_color_cancel_button"),
            ) {
                Text("Cancelar")
            }
        },
    )
}

@Composable
private fun ColorPaletteGrid(
    palette: List<SwatchPaletteItem>,
    selectedHex: String,
    onSelect: (SwatchPaletteItem) -> Unit,
    tagPrefix: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        palette.chunked(6).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                rowItems.forEach { item ->
                    val selected = item.hex.equals(selectedHex, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .minimumInteractiveComponentSize()
                            .clickable { onSelect(item) }
                            .testTag("${tagPrefix}_${item.hex.removePrefix("#").lowercase()}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        BicolorColorSwatch(
                            primaryHex = item.hex,
                            secondaryHex = null,
                            size = 30.dp,
                            selected = selected,
                        )
                    }
                }
            }
        }
    }
}
