package com.revanthmukka.costcopricewatch.ui.sync

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.revanthmukka.costcopricewatch.data.db.ReceiptSources
import com.revanthmukka.costcopricewatch.data.repo.ReceiptRepository
import com.revanthmukka.costcopricewatch.data.settings.SettingsRepository
import com.revanthmukka.costcopricewatch.ui.common.DocumentReader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

sealed interface SyncPhase {
  data object Browsing : SyncPhase

  data class Importing(
    val message: String,
    val progress: Float?,
  ) : SyncPhase

  data class Done(
    val message: String,
  ) : SyncPhase

  data class Failed(
    val message: String,
  ) : SyncPhase
}

data class CostcoSyncState(
  val signedIn: Boolean = false,
  val onCostcoHost: Boolean = false,
  val phase: SyncPhase = SyncPhase.Browsing,
  val received: Int = 0,
  val log: List<String> = emptyList(),
  val hasRawExport: Boolean = false,
)

@HiltViewModel
class CostcoSyncViewModel
  @Inject
  constructor(
    private val receipts: ReceiptRepository,
    private val settings: SettingsRepository,
    private val documents: DocumentReader,
    private val clock: Clock,
  ) : ViewModel() {
    private val _state = MutableStateFlow(CostcoSyncState())
    val state: StateFlow<CostcoSyncState> = _state

    /** One-shot requests for the WebView (evaluate the importer script). */
    private val scripts = Channel<String>(Channel.CONFLATED)
    val scriptFlow = scripts.receiveAsFlow()

    /** One-shot navigation requests (open Orders & Purchases so the site makes its own API call). */
    private val navigations = Channel<String>(Channel.CONFLATED)
    val navigationFlow = navigations.receiveAsFlow()

    private var retryAfterNavigation = false
    private var lastDiag: JsonElement? = null
    private val logLines = ArrayDeque<String>()

    private val collected = mutableListOf<JsonElement>()
    private var lastExport: String? = null
    private var lastMessageAt = 0L
    private var watchdog: Job? = null

    /** [pageLoaded] is true for real page loads / history changes, false for the periodic session probe. */
    fun onPage(
      host: String?,
      signedIn: Boolean,
      pageLoaded: Boolean = false,
    ) {
      _state.update { it.copy(onCostcoHost = host == BridgeProtocol.ALLOWED_HOST, signedIn = signedIn) }
      if (pageLoaded && retryAfterNavigation && host == BridgeProtocol.ALLOWED_HOST && _state.value.phase is SyncPhase.Importing) {
        retryAfterNavigation = false
        viewModelScope.launch {
          lastMessageAt = System.currentTimeMillis()
          delay(NAVIGATION_SETTLE_MS) // let the Orders page start its own API calls
          val template = documents.asset("costco_receipts.js")
          scripts.send(BridgeProtocol.script(template, settings.current().receiptLookbackMonths, attempt = 2))
        }
      }
    }

    fun startImport() {
      val phase = _state.value.phase
      if (phase is SyncPhase.Importing) return
      viewModelScope.launch {
        collected.clear()
        retryAfterNavigation = false
        lastDiag = null
        _state.update { it.copy(phase = SyncPhase.Importing("Starting…", null), received = 0, log = emptyList()) }
        val template = documents.asset("costco_receipts.js")
        lastMessageAt = 0L
        scripts.send(BridgeProtocol.script(template, settings.current().receiptLookbackMonths))
        startWatchdog()
      }
    }

    /** Never leave the user staring at a spinner if the page stops answering. */
    private fun startWatchdog() {
      watchdog?.cancel()
      val started = System.currentTimeMillis()
      watchdog =
        viewModelScope.launch {
          while (_state.value.phase is SyncPhase.Importing) {
            delay(WATCHDOG_TICK_MS)
            val now = System.currentTimeMillis()
            val silentFor = now - (if (lastMessageAt == 0L) started else lastMessageAt)
            val limit = if (lastMessageAt == 0L) FIRST_MESSAGE_TIMEOUT_MS else INACTIVITY_TIMEOUT_MS
            if (_state.value.phase is SyncPhase.Importing && silentFor > limit && lastExport == null) {
              if (collected.isNotEmpty()) {
                finish("The Costco page stopped responding.")
              } else {
                _state.update {
                  it.copy(
                    phase =
                      SyncPhase.Failed(
                        "The Costco page didn't respond. Make sure you're on www.costco.com and signed in, then try again.",
                      ),
                  )
                }
              }
              break
            }
          }
        }
    }

    fun onBridgeMessage(raw: String) {
      lastMessageAt = System.currentTimeMillis()
      when (val msg = BridgeProtocol.parse(raw)) {
        null -> Unit
        is BridgeMessage.Progress ->
          _state.update {
            it.copy(phase = SyncPhase.Importing(msg.message, if (msg.steps > 0) msg.step.toFloat() / msg.steps else null))
          }
        is BridgeMessage.Receipts -> {
          collected += msg.receipts
          _state.update { it.copy(received = collected.size) }
        }
        is BridgeMessage.Log -> {
          logLines.addLast(msg.message.take(200))
          while (logLines.size > 20) logLines.removeFirst()
          _state.update { it.copy(log = (it.log + msg.message).takeLast(20)) }
        }
        is BridgeMessage.Diag -> lastDiag = msg.data
        is BridgeMessage.Navigate -> {
          retryAfterNavigation = true
          _state.update { it.copy(phase = SyncPhase.Importing("Opening your Costco orders…", null)) }
          viewModelScope.launch { navigations.send(msg.url) }
        }
        is BridgeMessage.Error -> {
          // Keep whatever arrived before the failure so the user does not lose it.
          if (collected.isNotEmpty()) {
            finish(BridgeProtocol.friendlyError(msg.message))
          } else {
            _state.update { it.copy(phase = SyncPhase.Failed(BridgeProtocol.friendlyError(msg.message))) }
          }
        }
        is BridgeMessage.Done -> finish(null, msg.detailFailures)
      }
    }

    private fun finish(
      errorNote: String?,
      detailFailures: Int = 0,
    ) {
      watchdog?.cancel()
      val payload = BridgeProtocol.wrap(collected.toList())
      lastExport = payload
      _state.update { it.copy(phase = SyncPhase.Importing("Saving receipts…", 1f), hasRawExport = true) }
      viewModelScope.launch {
        try {
          val summary = receipts.importJson(payload, ReceiptSources.COSTCO_SYNC)
          val extra =
            buildString {
              if (detailFailures > 0) append(" $detailFailures receipt(s) had no item details.")
              if (errorNote != null) append(" Stopped early: ").append(errorNote)
            }
          val message = summary.message + extra
          settings.recordReceiptSync(message, Instant.now(clock))
          _state.update { it.copy(phase = SyncPhase.Done(message)) }
        } catch (e: CancellationException) {
          throw e
        } catch (
          @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
          _state.update { it.copy(phase = SyncPhase.Failed("Couldn't read the receipts Costco returned: ${e.message?.take(200)}")) }
        }
      }
    }

    fun reset() {
      watchdog?.cancel()
      lastExport = null
      _state.update { it.copy(phase = SyncPhase.Browsing, hasRawExport = false) }
    }

    /**
     * Privacy-safe diagnostics for bug reports: storage key names (no values), which strategies ran,
     * HTTP codes, GraphQL error snippets, app and WebView versions. Never tokens, cookies, email or names.
     */
    fun diagnostics(
      appVersion: String,
      webViewVersion: String,
      features: Map<String, Boolean>,
    ): String =
      kotlinx.serialization.json
        .buildJsonObject {
          put("app", JsonPrimitive(appVersion))
          put("webView", JsonPrimitive(webViewVersion))
          put("android", JsonPrimitive(android.os.Build.VERSION.SDK_INT))
          put("features", kotlinx.serialization.json.JsonObject(features.mapValues { JsonPrimitive(it.value) }))
          put("phase", JsonPrimitive(_state.value.phase.javaClass.simpleName))
          put("onCostcoHost", JsonPrimitive(_state.value.onCostcoHost))
          put("pageLooksSignedIn", JsonPrimitive(_state.value.signedIn))
          put("receiptsReceived", JsonPrimitive(_state.value.received))
          put("importer", lastDiag ?: JsonPrimitive("none yet (run Import receipts first)"))
          put("log", kotlinx.serialization.json.JsonArray(logLines.map { JsonPrimitive(it) }))
        }.toString()

    private companion object {
      const val NAVIGATION_SETTLE_MS = 2_500L
      const val WATCHDOG_TICK_MS = 2_000L
      const val FIRST_MESSAGE_TIMEOUT_MS = 20_000L
      const val INACTIVITY_TIMEOUT_MS = 120_000L
    }

    /** Saves the raw JSON from the last sync (handy when Costco changes its format). */
    fun saveRawExport(uri: Uri) {
      val text = lastExport ?: return
      viewModelScope.launch { runCatching { documents.writeText(uri, text) } }
    }
  }
