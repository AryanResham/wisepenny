package com.aryan.expensetracker.feature.onboarding

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aryan.expensetracker.core.AppContainer
import com.aryan.expensetracker.pipeline.capture.InboxCatchUpScheduler

class OnboardingViewModel(private val container: AppContainer, private val appContext: Context) : ViewModel() {

    // the history backfill runs as work, not here, so leaving the app half way does not stall it; the user goes in at once
    fun runBackfillOnce(onFinished: () -> Unit) {
        if (!container.appPrefs.isBackfillDone()) InboxCatchUpScheduler.enqueue(appContext)
        onFinished()
    }

    companion object {
        fun factory(container: AppContainer, appContext: Context): ViewModelProvider.Factory = viewModelFactory {
            initializer { OnboardingViewModel(container, appContext) }
        }
    }
}
