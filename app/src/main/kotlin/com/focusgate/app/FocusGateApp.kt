package com.focusgate.app

import android.app.Application
import com.focusgate.app.data.FocusGateDatabaseHelper
import com.focusgate.app.data.FocusGateRepository
import com.focusgate.app.service.FocusTimerService
import com.focusgate.app.service.NotificationHelper
import com.focusgate.app.service.OverlayController

class FocusGateApp : Application() {

    lateinit var dbHelper: FocusGateDatabaseHelper
        private set

    lateinit var repository: FocusGateRepository
        private set

    lateinit var notificationHelper: NotificationHelper
        private set

    lateinit var overlayController: OverlayController
        private set

    override fun onCreate() {
        super.onCreate()
        dbHelper = FocusGateDatabaseHelper(this)
        repository = FocusGateRepository(this, dbHelper)
        notificationHelper = NotificationHelper(this).apply { ensureChannels() }
        overlayController = OverlayController(this)

        repository.reconcileAllStates()
        if (repository.hasAnyActiveOrCooldownApp()) {
            FocusTimerService.ensureRunning(this)
        }
    }
}
