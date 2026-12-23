package com.revanthmukka.costcopricewatch.ui.receipts

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.revanthmukka.costcopricewatch.data.db.ReceiptSources
import com.revanthmukka.costcopricewatch.data.db.ReceiptSummary
import com.revanthmukka.costcopricewatch.data.db.ReceiptWithItems
import com.revanthmukka.costcopricewatch.data.repo.ReceiptRepository
import com.revanthmukka.costcopricewatch.domain.ParsedReceiptItem
import com.revanthmukka.costcopricewatch.ui.common.DocumentReader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class ReceiptListState(
  val loading: Boolean = true,
  val receipts: List<ReceiptSummary> = emptyList(),
)

@HiltViewModel
class ReceiptsViewModel
  @Inject
  constructor(
    private val repo: ReceiptRepository,
    private val reader: DocumentReader,
    private val savedState: SavedStateHandle,
    private val clock: Clock,
  ) : ViewModel() {
    private val messages = Channel<String>(Channel.BUFFERED)
    val messageFlow: Flow<String> = messages.receiveAsFlow()

    val today: LocalDate get() = LocalDate.now(clock)

    private val _importing = MutableStateFlow(false)
    val importing: StateFlow<Boolean> = _importing

    val list: StateFlow<ReceiptListState> =
      repo
        .observeSummaries()
        .map { ReceiptListState(false, it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReceiptListState())

    val selectedId: StateFlow<Long?> = savedState.getStateFlow(KEY_SELECTED, null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val detail: StateFlow<ReceiptWithItems?> =
      selectedId
        .flatMapLatest { id -> if (id == null) flowOf(null) else repo.observeReceipt(id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun select(id: Long?) {
      savedState[KEY_SELECTED] = id
    }

    fun importFile(
      uri: Uri,
      onRead: () -> Unit = {},
    ) {
      viewModelScope.launch {
        val text =
          try {
            reader.readText(uri)
          } catch (e: CancellationException) {
            throw e
          } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
          ) {
            messages.send("Import failed: ${e.message ?: e.javaClass.simpleName}")
            return@launch
          } finally {
            onRead()
          }
        importText(text)
      }
    }

    /** Imports receipts JSON text (picked file, dropped file or dropped text). */
    fun importText(text: String) {
      viewModelScope.launch {
        _importing.value = true
        try {
          val summary = repo.importJson(text, ReceiptSources.JSON_IMPORT)
          val warning = summary.warnings.firstOrNull()?.let { " $it" }.orEmpty()
          messages.send(summary.message + warning)
        } catch (e: CancellationException) {
          throw e
        } catch (
          @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
          messages.send("Import failed: ${e.message ?: e.javaClass.simpleName}")
        } finally {
          _importing.value = false
        }
      }
    }

    fun deleteReceipt(id: Long) {
      viewModelScope.launch {
        repo.deleteReceipt(id)
        if (selectedId.value == id) select(null)
        messages.send("Receipt deleted")
      }
    }

    fun deleteItem(id: Long) {
      viewModelScope.launch { repo.deleteItem(id) }
    }

    fun addItem(
      receipt: ReceiptWithItems,
      item: ParsedReceiptItem,
    ) {
      viewModelScope.launch {
        repo.addItem(receipt.receipt.id, receipt.receipt.purchaseDate, item)
        messages.send("Item added")
      }
    }

    private companion object {
      const val KEY_SELECTED = "selected_receipt"
    }
  }
