package com.aryan.expensetracker.core

import android.app.Application
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.pipeline.capture.InboxCatchUpScheduler

class ExpenseTrackerApp : Application() {

    lateinit var container: AppContainer
        private set

    // builds the graph, then hands the inbox catch-up to WorkManager so it survives the app going to the background
    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // a newly added bank's past sms need one full re-read; message hashes stop repeats
        val prefs = container.appPrefs
        if (prefs.getBankSetVersion() < AppConfig.BANK_SET_VERSION) {
            prefs.setBackfillDone(false)
            prefs.setBankSetVersion(AppConfig.BANK_SET_VERSION)
        }
        InboxCatchUpScheduler.enqueue(this)
    }
}
