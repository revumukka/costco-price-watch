package com.revanthmukka.costcopricewatch.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.revanthmukka.costcopricewatch.R
import com.revanthmukka.costcopricewatch.data.db.AdjustmentRow
import com.revanthmukka.costcopricewatch.data.repo.AdjustmentRepository
import com.revanthmukka.costcopricewatch.domain.AdjustmentStatus
import com.revanthmukka.costcopricewatch.domain.Money
import com.revanthmukka.costcopricewatch.ui.common.AnimatedMoney
import com.revanthmukka.costcopricewatch.ui.common.EmptyState
import com.revanthmukka.costcopricewatch.ui.common.Pill
import com.revanthmukka.costcopricewatch.ui.common.compact
import com.revanthmukka.costcopricewatch.ui.theme.AppTheme
import com.revanthmukka.costcopricewatch.ui.theme.MoneyTextStyle
import com.revanthmukka.costcopricewatch.ui.theme.Spacing
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZoneId
import javax.inject.Inject

data class HistoryUiState(
  val loading: Boolean = true,
  val rows: List<AdjustmentRow> = emptyList(),
  val lifetimeCents: Long = 0,
)

@HiltViewModel
class HistoryViewModel
  @Inject
  constructor(
    private val repo: AdjustmentRepository,
  ) : ViewModel() {
    private val messages = Channel<String>(Channel.BUFFERED)
    val messageFlow = messages.receiveAsFlow()

    val state: StateFlow<HistoryUiState> =
      combine(repo.observeHistory(), repo.observeLifetimeSaved()) { rows, total -> HistoryUiState(false, rows, total) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun reopen(row: AdjustmentRow) {
      viewModelScope.launch {
        repo.reopen(row.id)
        messages.send("Reopened ${row.description.take(30)}")
      }
    }
  }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
  snackbar: SnackbarHostState,
  viewModel: HistoryViewModel = hiltViewModel(),
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  LaunchedEffect(viewModel) { viewModel.messageFlow.collect { snackbar.showSnackbar(it) } }
  Scaffold(
    snackbarHost = { SnackbarHost(snackbar) },
    topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_history)) }) },
  ) { padding ->
    LazyVerticalGrid(
      columns = GridCells.Adaptive(Spacing.cardMinWidth),
      modifier = Modifier.fillMaxSize().padding(padding),
      contentPadding = PaddingValues(Spacing.lg),
      horizontalArrangement = Arrangement.spacedBy(Spacing.md),
      verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
      item(span = { GridItemSpan(maxLineSpan) }, key = "total") {
        Surface(
          color = AppTheme.extended.savingsContainer,
          contentColor = AppTheme.extended.onSavingsContainer,
          shape = MaterialTheme.shapes.large,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(Modifier.padding(Spacing.xl)) {
            Text(stringResource(R.string.lifetime_saved), style = MaterialTheme.typography.titleMedium)
            AnimatedMoney(state.lifetimeCents, MaterialTheme.typography.displaySmall)
          }
        }
      }
      if (!state.loading && state.rows.isEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
          EmptyState(
            illustration = R.drawable.illus_tag,
            title = stringResource(R.string.empty_history_title),
            body = stringResource(R.string.empty_history_body),
          )
        }
      }
      items(state.rows, key = { it.id }) { row -> HistoryCard(row, onReopen = { viewModel.reopen(row) }, Modifier.animateItem()) }
    }
  }
}

@Composable
private fun HistoryCard(
  row: AdjustmentRow,
  onReopen: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val adjusted = row.status == AdjustmentStatus.ADJUSTED
  OutlinedCard(modifier.fillMaxWidth()) {
    Column(Modifier.padding(Spacing.lg)) {
      Row(verticalAlignment = Alignment.Top) {
        Text(row.description, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Pill(
          stringResource(if (adjusted) R.string.status_adjusted else R.string.status_dismissed),
          if (adjusted) AppTheme.extended.savingsContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
          if (adjusted) AppTheme.extended.onSavingsContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Text(
        "#${row.itemNumber} · ${row.purchaseDate.compact()}" +
          (row.resolvedAt?.let { " · " + it.atZone(ZoneId.systemDefault()).toLocalDate().compact() } ?: ""),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(Modifier.fillMaxWidth().padding(top = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        Text(
          if (adjusted) {
            stringResource(R.string.refunded_amount, Money.format(row.actualRefundCents ?: 0))
          } else {
            stringResource(R.string.would_have_saved, Money.format(row.totalSavingsCents))
          },
          style = MaterialTheme.typography.bodyLarge.merge(MoneyTextStyle),
          color = if (adjusted) AppTheme.extended.savings else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        OutlinedButton(onClick = onReopen) { Text(stringResource(R.string.action_reopen)) }
      }
    }
  }
}
