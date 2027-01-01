package com.focusgate.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.focusgate.app.FocusGateApp
import com.focusgate.app.MainActivity
import com.focusgate.app.R
import com.focusgate.app.domain.AppGateState
import com.focusgate.app.domain.GateStateCalculator

class FocusGateWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateWidgets(context, appWidgetManager, appWidgetIds)
    }

    companion object {
        fun requestUpdate(context: Context) {
            runCatching {
                val appContext = context.applicationContext
                val mgr = AppWidgetManager.getInstance(appContext)
                val ids = mgr.getAppWidgetIds(ComponentName(appContext, FocusGateWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    updateWidgets(appContext, mgr, ids)
                }
            }
        }

        private fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val app = context.applicationContext as? FocusGateApp ?: return
            val repo = app.repository
            val clock = repo.currentClock()
            val apps = repo.managedApps.value
            val (todayStars, todaySaved) = runCatching { repo.queryTodayStarAndSavedCounts() }
                .getOrDefault(0 to 0)

            val active = apps.firstOrNull { it.isEnabled && it.state == AppGateState.ACTIVE }
            val cooldowns = apps.filter { it.isEnabled && it.state == AppGateState.COOLDOWN }
            val curfew = repo.curfewConfig.value
            val curfewActive = repo.isCurfewActiveNow()

            val (titleText, statusText, subText) = when {
                curfewActive -> Triple(
                    "念止 · 深夜宵禁",
                    "全锁至 ${com.focusgate.app.domain.CurfewConfig.formatMinute(curfew.endMinuteOfDay)}",
                    "今日主动劝退 $todaySaved 次 · 好好休息"
                )
                active != null -> {
                    val rem = GateStateCalculator.formatDurationMmSs(
                        GateStateCalculator.remainingActiveMs(active, clock)
                    )
                    Triple(
                        "念止 · 使用倒计时",
                        "${active.appName} 剩 $rem",
                        "目的：${active.activePurpose.orEmpty().ifBlank { "专注中" }}"
                    )
                }
                cooldowns.isNotEmpty() -> {
                    val soonest = cooldowns.minByOrNull { GateStateCalculator.remainingCooldownMs(it, clock) }!!
                    val rem = GateStateCalculator.formatDurationMmSs(
                        GateStateCalculator.remainingCooldownMs(soonest, clock)
                    )
                    Triple(
                        "念止 · 冷却锁定中",
                        "${soonest.appName} 锁 $rem",
                        "今日主动劝退 $todaySaved 次 · 不可延长"
                    )
                }
                else -> Triple(
                    "念止 · 守护待命",
                    if (apps.isEmpty()) "点击添加受管应用" else "已守护 ${apps.count { it.isEnabled }} 个应用",
                    "今日主动劝退 $todaySaved 次"
                )
            }

            val launchIntent = PendingIntent.getActivity(
                context,
                501,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val isDark = repo.isDarkThemeEffective()
            val layoutId = if (isDark) R.layout.widget_focus_gate else R.layout.widget_focus_gate_light

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, layoutId).apply {
                    setTextViewText(R.id.widget_title, titleText)
                    setTextViewText(R.id.widget_status, statusText)
                    setTextViewText(R.id.widget_sub, subText)
                    setTextViewText(R.id.widget_stars, "✦ $todayStars")
                    setOnClickPendingIntent(R.id.widget_root, launchIntent)
                }
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
