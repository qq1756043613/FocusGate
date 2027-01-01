package com.focusgate.app.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import com.focusgate.app.FocusGateApp
import com.focusgate.app.domain.AppGateState
import com.focusgate.app.domain.GateStateCalculator
import com.focusgate.app.widget.FocusGateWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FocusTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickJob: Job? = null

    private val appInstance: FocusGateApp
        get() = application as FocusGateApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val repo = appInstance.repository
        val notifHelper = appInstance.notificationHelper

        if (intent?.action == ACTION_FINISH_EARLY) {
            val pkg = intent.getStringExtra(EXTRA_PACKAGE_NAME)
            if (!pkg.isNullOrBlank()) {
                val finished = repo.finishSessionEarly(pkg).getOrNull()
                if (finished != null && FocusGateAccessibilityService.currentForegroundPackage == pkg) {
                    appInstance.overlayController.showCooldownLock(
                        app = finished,
                        clockProvider = { repo.currentClock() },
                        onGoHome = { FocusGateAccessibilityService.requestGoHome(pkg) }
                    )
                }
            }
        }

        repo.reconcileAllStates()
        val apps = repo.managedApps.value
        val activeApps = apps.filter { it.isEnabled && it.state == AppGateState.ACTIVE }
        val cooldownApps = apps.filter { it.isEnabled && it.state == AppGateState.COOLDOWN }

        val notification = notifHelper.buildTimerNotification(activeApps, cooldownApps, repo.currentClock())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NotificationHelper.FOREGROUND_NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NotificationHelper.FOREGROUND_NOTIF_ID, notification)
        }

        if (activeApps.isEmpty() && cooldownApps.isEmpty()) {
            FocusGateWidgetProvider.requestUpdate(this)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        startTickLoopIfNeeded()
        return START_STICKY
    }

    private fun startTickLoopIfNeeded() {
        if (tickJob?.isActive == true) return
        tickJob = serviceScope.launch {
            val repo = appInstance.repository
            val notifHelper = appInstance.notificationHelper
            val overlays = appInstance.overlayController
            var ticks = 0

            while (isActive) {
                val newlyExpired = repo.reconcileAllStates()
                val clock = repo.currentClock()
                val currentFg = FocusGateAccessibilityService.currentForegroundPackage

                for (expired in newlyExpired) {
                    if (currentFg == expired.packageName) {
                        vibrateBriefly(140L)
                        overlays.showCooldownLock(
                            app = expired,
                            clockProvider = { repo.currentClock() },
                            onGoHome = { FocusGateAccessibilityService.requestGoHome(expired.packageName) }
                        )
                    }
                }

                val apps = repo.managedApps.value
                val activeApps = apps.filter { it.isEnabled && it.state == AppGateState.ACTIVE }
                val cooldownApps = apps.filter { it.isEnabled && it.state == AppGateState.COOLDOWN }

                for (active in activeApps) {
                    val remMs = GateStateCalculator.remainingActiveMs(active, clock)
                    if (remMs in 1L..GateStateCalculator.WARNING_THRESHOLD_MS &&
                        active.warningShownForSessionStartMs != active.sessionStartWallMs
                    ) {
                        repo.markWarningShown(active.packageName, active.sessionStartWallMs)
                        notifHelper.showThirtySecondWarning(active)
                        if (currentFg == active.packageName) {
                            vibrateBriefly(70L)
                            overlays.showWarningBanner(
                                appName = active.appName,
                                purpose = active.activePurpose,
                                cooldownMinutes = active.cooldownMinutes
                            )
                        }
                    }
                }

                if (activeApps.isEmpty() && cooldownApps.isEmpty()) {
                    FocusGateWidgetProvider.requestUpdate(this@FocusTimerService)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }

                notifHelper.notifyTimerUpdate(
                    notifHelper.buildTimerNotification(activeApps, cooldownApps, clock)
                )

                // Refresh home screen widget every 30s while active/cooldown
                if (ticks % 30 == 0) {
                    FocusGateWidgetProvider.requestUpdate(this@FocusTimerService)
                }
                ticks++

                delay(1000L)
            }
        }
    }

    private fun vibrateBriefly(durationMs: Long) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(
                VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE)
            )
        }
    }

    override fun onDestroy() {
        tickJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_SYNC = "com.focusgate.app.action.SYNC"
        const val ACTION_FINISH_EARLY = "com.focusgate.app.action.FINISH_EARLY"
        const val EXTRA_PACKAGE_NAME = "extra_package_name"

        fun ensureRunning(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_SYNC
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }
}
