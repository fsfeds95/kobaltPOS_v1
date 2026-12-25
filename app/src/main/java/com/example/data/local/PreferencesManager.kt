package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.DashboardWidgetType
import com.example.data.model.ThemePreference
import com.example.util.DEFAULT_COLOR_PRESETS
import com.example.util.DEFAULT_PRODUCT_CATEGORIES
import com.example.util.DEFAULT_SIZE_PRESETS
import com.example.util.VariantColorPreset
import com.example.util.decodeCategoriesJson
import com.example.util.decodeColorsJson
import com.example.util.decodeSizesJson
import com.example.util.encodeCategoriesJson
import com.example.util.encodeColorsJson
import com.example.util.encodeSizesJson
import com.example.util.isReservedCategoryName
import com.example.util.normalizeHexColor
import com.example.util.sanitizeCategoryName
import com.example.util.sanitizeColorName
import com.example.util.sanitizeSizeName
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "kobaltpos_prefs")

data class UserAppPreferences(
    val theme: ThemePreference = ThemePreference.DARK,
    val activeStoreId: String = "",
    val onboardingCompletedForUid: String = "",
    val defaultStoreBootstrappedForUid: String = "",
    val lowStockAlertsEnabled: Boolean = true,
    val enabledWidgetsOrder: List<String> = DashboardWidgetType.entries.map { it.id },
    val customCategories: List<String> = emptyList(),
    val customSizes: List<String> = emptyList(),
    val customColors: List<VariantColorPreset> = emptyList(),
    val lastBackupAtMillis: Long = 0L,
    val lastSyncAtMillis: Long = 0L,
    val nextFolioCounter: Long = 133L,
)

