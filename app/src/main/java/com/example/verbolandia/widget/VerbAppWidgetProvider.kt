package com.example.verbolandia.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.verbolandia.MainActivity
import com.example.verbolandia.R
<<<<<<< Updated upstream
import com.example.verbolandia.VerbDetailActivity
import com.example.verbolandia.data.VerbRepository
import com.example.verbolandia.util.NotificationHelper
=======
import com.example.verbolandia.VerbBilliardsActivity
import com.example.verbolandia.VerbDetailActivity
import com.example.verbolandia.data.VerbRepository
>>>>>>> Stashed changes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class VerbAppWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.example.verbolandia.ACTION_REFRESH_WIDGET"

        fun updateAllWidgets(context: Context) {
            val intent = Intent(context, VerbAppWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
            }
            context.sendBroadcast(intent)
            StreakAppWidgetProvider.updateAllWidgets(context)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val thisWidget = ComponentName(context, VerbAppWidgetProvider::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget)
            onUpdate(context, appWidgetManager, appWidgetIds)
        }
    }

    private fun updateAppWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int
    ) {
        val views = RemoteViews(context.packageName, R.layout.verb_app_widget)

<<<<<<< Updated upstream
=======
        // PendingIntent to open MainActivity when tapping main background
>>>>>>> Stashed changes
        val openAppIntent = Intent(context, MainActivity::class.java)
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widgetRoot, openAppPendingIntent)

<<<<<<< Updated upstream
        // Launch a random practice activity when tapping "Practicar ahora"
        val practiceIntent = NotificationHelper.createRandomPracticeIntent(context)
        val practicePendingIntent = PendingIntent.getActivity(
            context,
            10 + appWidgetId,
            practiceIntent,
=======
        // PendingIntent to launch VerbBilliardsActivity directly when tapping practice button
        val practiceIntent = Intent(context, VerbBilliardsActivity::class.java)
        val practicePendingIntent = PendingIntent.getActivity(
            context,
            1,
            practiceIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.btnWidgetPractice, practicePendingIntent)

        // PendingIntent to refresh widget when tapping refresh button
        val refreshIntent = Intent(context, VerbAppWidgetProvider::class.java).apply {
            action = ACTION_REFRESH_WIDGET
        }
        val refreshPendingIntent = PendingIntent.getBroadcast(
            context,
            2,
            refreshIntent,
>>>>>>> Stashed changes
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.btnWidgetPractice, practicePendingIntent)

<<<<<<< Updated upstream
=======
        // Set App Logo Icon
        views.setImageViewResource(R.id.ivWidgetIcon, R.mipmap.ic_launcher_round)

        // Set Current Date String (e.g. "MAR, 24 NOV")
        val dateFormat = SimpleDateFormat("EEE, d MMM", Locale.forLanguageTag("es-ES"))
        val dateString = dateFormat.format(Date()).uppercase()
        views.setTextViewText(R.id.tvWidgetDate, dateString)

        // Load verb and stats off main thread
>>>>>>> Stashed changes
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = VerbRepository.getInstance(context)
                val verb = repository.getVerbOfDay()
<<<<<<< Updated upstream

=======
                val progressSummary = repository.getProgressSummary()

                val prefs = context.getSharedPreferences("verbolandia_prefs", Context.MODE_PRIVATE)
                val dailyGoalTarget = prefs.getInt("daily_goal_target", 10)
                val completedToday = progressSummary.todayCompletedCount
                val retentionPct = progressSummary.globalRetention30DaysPct

                // Calculate progress percentage
                val progressPct = if (dailyGoalTarget > 0) {
                    ((completedToday.toDouble() / dailyGoalTarget) * 100).coerceAtMost(100.0).toInt()
                } else 0

                // PendingIntent to open VerbDetailActivity when tapping the verb card
>>>>>>> Stashed changes
                val verbDetailIntent = Intent(context, VerbDetailActivity::class.java).apply {
                    putExtra(VerbDetailActivity.EXTRA_VERB, verb)
                }
                val verbDetailPendingIntent = PendingIntent.getActivity(
                    context,
<<<<<<< Updated upstream
                    30 + appWidgetId,
=======
                    3,
>>>>>>> Stashed changes
                    verbDetailIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.cardWidgetVerb, verbDetailPendingIntent)

<<<<<<< Updated upstream
                val categoryTag = if (verb.isIrregular) {
                    context.getString(R.string.verb_type_irregular).uppercase()
                } else {
                    context.getString(R.string.verb_type_regular).uppercase()
                }
                val levelText = if (verb.level.isNotBlank()) {
                    "${verb.level.uppercase()} $categoryTag"
                } else {
                    categoryTag
                }
                views.setTextViewText(
                    R.id.tvWidgetVodBadge,
                    context.getString(R.string.widget_vod_badge_format, levelText)
                )

                views.setTextViewText(R.id.tvWidgetVerbBase, verb.base.uppercase())

                if (verb.ipaBase.isNotBlank()) {
                    views.setViewVisibility(R.id.tvWidgetVerbIpa, View.VISIBLE)
                    views.setTextViewText(R.id.tvWidgetVerbIpa, verb.ipaBase)
                } else {
                    views.setViewVisibility(R.id.tvWidgetVerbIpa, View.GONE)
                }

                views.setTextViewText(R.id.tvWidgetMeaning, verb.spanishMeaning)
                views.setTextViewText(R.id.tvWidgetV1, verb.base)
                views.setTextViewText(R.id.tvWidgetV2, verb.past)
                views.setTextViewText(R.id.tvWidgetV3, verb.pastParticiple)

                val exampleSentence = verb.tenses
                    .firstOrNull { it.affirmativeEn.isNotBlank() }
                    ?.affirmativeEn
                    ?.takeIf { it.isNotBlank() }
                    ?: verb.commonErrorTip

                if (exampleSentence.isNotBlank()) {
                    views.setViewVisibility(R.id.tvWidgetExample, View.VISIBLE)
                    views.setTextViewText(
                        R.id.tvWidgetExample,
                        context.getString(R.string.widget_example_format, exampleSentence)
                    )
                } else {
                    views.setViewVisibility(R.id.tvWidgetExample, View.GONE)
                }
=======
                // Update stats
                views.setTextViewText(R.id.tvWidgetStatGoal, "Hoy: $completedToday/$dailyGoalTarget")
                views.setProgressBar(R.id.pbWidgetGoalProgress, 100, progressPct, false)
                views.setTextViewText(R.id.tvWidgetStatRetention, "Retención: $retentionPct%")

                // Update verb fields
                views.setTextViewText(R.id.tvWidgetVerbBase, verb.base.uppercase())
                views.setTextViewText(R.id.tvWidgetMeaning, "• ${verb.spanishMeaning}")

                val categoryTag = if (verb.isIrregular) "IRREGULAR" else "REGULAR"
                val levelText = if (verb.level.isNotBlank()) "${verb.level.uppercase()} · $categoryTag" else categoryTag
                views.setTextViewText(R.id.tvWidgetVerbLevel, levelText)

                views.setTextViewText(R.id.tvWidgetV1, context.getString(R.string.widget_v1_format, verb.base))
                views.setTextViewText(R.id.tvWidgetV2, context.getString(R.string.widget_v2_format, verb.past))
                views.setTextViewText(R.id.tvWidgetV3, context.getString(R.string.widget_v3_format, verb.pastParticiple))
>>>>>>> Stashed changes

                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
