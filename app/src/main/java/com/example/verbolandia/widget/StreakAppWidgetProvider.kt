package com.example.verbolandia.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.verbolandia.MainActivity
import com.example.verbolandia.R
import com.example.verbolandia.data.VerbRepository
import com.example.verbolandia.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class StreakAppWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH_STREAK_WIDGET = "com.example.verbolandia.ACTION_REFRESH_STREAK_WIDGET"

        private val DAY_ICON_IDS = intArrayOf(
            R.id.ivStreakDay0,
            R.id.ivStreakDay1,
            R.id.ivStreakDay2,
            R.id.ivStreakDay3,
            R.id.ivStreakDay4,
            R.id.ivStreakDay5,
            R.id.ivStreakDay6
        )

        fun updateAllWidgets(context: Context) {
            val intent = Intent(context, StreakAppWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_STREAK_WIDGET
            }
            context.sendBroadcast(intent)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateStreakWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_STREAK_WIDGET) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val thisWidget = ComponentName(context, StreakAppWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget)
            onUpdate(context, appWidgetManager, appWidgetIds)
        }
    }

    private fun updateStreakWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        val views = RemoteViews(context.packageName, R.layout.streak_app_widget)

        val openAppIntent = Intent(context, MainActivity::class.java)
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            100 + appWidgetId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.streakWidgetRoot, openAppPendingIntent)

        // Tapping the daily goal card launches a random practice activity
        val practiceIntent = NotificationHelper.createRandomPracticeIntent(context)
        val practicePendingIntent = PendingIntent.getActivity(
            context,
            200 + appWidgetId,
            practiceIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.cardStreakGoal, practicePendingIntent)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = VerbRepository.getInstance(context)
                val summary = repository.getProgressSummary()

                val prefs = context.getSharedPreferences("practice_prefs", Context.MODE_PRIVATE)
                val dailyGoalTarget = prefs.getInt("daily_goal_target", 10).coerceAtLeast(1)
                val completedToday = summary.todayCompletedCount
                val progressPct = ((completedToday.toDouble() / dailyGoalTarget) * 100)
                    .coerceIn(0.0, 100.0)
                    .toInt()

                views.setTextViewText(
                    R.id.tvStreakWidgetDays,
                    context.getString(
                        R.string.widget_streak_compact_format,
                        summary.currentStreakDays,
                        context.getString(R.string.widget_streak_days_label)
                    )
                )

                views.setTextViewText(
                    R.id.tvStreakWidgetGoalPct,
                    context.getString(
                        R.string.widget_goal_compact_format,
                        completedToday,
                        dailyGoalTarget,
                        progressPct
                    )
                )
                views.setProgressBar(R.id.pbStreakWidgetProgress, 100, progressPct, false)

                DAY_ICON_IDS.forEachIndexed { index, viewId ->
                    val completed = summary.weeklyActivityDays.getOrElse(index) { false }
                    views.setImageViewResource(
                        viewId,
                        if (completed) R.drawable.ic_widget_day_done else R.drawable.ic_widget_day_pending
                    )
                }

                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
