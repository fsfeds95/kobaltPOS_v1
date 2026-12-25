package com.example.util

import com.example.data.model.Product
import com.example.data.model.ProductVariant
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class VariantColorPreset(
    val name: String,
    val primaryHex: String,
    val secondaryHex: String? = null,
) {
    val isBicolor: Boolean
        get() = !secondaryHex.isNullOrBlank()
}

data class SwatchPaletteItem(
    val label: String,
    val hex: String,
)

val DEFAULT_SIZE_PRESETS = listOf(
    "Única",
    "Ajustable",
    "XS",
    "S",
    "M",
    "L",
    "XL",
    "XXL",
    "S/M",
    "L/XL",
)

val DEFAULT_COLOR_PRESETS = listOf(
    VariantColorPreset("Negro", "#121319"),
    VariantColorPreset("Blanco", "#F8FAFC"),
    VariantColorPreset("Azul Cobalto", "#003B95"),
    VariantColorPreset("Gris Heather", "#64748B"),
    VariantColorPreset("Negro / Rojo", "#121319", "#DC2626"),
    VariantColorPreset("Azul / Blanco", "#003B95", "#F8FAFC"),
    VariantColorPreset("Cobalto / Cian", "#003B95", "#00E5FF"),
    VariantColorPreset("Verde / Crema", "#15803D", "#FEF3C7"),
)

val VARIANT_COLOR_PALETTE = listOf(
    SwatchPaletteItem("Negro", "#121319"),
    SwatchPaletteItem("Blanco", "#F8FAFC"),
    SwatchPaletteItem("Gris", "#64748B"),
    SwatchPaletteItem("Cobalto", "#003B95"),
    SwatchPaletteItem("Marino", "#1E3A8A"),
    SwatchPaletteItem("Cian", "#00E5FF"),
    SwatchPaletteItem("Celeste", "#38BDF8"),
    SwatchPaletteItem("Rojo", "#DC2626"),
    SwatchPaletteItem("Vino", "#7F1D1D"),
    SwatchPaletteItem("Verde", "#15803D"),
    SwatchPaletteItem("Oliva", "#4D7C0F"),
    SwatchPaletteItem("Amarillo", "#EAB308"),
    SwatchPaletteItem("Dorado", "#D97706"),
    SwatchPaletteItem("Naranja", "#EA580C"),
    SwatchPaletteItem("Morado", "#7E22CE"),
    SwatchPaletteItem("Rosa", "#EC4899"),
    SwatchPaletteItem("Crema", "#FEF3C7"),
    SwatchPaletteItem("Café", "#78350F"),
)

const val MAX_VARIANT_SIZE_LENGTH = 32
const val MAX_VARIANT_COLOR_NAME_LENGTH = 40

private val HEX_COLOR_REGEX = Regex("""^#?[0-9A-Fa-f]{6}$""")

fun sanitizeSizeName(raw: String): String {
    return raw
        .trim()
        .replace(Regex("""\s+"""), " ")
        .take(MAX_VARIANT_SIZE_LENGTH)
        .trim()
}

fun sanitizeColorName(raw: String): String {
    return raw
        .trim()
        .replace(Regex("""\s+"""), " ")
        .take(MAX_VARIANT_COLOR_NAME_LENGTH)
        .trim()
}

fun isValidHexColor(raw: String): Boolean {
    return HEX_COLOR_REGEX.matches(raw.trim())
}

fun normalizeHexColor(raw: String, fallback: String = "#121319"): String {
    val trimmed = raw.trim()
    if (!HEX_COLOR_REGEX.matches(trimmed)) return fallback
    val digits = trimmed.removePrefix("#").uppercase()
    return "#$digits"
}

fun buildAutoColorName(
    primaryHex: String,
    secondaryHex: String?,
): String {
    val pNorm = normalizeHexColor(primaryHex)
    val pLabel = VARIANT_COLOR_PALETTE.firstOrNull { it.hex.equals(pNorm, ignoreCase = true) }?.label ?: pNorm
    if (secondaryHex.isNullOrBlank()) return pLabel
    val sNorm = normalizeHexColor(secondaryHex)
    val sLabel = VARIANT_COLOR_PALETTE.firstOrNull { it.hex.equals(sNorm, ignoreCase = true) }?.label ?: sNorm
    return sanitizeColorName("$pLabel / $sLabel")
}

