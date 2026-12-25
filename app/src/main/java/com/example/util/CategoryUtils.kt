package com.example.util

import com.example.data.model.Product
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val DEFAULT_PRODUCT_CATEGORIES = listOf(
    "Gorras",
    "Franelas",
    "Sudaderas",
    "Chaquetas",
    "Accesorios",
)

const val MAX_CATEGORY_LENGTH = 64

private val RESERVED_FILTER_LABELS = setOf("todos", "stock bajo")

fun sanitizeCategoryName(raw: String): String {
    return raw
        .trim()
        .replace(Regex("""\s+"""), " ")
        .take(MAX_CATEGORY_LENGTH)
        .trim()
}

fun isReservedCategoryName(raw: String): Boolean {
    return sanitizeCategoryName(raw).lowercase() in RESERVED_FILTER_LABELS
}

fun mergeProductCategories(
    customCategories: List<String>,
    products: List<Product>,
): List<String> {
    val result = mutableListOf<String>()
    val seenLower = HashSet<String>()

    fun addIfValid(candidate: String) {
        val clean = sanitizeCategoryName(candidate)
        if (clean.isBlank()) return
        val key = clean.lowercase()
        if (key in RESERVED_FILTER_LABELS) return
        if (seenLower.add(key)) {
            result.add(clean)
        }
    }

    DEFAULT_PRODUCT_CATEGORIES.forEach(::addIfValid)
    customCategories.forEach(::addIfValid)
    products.forEach { addIfValid(it.category) }
    return result
}

fun encodeCategoriesJson(categories: List<String>): String {
    val sanitized = categories
        .map(::sanitizeCategoryName)
        .filter { it.isNotBlank() && !isReservedCategoryName(it) }
        .distinctBy { it.lowercase() }
    return Json.encodeToString(sanitized)
}

fun decodeCategoriesJson(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        Json.decodeFromString<List<String>>(raw)
            .map(::sanitizeCategoryName)
            .filter { it.isNotBlank() && !isReservedCategoryName(it) }
            .distinctBy { it.lowercase() }
    }.getOrDefault(emptyList())
}
