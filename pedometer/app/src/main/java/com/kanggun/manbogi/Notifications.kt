package com.kanggun.manbogi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate

object Notifications {
    const val CHANNEL_STEPS = "steps"
    const val CHANNEL_GOAL = "goal"
    const val ID_STEPS = 1
    const val ID_GOAL = 2

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_STEPS, context.getString(R.string.channel_steps),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "알림창에 오늘 걸은 걸음 수를 보여 줍니다."
                setShowBadge(false)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_GOAL, context.getString(R.string.channel_goal),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "하루 목표 걸음을 채우면 알려 드립니다." }
        )
    }

    private fun openAppIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    fun stepsNotification(context: Context): Notification {
        val steps = StepStore.todaySteps()
        val goal = StepStore.settings.value.goal
        val percent = (steps * 100L / goal).toInt()
        return NotificationCompat.Builder(context, CHANNEL_STEPS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("오늘 ${Fmt.num(steps)}걸음")
            .setContentText("목표 ${Fmt.num(goal)}걸음 · ${percent.coerceAtMost(999)}%")
            .setProgress(goal, steps.coerceAtMost(goal), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppIntent(context))
            .build()
    }

    fun updateSteps(context: Context) {
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return
        try {
            nm.notify(ID_STEPS, stepsNotification(context))
        } catch (_: SecurityException) {
        }
    }

    /** 오늘 처음으로 목표를 넘으면 한 번만 축하 알림을 보냅니다. */
    fun maybeNotifyGoal(context: Context) {
        val today = LocalDate.now()
        val goal = StepStore.settings.value.goal
        if (StepStore.todaySteps() < goal || StepStore.goalNotifiedOn(today)) return
        StepStore.markGoalNotified(today)
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return
        val n = NotificationCompat.Builder(context, CHANNEL_GOAL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("오늘 목표 달성! 🎉")
            .setContentText("${Fmt.num(goal)}걸음을 모두 걸으셨어요. 정말 잘하셨어요!")
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(context))
            .build()
        try {
            nm.notify(ID_GOAL, n)
        } catch (_: SecurityException) {
        }
    }
}
