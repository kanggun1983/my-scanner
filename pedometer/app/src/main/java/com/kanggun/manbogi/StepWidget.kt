package com.kanggun.manbogi

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews

/** 바탕화면 위젯: 오늘 걸음 수를 크게 보여 주고, 누르면 앱이 열립니다. */
class StepWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        StepStore.init(context)
        ids.forEach { manager.updateAppWidget(it, views(context)) }
        // 위젯을 처음 놓았을 때도 걸음 세기가 돌고 있도록
        if (StepStore.settings.value.onboarded) StepService.start(context)
    }

    companion object {
        private var lastUpdate = 0L

        /** 걸음이 바뀔 때마다 부르면 배터리를 쓰므로 20초에 한 번만 갱신 (force면 바로) */
        fun update(context: Context, force: Boolean = false) {
            val now = SystemClock.elapsedRealtime()
            if (!force && now - lastUpdate < 20_000) return
            lastUpdate = now
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, StepWidget::class.java))
            if (ids.isEmpty()) return
            val v = views(context)
            ids.forEach { manager.updateAppWidget(it, v) }
        }

        private fun views(context: Context): RemoteViews {
            val settings = StepStore.settings.value
            val steps = StepStore.todaySteps()
            val goal = settings.goal
            val percent = (steps * 100L / goal).toInt()
            val ready = settings.onboarded && StepService.hasPermission(context)

            return RemoteViews(context.packageName, R.layout.widget_steps).apply {
                if (ready) {
                    setTextViewText(R.id.widget_label, if (steps >= goal) "목표 달성!" else "오늘 걸음")
                    setTextViewText(R.id.widget_steps, Fmt.num(steps))
                    setTextViewText(R.id.widget_goal, "목표 ${Fmt.num(goal)} · ${percent.coerceAtMost(999)}%")
                    setProgressBar(R.id.widget_progress, 100, percent.coerceIn(0, 100), false)
                } else {
                    setTextViewText(R.id.widget_label, "튼튼 만보기")
                    setTextViewText(R.id.widget_steps, "눌러서 시작")
                    setTextViewText(R.id.widget_goal, "걸음 세기를 켜 주세요")
                    setProgressBar(R.id.widget_progress, 100, 0, false)
                }
                setOnClickPendingIntent(
                    R.id.widget_root,
                    PendingIntent.getActivity(
                        context, 1,
                        Intent(context, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                )
            }
        }
    }
}
