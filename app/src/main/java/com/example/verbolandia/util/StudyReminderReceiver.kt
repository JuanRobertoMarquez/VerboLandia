package com.example.verbolandia.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.verbolandia.data.VerbRepository
import com.example.verbolandia.widget.VerbAppWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

class StudyReminderReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_STUDY_REMINDER = "com.example.verbolandia.ACTION_STUDY_REMINDER"
        const val ACTION_STREAK_REMINDER = "com.example.verbolandia.ACTION_STREAK_REMINDER"
        const val ACTION_SNOOZE_STREAK = "com.example.verbolandia.ACTION_SNOOZE_STREAK"

        const val REMINDER_REQUEST_CODE = 2001
        const val STREAK_REQUEST_CODE = 2002
        const val SNOOZE_REQUEST_CODE = 2003

        private const val SNOOZE_DELAY_MS = 60L * 60L * 1000L

        fun scheduleDailyStreakCheck(context: Context) {
            val now = Calendar.getInstance()
            val target = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 20)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= now.timeInMillis) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            scheduleAlarm(
                context = context,
                action = ACTION_STREAK_REMINDER,
                requestCode = STREAK_REQUEST_CODE,
                triggerAtMs = target.timeInMillis
            )
        }

        fun scheduleAlarm(
            context: Context,
            action: String,
            requestCode: Int,
            triggerAtMs: Long
        ) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val intent = Intent(context, StudyReminderReceiver::class.java).apply {
                this.action = action
            }
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    if (alarmManager.canScheduleExactAlarms()) {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
                    } else {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
                    }
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
                }
            } catch (_: SecurityException) {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAtMs, pendingIntent)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SNOOZE_STREAK -> {
                NotificationHelper.cancelStreakNotification(context)
                scheduleAlarm(
                    context = context,
                    action = ACTION_STREAK_REMINDER,
                    requestCode = STREAK_REQUEST_CODE,
                    triggerAtMs = System.currentTimeMillis() + SNOOZE_DELAY_MS
                )
            }

            ACTION_STREAK_REMINDER -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repository = VerbRepository.getInstance(context)
                        val summary = repository.getProgressSummary()
                        val prefs = context.getSharedPreferences("practice_prefs", Context.MODE_PRIVATE)
                        val dailyGoalTarget = prefs.getInt("daily_goal_target", 10)
                        val remaining = (dailyGoalTarget - summary.todayCompletedCount).coerceAtLeast(0)

                        if (remaining > 0) {
                            NotificationHelper.showStreakAtRiskNotification(
                                context = context,
                                streakDays = summary.currentStreakDays,
                                remainingVerbs = remaining
                            )
                        }
                        VerbAppWidgetProvider.updateAllWidgets(context)
                        scheduleDailyStreakCheck(context)
                    } catch (_: Exception) {
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            else -> {
                // ACTION_STUDY_REMINDER (scheduled by user in PracticeFragment -> Option 1 style)
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repository = VerbRepository.getInstance(context)
                        val summary = repository.getProgressSummary()
                        val prefs = context.getSharedPreferences("practice_prefs", Context.MODE_PRIVATE)
                        val dailyGoalTarget = prefs.getInt("daily_goal_target", 10)
                        val remaining = (dailyGoalTarget - summary.todayCompletedCount).coerceAtLeast(1)

                        NotificationHelper.showStreakAtRiskNotification(
                            context = context,
                            streakDays = summary.currentStreakDays,
                            remainingVerbs = remaining
                        )
                        VerbAppWidgetProvider.updateAllWidgets(context)
                    } catch (_: Exception) {
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