private fun VariantColorPreset.dedupeKey(): String {
    val p = normalizeHexColor(primaryHex)
    val s = secondaryHex?.takeIf { it.isNotBlank() }?.let { normalizeHexColor(it) } ?: ""
    return "${sanitizeColorName(name).lowercase()}|$p|$s"
}

fun mergeVariantSizes(
    customSizes: List<String>,
    products: List<Product>,
): List<String> {
    val result = mutableListOf<String>()
    val seenLower = HashSet<String>()

    fun addIfValid(candidate: String) {
        val clean = sanitizeSizeName(candidate)
        if (clean.isBlank()) return
        if (seenLower.add(clean.lowercase())) {
            result.add(clean)
        }
    }

    DEFAULT_SIZE_PRESETS.forEach(::addIfValid)
    customSizes.forEach(::addIfValid)
    products.forEach { product ->
        product.variants.forEach { variant -> addIfValid(variant.size) }
    }
    return result
}

fun mergeVariantColors(
    customColors: List<VariantColorPreset>,
    products: List<Product>,
): List<VariantColorPreset> {
    val result = mutableListOf<VariantColorPreset>()
    val seenKeys = HashSet<String>()

    fun addIfValid(candidate: VariantColorPreset) {
        val cleanName = sanitizeColorName(candidate.name)
        if (cleanName.isBlank()) return
        val normalized = VariantColorPreset(
            name = cleanName,
            primaryHex = normalizeHexColor(candidate.primaryHex),
            secondaryHex = candidate.secondaryHex?.takeIf { it.isNotBlank() }?.let { normalizeHexColor(it) },
        )
        if (seenKeys.add(normalized.dedupeKey())) {
            result.add(normalized)
        }
    }

    DEFAULT_COLOR_PRESETS.forEach(::addIfValid)
    customColors.forEach(::addIfValid)
    products.forEach { product ->
        product.variants.forEach { variant ->
            addIfValid(
                VariantColorPreset(
                    name = variant.colorName,
                    primaryHex = variant.primaryColorHex,
                    secondaryHex = variant.secondaryColorHex,
                )
            )
        }
    }
    return result
}

fun uniqueVariantColors(variants: List<ProductVariant>): List<VariantColorPreset> {
    val result = mutableListOf<VariantColorPreset>()
    val seenColorKeys = HashSet<String>()
    variants.forEach { variant ->
        val pNorm = normalizeHexColor(variant.primaryColorHex)
        val sNorm = variant.secondaryColorHex?.takeIf { it.isNotBlank() }?.let { normalizeHexColor(it) }
        val visualKey = "$pNorm|${sNorm ?: ""}"
        if (seenColorKeys.add(visualKey)) {
            result.add(
                VariantColorPreset(
                    name = sanitizeColorName(variant.colorName).ifBlank { buildAutoColorName(pNorm, sNorm) },
                    primaryHex = pNorm,
                    secondaryHex = sNorm,
                )
            )
        }
    }
    return result
}

fun encodeSizesJson(sizes: List<String>): String {
    val sanitized = sizes
        .map(::sanitizeSizeName)
        .filter { it.isNotBlank() }
        .distinctBy { it.lowercase() }
    return Json.encodeToString(sanitized)
}

fun decodeSizesJson(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        Json.decodeFromString<List<String>>(raw)
            .map(::sanitizeSizeName)
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }.getOrDefault(emptyList())
}

fun encodeColorsJson(colors: List<VariantColorPreset>): String {
    val sanitized = colors.mapNotNull { c ->
        val cleanName = sanitizeColorName(c.name)
        if (cleanName.isBlank()) null
        else VariantColorPreset(
            name = cleanName,
            primaryHex = normalizeHexColor(c.primaryHex),
            secondaryHex = c.secondaryHex?.takeIf { it.isNotBlank() }?.let { normalizeHexColor(it) },
        )
    }.distinctBy { it.dedupeKey() }
    return Json.encodeToString(sanitized)
}

fun decodeColorsJson(raw: String?): List<VariantColorPreset> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        Json.decodeFromString<List<VariantColorPreset>>(raw).mapNotNull { c ->
            val cleanName = sanitizeColorName(c.name)
            if (cleanName.isBlank()) null
            else VariantColorPreset(
                name = cleanName,
                primaryHex = normalizeHexColor(c.primaryHex),
                secondaryHex = c.secondaryHex?.takeIf { it.isNotBlank() }?.let { normalizeHexColor(it) },
            )
        }.distinctBy { it.dedupeKey() }
    }.getOrDefault(emptyList())
}
