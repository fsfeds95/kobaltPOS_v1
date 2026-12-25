package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R

class KobaltWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { widgetId ->
            updateAppWidget(context, appWidgetManager, widgetId)
        }
    }

    companion object {
        private const val PREFS_NAME = "kobalt_home_widget_prefs"
        private const val KEY_STORE_NAME = "store_name"
        private const val KEY_SALES_TODAY = "sales_today"
        private const val KEY_LOW_STOCK_COUNT = "low_stock_count"

        fun pushSnapshot(
            context: Context,
            storeName: String,
            salesTodayFormatted: String,
            lowStockCount: Int,
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putString(KEY_STORE_NAME, storeName)
                .putString(KEY_SALES_TODAY, salesTodayFormatted)
                .putInt(KEY_LOW_STOCK_COUNT, lowStockCount)
                .apply()

            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, KobaltWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            ids.forEach { widgetId -> updateAppWidget(context, manager, widgetId) }
        }

        private fun updateAppWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val storeName = prefs.getString(KEY_STORE_NAME, context.getString(R.string.widget_default_store))
                ?: context.getString(R.string.widget_default_store)
            val salesToday = prefs.getString(KEY_SALES_TODAY, "$0.00") ?: "$0.00"
            val lowStockCount = prefs.getInt(KEY_LOW_STOCK_COUNT, 0)

            val views = RemoteViews(context.packageName, R.layout.kobalt_widget_layout)
            views.setTextViewText(R.id.widget_store_name, storeName)
            views.setTextViewText(R.id.widget_sales_today_value, salesToday)
            views.setTextViewText(R.id.widget_low_stock_value, lowStockCount.toString())

            val scanIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("launch_route", "scanner")
            }
            val scanPending = PendingIntent.getActivity(
                context,
                101,
                scanIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_scan, scanPending)

            val saleIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("launch_route", "quick_sale")
            }
            val salePending = PendingIntent.getActivity(
                context,
                102,
                saleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_btn_sale, salePending)

            val rootIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val rootPending = PendingIntent.getActivity(
                context,
                100,
                rootIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, rootPending)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
