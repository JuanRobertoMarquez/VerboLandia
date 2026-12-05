package com.example.verbolandia.util

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.verbolandia.CrosswordActivity
import com.example.verbolandia.GrammarMemoryActivity
import com.example.verbolandia.QuickTriadActivity
import com.example.verbolandia.R
import com.example.verbolandia.ReinforcementBatteryActivity
import com.example.verbolandia.VerbBilliardsActivity
import com.example.verbolandia.VerbDetailActivity
import com.example.verbolandia.WordSearchActivity
import com.example.verbolandia.model.Verb

object NotificationHelper {

    private const val CHANNEL_VOD_ID = "verb_of_day_channel"
    private const val CHANNEL_STREAK_ID = "streak_reminder_channel"
    const val NOTIFICATION_VOD_ID = 1001
    const val NOTIFICATION_STREAK_ID = 1002

    private val PRACTICE_ACTIVITIES = listOf(
        QuickTriadActivity::class.java,
        VerbBilliardsActivity::class.java,
        CrosswordActivity::class.java,
        WordSearchActivity::class.java,
        GrammarMemoryActivity::class.java,
        ReinforcementBatteryActivity::class.java
    )

    fun createRandomPracticeIntent(context: Context, errorMode: Boolean = false): Intent {
        val targetClass = PRACTICE_ACTIVITIES.random()
        return Intent(context, targetClass).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (errorMode) {
                putExtra("extra_error_mode", true)
            }
        }
    }

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val vodChannel = NotificationChannel(
                CHANNEL_VOD_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
            }

            val streakChannel = NotificationChannel(
                CHANNEL_STREAK_ID,
                context.getString(R.string.notif_streak_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_streak_channel_desc)
            }

            notificationManager.createNotificationChannel(vodChannel)
            notificationManager.createNotificationChannel(streakChannel)
        }
    }

    private fun hasNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    fun showVerbOfDayNotification(context: Context, verb: Verb) {
        if (!hasNotificationPermission(context)) return
        createNotificationChannel(context)

        val detailIntent = Intent(context, VerbDetailActivity::class.java).apply {
            putExtra(VerbDetailActivity.EXTRA_VERB, verb)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val detailPendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_VOD_ID,
            detailIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val displayBase = verb.base.replaceFirstChar { it.uppercase() }
        val title = if (verb.ipaBase.isNotBlank()) {
            context.getString(R.string.notif_title_ipa_format, displayBase, verb.ipaBase)
        } else {
            context.getString(R.string.notif_title_format, displayBase)
        }

        val category = if (verb.isIrregular) {
            context.getString(R.string.verb_type_irregular).uppercase()
        } else {
            context.getString(R.string.verb_type_regular).uppercase()
        }
        val levelTag = if (verb.level.isNotBlank()) "${verb.level.uppercase()} · $category" else category

        val shortText = context.getString(R.string.notif_vod_teaser_format, levelTag)
        val bigText = context.getString(R.string.notif_big_text_format, verb.spanishMeaning, levelTag)

        val builder = NotificationCompat.Builder(context, CHANNEL_VOD_ID)
            .setSmallIcon(R.drawable.ic_dictionary)
            .setContentTitle(title)
            .setContentText(shortText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(detailPendingIntent)
            .addAction(
                R.drawable.ic_dictionary,
                context.getString(R.string.notif_action_view_triad),
                detailPendingIntent
            )
            .setAutoCancel(true)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            notificationManager.notify(NOTIFICATION_VOD_ID, builder.build())
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    fun showStreakAtRiskNotification(
        context: Context,
        streakDays: Int,
        remainingVerbs: Int
    ) {
        if (!hasNotificationPermission(context)) return
        createNotificationChannel(context)

        val safeRemaining = remainingVerbs.coerceAtLeast(1)
        val practiceIntent = createRandomPracticeIntent(context)
        val practicePendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_STREAK_ID,
            practiceIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, StudyReminderReceiver::class.java).apply {
            action = StudyReminderReceiver.ACTION_SNOOZE_STREAK
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            StudyReminderReceiver.SNOOZE_REQUEST_CODE,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (streakDays > 0) {
            context.getString(R.string.notif_streak_title_format, streakDays)
        } else {
            context.getString(R.string.notif_streak_title_zero)
        }

        val body = if (streakDays > 0) {
            context.getString(R.string.notif_streak_body_format, streakDays, safeRemaining)
        } else {
            context.getString(R.string.notif_streak_body_zero_format, safeRemaining)
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_STREAK_ID)
            .setSmallIcon(R.drawable.ic_fire)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(practicePendingIntent)
            .addAction(
                R.drawable.ic_flash,
                context.getString(R.string.notif_action_practice_now),
                practicePendingIntent
            )
            .addAction(
                R.drawable.ic_timer,
                context.getString(R.string.notif_action_snooze_1h),
                snoozePendingIntent
            )
            .setAutoCancel(true)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        try {
            notificationManager.notify(NOTIFICATION_STREAK_ID, builder.build())
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    fun cancelStreakNotification(context: Context) {
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.cancel(NOTIFICATION_STREAK_ID)
    }
}
