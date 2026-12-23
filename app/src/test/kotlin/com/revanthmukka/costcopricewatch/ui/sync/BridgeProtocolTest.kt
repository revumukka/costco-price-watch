package com.revanthmukka.costcopricewatch.ui.sync

import com.revanthmukka.costcopricewatch.domain.receipt.ReceiptJsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class BridgeProtocolTest {
  @Test
  fun `parses every message type`() {
    assertEquals(BridgeMessage.Progress("Fetching", 2, 6), BridgeProtocol.parse("""{"type":"progress","message":"Fetching","step":2,"steps":6}"""))
    assertEquals(BridgeMessage.Done(12, 1), BridgeProtocol.parse("""{"type":"done","count":12,"detailFailures":1}"""))
    assertEquals(BridgeMessage.Error("AUTH_EXPIRED: x"), BridgeProtocol.parse("""{"type":"error","message":"AUTH_EXPIRED: x"}"""))
    val receipts = BridgeProtocol.parse("""{"type":"receipts","receipts":[{"a":1},{"b":2}]}""") as BridgeMessage.Receipts
    assertEquals(2, receipts.receipts.size)
    assertNull(BridgeProtocol.parse("not json"))
    assertNull(BridgeProtocol.parse("""{"type":"unknown"}"""))
  }

  @Test
  fun `wrapped receipts round trip through the receipt parser`() {
    val msg =
      BridgeProtocol.parse(
        """{"type":"receipts","receipts":[{"transactionDate":"2026-12-01","transactionBarcode":"21000100000002612010001",
          "warehouseName":"MAIN","warehouseNumber":"1001","itemArray":[{"itemNumber":"1648210","itemDescription01":"HUGGIES","unit":1,"amount":49.99}]}]}""",
      ) as BridgeMessage.Receipts
    val parsed = ReceiptJsonParser.parse(BridgeProtocol.wrap(msg.receipts), LocalDate.of(2026, 12, 23))
    assertEquals(1, parsed.receipts.size)
    assertEquals(4999L, parsed.receipts.single().items.single().unitPriceCents)
  }

  @Test
  fun `friendly errors explain what to do`() {
    assertTrue(BridgeProtocol.friendlyError("NOT_SIGNED_IN: no token").contains("not signed in"))
    assertTrue(BridgeProtocol.friendlyError("AUTH_EXPIRED: 401").contains("expired"))
    assertTrue(BridgeProtocol.friendlyError("SHAPE: missing").contains(".json"))
    assertTrue(BridgeProtocol.friendlyError("TypeError: Failed to fetch").contains("connection"))
  }

  @Test
  fun `importer script placeholder is filled and clamped`() {
    val template = File("src/main/assets/costco_receipts.js").readText()
    assertTrue(template.contains("__LOOKBACK_MONTHS__"))
    val script = BridgeProtocol.script(template, 99)
    assertFalse(script.contains("__LOOKBACK_MONTHS__"))
    assertTrue(script.contains("var LOOKBACK_MONTHS = 24;"))
    assertTrue(script.contains("ecom-api.costco.com/ebusiness/order/v1/orders/graphql"))
    assertTrue(script.contains("receiptsWithCounts"))
  }
}
