package com.lenshub.glasses.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.widget.RemoteViews
import com.lenshub.glasses.MainActivity
import com.lenshub.glasses.R
import java.io.File

/**
 * Android Home Screen Widget displaying M08T Glasses status, battery,
 * live thumbnail preview of the latest capture, and one-tap Quick Access buttons.
 */
class LensHubWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, widgetId)
        }
    }

    companion object {
        const val EXTRA_WIDGET_ACTION = "com.lenshub.glasses.EXTRA_WIDGET_ACTION"
        const val ACTION_OPEN_PTT = "open_ptt"
        const val ACTION_TAKE_PHOTO = "take_photo"
        const val ACTION_RECORD_AUDIO = "record_audio"
        const val ACTION_OPEN_ALBUM = "open_album"

        fun requestUpdate(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, LensHubWidgetProvider::class.java))
            if (ids.isEmpty()) return
            for (id in ids) {
                updateSingleWidget(context, mgr, id)
            }
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = context.getSharedPreferences("lenshub_prefs", Context.MODE_PRIVATE)
            val deviceName = prefs.getString("widget_device_name", "M08T_F2B7") ?: "M08T_F2B7"
            val battery = prefs.getInt("widget_battery", 59)
            val deviceCount = prefs.getInt("widget_connected_count", 3)
            val previewPath = prefs.getString("widget_preview_path", "") ?: ""
            val previewTitle = prefs.getString("widget_preview_title", "M08T_POV_001.png") ?: "M08T_POV_001.png"
            val previewSub = prefs.getString("widget_preview_sub", "Tap to view & listen in LensHub") ?: ""

            val views = RemoteViews(context.packageName, R.layout.widget_lenshub)
            views.setTextViewText(R.id.widget_device_name, deviceName)
            views.setTextViewText(R.id.widget_battery, "$battery%")
            views.setTextViewText(R.id.widget_hub_status, "LensHub • $deviceCount Devices Active")
            views.setTextViewText(R.id.widget_preview_title, previewTitle)
            views.setTextViewText(R.id.widget_preview_sub, previewSub)

            if (previewPath.isNotBlank() && File(previewPath).exists()) {
                try {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    val bmp = BitmapFactory.decodeFile(previewPath, opts)
                    if (bmp != null) {
                        views.setImageViewBitmap(R.id.widget_preview_image, bmp)
                    }
                } catch (_: Exception) {
                }
            }

            views.setOnClickPendingIntent(R.id.widget_preview_container, makeIntent(context, ACTION_OPEN_ALBUM, 100))
            views.setOnClickPendingIntent(R.id.widget_btn_ptt, makeIntent(context, ACTION_OPEN_PTT, 101))
            views.setOnClickPendingIntent(R.id.widget_btn_photo, makeIntent(context, ACTION_TAKE_PHOTO, 102))
            views.setOnClickPendingIntent(R.id.widget_btn_record, makeIntent(context, ACTION_RECORD_AUDIO, 103))
            views.setOnClickPendingIntent(R.id.widget_btn_album, makeIntent(context, ACTION_OPEN_ALBUM, 104))

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }

        private fun makeIntent(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_WIDGET_ACTION, action)
            }
            return PendingIntent.getActivity(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
