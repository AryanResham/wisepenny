package com.aryan.expensetracker.core

import android.app.Application
import com.aryan.expensetracker.pipeline.capture.InboxCatchUpScheduler

class ExpenseTrackerApp : Application() {

    lateinit var container: AppContainer
        private set

    // builds the graph, then hands the inbox catch-up to WorkManager so it survives the app going to the background
    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        InboxCatchUpScheduler.enqueue(this)
    }
}
