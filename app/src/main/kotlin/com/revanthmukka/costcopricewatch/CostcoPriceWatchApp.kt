package com.revanthmukka.costcopricewatch

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.revanthmukka.costcopricewatch.data.repo.AccountSessions
import com.revanthmukka.costcopricewatch.data.repo.AdjustmentRepository
import com.revanthmukka.costcopricewatch.di.ApplicationScope
import com.revanthmukka.costcopricewatch.notifications.Notifier
import com.revanthmukka.costcopricewatch.widget.WidgetUpdater
import com.revanthmukka.costcopricewatch.work.SyncScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class CostcoPriceWatchApp :
  Application(),
  Configuration.Provider {
  @Inject lateinit var workerFactory: HiltWorkerFactory

  @Inject lateinit var scheduler: SyncScheduler

  @Inject lateinit var notifier: Notifier

  @Inject lateinit var adjustments: AdjustmentRepository

  @Inject lateinit var widgetUpdater: WidgetUpdater

  @Inject lateinit var sessions: AccountSessions

  @Inject @ApplicationScope
  lateinit var appScope: CoroutineScope

  override val workManagerConfiguration: Configuration
    get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

  @OptIn(FlowPreview::class)
  override fun onCreate() {
    super.onCreate()
    notifier.createChannels()
    // Finish deleting WebView profiles of signed-out or removed accounts (only possible before any WebView runs).
    runCatching { sessions.purgePendingDeletes() }
    appScope.launch { runCatching { scheduler.applySettings() } }
    // Keep the home-screen widget in step with what the app shows.
    appScope.launch {
      adjustments
        .observeBestOpen()
        .map { rows -> rows.map { Triple(it.id, it.status, it.totalSavingsCents) } }
        .distinctUntilChanged()
        .drop(1)
        .debounce(500)
        .collect { runCatching { widgetUpdater.updateAll() } }
    }
  }
}
