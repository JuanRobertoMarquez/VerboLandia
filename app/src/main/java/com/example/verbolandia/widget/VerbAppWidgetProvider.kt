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
import com.example.verbolandia.VerbDetailActivity
import com.example.verbolandia.data.VerbRepository
import com.example.verbolandia.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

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

        val openAppIntent = Intent(context, MainActivity::class.java)
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widgetRoot, openAppPendingIntent)

        // Launch a random practice activity when tapping "Practicar ahora"
        val practiceIntent = NotificationHelper.createRandomPracticeIntent(context)
        val practicePendingIntent = PendingIntent.getActivity(
            context,
            10 + appWidgetId,
            practiceIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.btnWidgetPractice, practicePendingIntent)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repository = VerbRepository.getInstance(context)
                val verb = repository.getVerbOfDay()

                val verbDetailIntent = Intent(context, VerbDetailActivity::class.java).apply {
                    putExtra(VerbDetailActivity.EXTRA_VERB, verb)
                }
                val verbDetailPendingIntent = PendingIntent.getActivity(
                    context,
                    30 + appWidgetId,
                    verbDetailIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.cardWidgetVerb, verbDetailPendingIntent)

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

                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
