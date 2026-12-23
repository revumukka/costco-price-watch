package com.revanthmukka.costcopricewatch.ui.adjustments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.revanthmukka.costcopricewatch.data.db.AdjustmentRow
import com.revanthmukka.costcopricewatch.data.repo.AdjustmentRepository
import com.revanthmukka.costcopricewatch.data.repo.DashboardSummary
import com.revanthmukka.costcopricewatch.data.repo.ReceiptRepository
import com.revanthmukka.costcopricewatch.data.settings.SettingsRepository
import com.revanthmukka.costcopricewatch.data.settings.SyncStatus
import com.revanthmukka.costcopricewatch.domain.Money
import com.revanthmukka.costcopricewatch.work.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class AdjustmentsUiState(
  val loading: Boolean = true,
  val rows: List<AdjustmentRow> = emptyList(),
  val summary: DashboardSummary = DashboardSummary(0, 0, 0, 0, null),
  val today: LocalDate = LocalDate.now(),
  val expiringSoonDays: Int = 5,
  val syncing: Boolean = false,
  val syncStatus: SyncStatus = SyncStatus(),
  val receiptCount: Int = 0,
)

sealed interface AdjustmentsEvent {
  data class Resolved(
    val id: Long,
    val message: String,
  ) : AdjustmentsEvent
}

@HiltViewModel
class AdjustmentsViewModel
  @Inject
  constructor(
    private val adjustments: AdjustmentRepository,
    receipts: ReceiptRepository,
    settings: SettingsRepository,
    private val scheduler: SyncScheduler,
    private val clock: Clock,
  ) : ViewModel() {
    private val events = Channel<AdjustmentsEvent>(Channel.BUFFERED)
    val eventFlow: Flow<AdjustmentsEvent> = events.receiveAsFlow()

    val state: StateFlow<AdjustmentsUiState> =
      combine(
        adjustments.observeBestOpen(),
        settings.settings,
        settings.syncStatus,
        scheduler.observeSyncRunning(),
        receipts.observeCount(),
      ) { rows, prefs, status, syncing, count ->
        val today = LocalDate.now(clock)
        AdjustmentsUiState(
          loading = false,
          rows = rows,
          summary = AdjustmentRepository.summarize(rows, today, prefs.expiringSoonDays),
          today = today,
          expiringSoonDays = prefs.expiringSoonDays,
          syncing = syncing,
          syncStatus = status,
          receiptCount = count,
        )
      }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AdjustmentsUiState())

    fun refresh() = scheduler.syncNow()

    fun markAdjusted(
      row: AdjustmentRow,
      refundCents: Long,
    ) {
      viewModelScope.launch {
        adjustments.markAdjusted(row.id, refundCents)
        events.send(AdjustmentsEvent.Resolved(row.id, "Marked adjusted: ${Money.format(refundCents)} back"))
      }
    }

    fun dismiss(row: AdjustmentRow) {
      viewModelScope.launch {
        adjustments.dismiss(row.id)
        events.send(AdjustmentsEvent.Resolved(row.id, "Dismissed ${row.description.take(30)}"))
      }
    }

    fun undo(id: Long) {
      viewModelScope.launch { adjustments.reopen(id) }
    }
  }
