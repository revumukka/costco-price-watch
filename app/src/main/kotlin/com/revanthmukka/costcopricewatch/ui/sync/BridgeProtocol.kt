package com.revanthmukka.costcopricewatch.ui.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Messages posted by assets/costco_receipts.js through the origin-restricted bridge. */
sealed interface BridgeMessage {
  data class Progress(
    val message: String,
    val step: Int,
    val steps: Int,
  ) : BridgeMessage

  data class Receipts(
    val receipts: List<JsonElement>,
  ) : BridgeMessage

  data class Log(
    val message: String,
  ) : BridgeMessage

  data class Done(
    val count: Int,
    val detailFailures: Int,
  ) : BridgeMessage

  data class Error(
    val message: String,
  ) : BridgeMessage
}

object BridgeProtocol {
  const val BRIDGE_NAME = "CostcoPriceWatchBridge"
  const val ALLOWED_ORIGIN = "https://www.costco.com"
  const val ALLOWED_HOST = "www.costco.com"
  const val SIGN_IN_URL = "https://www.costco.com/LogonForm"
  const val ORDERS_URL = "https://www.costco.com/OrderStatusCmd"

  /** Evaluated on every costco.com page to see whether the user has a session. */
  const val SESSION_PROBE = "(function(){try{return !!localStorage.getItem('idToken');}catch(e){return false;}})()"

  private val json = Json { ignoreUnknownKeys = true }

  fun parse(raw: String): BridgeMessage? {
    val obj = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null

    fun str(key: String) = obj[key]?.jsonPrimitive?.contentOrNull.orEmpty()

    fun int(key: String) = obj[key]?.jsonPrimitive?.intOrNull ?: 0
    return when (str("type")) {
      "progress" -> BridgeMessage.Progress(str("message"), int("step"), int("steps"))
      "receipts" -> BridgeMessage.Receipts((obj["receipts"] as? JsonArray)?.toList().orEmpty())
      "log" -> BridgeMessage.Log(str("message"))
      "done" -> BridgeMessage.Done(int("count"), int("detailFailures"))
      "error" -> BridgeMessage.Error(str("message"))
      else -> null
    }
  }

  /** Wraps collected receipts in the GraphQL shape that [ReceiptJsonParser] accepts. */
  fun wrap(receipts: List<JsonElement>): String =
    buildJsonObject {
      put(
        "data",
        buildJsonObject {
          put("receiptsWithCounts", buildJsonObject { put("receipts", JsonArray(receipts)) })
        },
      )
      put("exportedBy", "Costco Price Watch")
    }.toString()

  /** Turns importer error codes into plain-language guidance. */
  fun friendlyError(message: String): String =
    when {
      message.startsWith("NOT_SIGNED_IN") ->
        "You're not signed in yet. Sign in to costco.com above, then tap Import receipts."
      message.startsWith("AUTH_EXPIRED") ->
        "Your Costco session expired. Sign in again, then retry the import."
      message.startsWith("BUSY") -> "An import is already running."
      message.contains("Failed to fetch", ignoreCase = true) || message.contains("NetworkError", ignoreCase = true) ->
        "Couldn't reach Costco's receipts service. Check your connection and try again."
      message.startsWith("SHAPE") || message.startsWith("GRAPHQL") || message.startsWith("BAD_RESPONSE") ->
        "Costco's receipts service answered in an unexpected way, so it may have changed. " +
          "You can still import a receipts .json file from the Receipts tab. Details: ${message.take(220)}"
      else -> "Import failed: ${message.take(240)}"
    }

  fun script(
    template: String,
    lookbackMonths: Int,
  ): String = template.replace("__LOOKBACK_MONTHS__", lookbackMonths.coerceIn(1, 24).toString())
}