class PreferencesManager(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val ACTIVE_STORE_ID = stringPreferencesKey("active_store_id")
        val ONBOARDING_UID = stringPreferencesKey("onboarding_completed_uid")
        val DEFAULT_STORE_BOOTSTRAPPED_UID = stringPreferencesKey("default_store_bootstrapped_uid")
        val LOW_STOCK_ALERTS = booleanPreferencesKey("low_stock_alerts_enabled")
        val WIDGETS_ORDER = stringPreferencesKey("widgets_order_csv")
        val CUSTOM_CATEGORIES = stringPreferencesKey("custom_categories_json")
        val CUSTOM_SIZES = stringPreferencesKey("custom_sizes_json")
        val CUSTOM_COLORS = stringPreferencesKey("custom_colors_json")
        val LAST_BACKUP = longPreferencesKey("last_backup_millis")
        val LAST_SYNC = longPreferencesKey("last_sync_millis")
        val FOLIO_COUNTER = longPreferencesKey("next_folio_counter")
    }

    val preferences: Flow<UserAppPreferences> = context.dataStore.data.map { prefs ->
        val themeRaw = prefs[Keys.THEME] ?: ThemePreference.DARK.name
        val theme = ThemePreference.entries.firstOrNull { it.name == themeRaw } ?: ThemePreference.DARK
        val defaultOrder = DashboardWidgetType.entries.map { it.id }
        val orderCsv = prefs[Keys.WIDGETS_ORDER]
        val parsedOrder = if (orderCsv == null) {
            defaultOrder
        } else {
            orderCsv.split(",").filter { it.isNotBlank() }
        }
        UserAppPreferences(
            theme = theme,
            activeStoreId = prefs[Keys.ACTIVE_STORE_ID] ?: "",
            onboardingCompletedForUid = prefs[Keys.ONBOARDING_UID] ?: "",
            defaultStoreBootstrappedForUid = prefs[Keys.DEFAULT_STORE_BOOTSTRAPPED_UID] ?: "",
            lowStockAlertsEnabled = prefs[Keys.LOW_STOCK_ALERTS] ?: true,
            enabledWidgetsOrder = parsedOrder,
            customCategories = decodeCategoriesJson(prefs[Keys.CUSTOM_CATEGORIES]),
            customSizes = decodeSizesJson(prefs[Keys.CUSTOM_SIZES]),
            customColors = decodeColorsJson(prefs[Keys.CUSTOM_COLORS]),
            lastBackupAtMillis = prefs[Keys.LAST_BACKUP] ?: 0L,
            lastSyncAtMillis = prefs[Keys.LAST_SYNC] ?: 0L,
            nextFolioCounter = prefs[Keys.FOLIO_COUNTER] ?: 133L,
        )
    }

    suspend fun setTheme(theme: ThemePreference) {
        context.dataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setActiveStoreId(storeId: String) {
        context.dataStore.edit { it[Keys.ACTIVE_STORE_ID] = storeId }
    }

    suspend fun markOnboardingCompleted(uid: String) {
        context.dataStore.edit { it[Keys.ONBOARDING_UID] = uid }
    }

    suspend fun markDefaultStoreBootstrapped(uid: String) {
        context.dataStore.edit { it[Keys.DEFAULT_STORE_BOOTSTRAPPED_UID] = uid }
    }

    suspend fun setLowStockAlertsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LOW_STOCK_ALERTS] = enabled }
    }

    suspend fun setWidgetOrder(order: List<String>) {
        context.dataStore.edit { it[Keys.WIDGETS_ORDER] = order.joinToString(",") }
    }

    suspend fun addCustomCategory(rawCategory: String) {
        val clean = sanitizeCategoryName(rawCategory)
        if (clean.isBlank() || isReservedCategoryName(clean)) return
        if (DEFAULT_PRODUCT_CATEGORIES.any { it.equals(clean, ignoreCase = true) }) return

        context.dataStore.edit { prefs ->
            val current = decodeCategoriesJson(prefs[Keys.CUSTOM_CATEGORIES])
            if (current.none { it.equals(clean, ignoreCase = true) }) {
                prefs[Keys.CUSTOM_CATEGORIES] = encodeCategoriesJson(current + clean)
            }
        }
    }

    suspend fun addCustomSize(rawSize: String) {
        val clean = sanitizeSizeName(rawSize)
        if (clean.isBlank()) return
        if (DEFAULT_SIZE_PRESETS.any { it.equals(clean, ignoreCase = true) }) return

        context.dataStore.edit { prefs ->
            val current = decodeSizesJson(prefs[Keys.CUSTOM_SIZES])
            if (current.none { it.equals(clean, ignoreCase = true) }) {
                prefs[Keys.CUSTOM_SIZES] = encodeSizesJson(current + clean)
            }
        }
    }

    suspend fun addCustomColor(preset: VariantColorPreset) {
        val cleanName = sanitizeColorName(preset.name)
        if (cleanName.isBlank()) return
        val normalized = VariantColorPreset(
            name = cleanName,
            primaryHex = normalizeHexColor(preset.primaryHex),
            secondaryHex = preset.secondaryHex?.takeIf { it.isNotBlank() }?.let { normalizeHexColor(it) },
        )
        val matchesDefault = DEFAULT_COLOR_PRESETS.any {
            it.name.equals(normalized.name, ignoreCase = true) &&
                it.primaryHex.equals(normalized.primaryHex, ignoreCase = true) &&
                (it.secondaryHex ?: "").equals(normalized.secondaryHex ?: "", ignoreCase = true)
        }
        if (matchesDefault) return

        context.dataStore.edit { prefs ->
            val current = decodeColorsJson(prefs[Keys.CUSTOM_COLORS])
            val exists = current.any {
                it.name.equals(normalized.name, ignoreCase = true) &&
                    it.primaryHex.equals(normalized.primaryHex, ignoreCase = true) &&
                    (it.secondaryHex ?: "").equals(normalized.secondaryHex ?: "", ignoreCase = true)
            }
            if (!exists) {
                prefs[Keys.CUSTOM_COLORS] = encodeColorsJson(current + normalized)
            }
        }
    }

    suspend fun recordBackupTimestamp(millis: Long) {
        context.dataStore.edit { it[Keys.LAST_BACKUP] = millis }
    }

    suspend fun recordSyncTimestamp(millis: Long) {
        context.dataStore.edit { it[Keys.LAST_SYNC] = millis }
    }

    suspend fun nextFolioAndIncrement(): String {
        var current = 133L
        context.dataStore.edit { prefs ->
            current = prefs[Keys.FOLIO_COUNTER] ?: 133L
            prefs[Keys.FOLIO_COUNTER] = current + 1L
        }
        return "%04d".format(current)
    }
}
