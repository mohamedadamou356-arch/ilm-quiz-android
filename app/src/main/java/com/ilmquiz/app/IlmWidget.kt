package com.ilmquiz.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews

/** Widget d'accueil (bleu royal et or) : 3 tailles et de vrais boutons (Quiz, Coran, Du'a, Tasbih). */
class IlmWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        updateAll(context, manager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        updateAll(context, manager, intArrayOf(appWidgetId))
        super.onAppWidgetOptionsChanged(context, manager, appWidgetId, newOptions)
    }

    companion object {
        /** Choisit la mise en page selon la taille donnée au widget. */
        private fun layoutFor(manager: AppWidgetManager, id: Int): Int {
            val o = manager.getAppWidgetOptions(id)
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250)
            val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
            return when {
                h < 90 -> R.layout.widget_compact
                w < 180 -> R.layout.widget_small
                else -> R.layout.widget
            }
        }

        /** Ouvre l'application sur la bonne page (quiz, quran, dua, tasbih). */
        private fun go(ctx: Context, code: Int, name: String): PendingIntent {
            val i = Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra("go", name)
            return PendingIntent.getActivity(
                ctx, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun updateAll(ctx: Context, manager: AppWidgetManager, ids: IntArray) {
            if (ids.isEmpty()) return
            val prefs = ctx.getSharedPreferences("ilm", Context.MODE_PRIVATE)
            val points = prefs.getInt("points", 0)
            val level = prefs.getInt("level", 1)
            val xp = prefs.getInt("xp", 0)
            val nextXp = prefs.getInt("nextXp", 100)
            val streak = prefs.getInt("streak", 0)

            // Progression vers le niveau suivant, en pourcentage
            val base = (level - 1) * (level - 1) * 100
            val span = (nextXp - base).coerceAtLeast(1)
            val percent = ((xp - base) * 100 / span).coerceIn(0, 100)

            for (id in ids) {
                val layout = layoutFor(manager, id)
                val views = RemoteViews(ctx.packageName, layout)
                views.setTextViewText(R.id.wPoints, "$points")
                views.setTextViewText(R.id.wLevel, "Niveau $level")
                views.setOnClickPendingIntent(R.id.wRoot, go(ctx, 10, "home"))
                views.setOnClickPendingIntent(R.id.wPlay, go(ctx, 11, "quiz"))

                if (layout == R.layout.widget) {
                    views.setProgressBar(R.id.wBar, 100, percent, false)
                    views.setTextViewText(R.id.wStreak, if (streak > 0) "🔥 $streak j" else "")
                    views.setOnClickPendingIntent(R.id.wQuiz, go(ctx, 12, "quiz"))
                    views.setOnClickPendingIntent(R.id.wCoran, go(ctx, 13, "quran"))
                    views.setOnClickPendingIntent(R.id.wDua, go(ctx, 14, "dua"))
                    views.setOnClickPendingIntent(R.id.wTasbih, go(ctx, 15, "tasbih"))
                }
                manager.updateAppWidget(id, views)
            }
        }
    }
}
