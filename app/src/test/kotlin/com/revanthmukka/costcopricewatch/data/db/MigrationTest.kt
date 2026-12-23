package com.revanthmukka.costcopricewatch.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Proves a v1.0.x database (schema 1) upgrades to v1.1.0 (schema 2) without losing anything: the
 * receipts, items, deals and adjustments survive, every old receipt belongs to the new default
 * "Primary" account, and Room validates the result against the exported 2.json.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MigrationTest {
  @get:Rule
  val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

  private val name = "migration-test.db"

  @Test
  fun v1_data_survives_upgrade_to_v2_under_primary_account() {
    helper.createDatabase(name, 1).use { db ->
      db.execSQL(
        "INSERT INTO receipts (id, barcode, purchaseDate, warehouseName, warehouseNumber, channel, source, subtotalCents, " +
          "totalCents, dedupKey, createdAt) VALUES (7, '21134300501862412011', '2026-12-01', 'MAIN STREET', '1001', " +
          "'warehouse', 'costco_sync', 4598, 4875, 'barcode:21134300501862412011', 1764600000000)",
      )
      db.execSQL(
        "INSERT INTO receipt_items (id, receiptId, itemNumber, description, qty, unitPriceCents, instantSavingsCents, " +
          "netUnitCents, expiresOn) VALUES (70, 7, '1648200', 'HUGGIES PLUS SZ4', 1, 4599, 0, 4599, '2026-12-31')",
      )
      db.execSQL(
        "INSERT INTO deals (id, itemNumber, itemName, source, promoType, discountCents, promoPriceCents, promoStart, promoEnd, " +
          "quantityLimit, sourceUrl, notes, matchMode, matchKeywords, dedupKey, fetchedAt, ocrText) VALUES (3, '1648200', " +
          "'Huggies', 'coupon_book', 'AMOUNT_OFF', 1000, NULL, '2026-12-01', '2026-12-28', NULL, '', '', 'EXACT', '', 'd3', " +
          "1764600000000, '')",
      )
      db.execSQL(
        "INSERT INTO adjustments (id, receiptItemId, dealId, savingsPerUnitCents, totalSavingsCents, estimatedSaleCents, status, " +
          "matchType, supersededById, actualRefundCents, resolvedAt, createdAt, updatedAt) VALUES (5, 70, 3, 1000, 1000, 3599, " +
          "'ADJUSTED', 'EXACT', NULL, 1000, 1764700000000, 1764600000000, 1764700000000)",
      )
    }

    val db = helper.runMigrationsAndValidate(name, 2, true, MIGRATION_1_2)

    db.query("SELECT accountId, alsoSeenIn, membershipNumber, totalCents FROM receipts WHERE id = 7").use { c ->
      c.moveToFirst()
      assertEquals(AccountEntity.DEFAULT_ID, c.getLong(0))
      assertEquals("", c.getString(1))
      assertEquals("", c.getString(2))
      assertEquals(4875L, c.getLong(3))
    }
    db.query("SELECT id, label, role, sortOrder FROM accounts").use { c ->
      assertEquals(1, c.count)
      c.moveToFirst()
      assertEquals(1L, c.getLong(0))
      assertEquals("Primary", c.getString(1))
      assertEquals("PRIMARY", c.getString(2))
      assertEquals(0, c.getInt(3))
    }
    db.query("SELECT COUNT(*) FROM receipt_items WHERE receiptId = 7").use { c ->
      c.moveToFirst()
      assertEquals(1, c.getInt(0))
    }
    db.query("SELECT status, actualRefundCents FROM adjustments WHERE id = 5").use { c ->
      c.moveToFirst()
      assertEquals("ADJUSTED", c.getString(0))
      assertEquals(1000L, c.getLong(1))
    }
    db.query("SELECT COUNT(*) FROM deals").use { c ->
      c.moveToFirst()
      assertEquals(1, c.getInt(0))
    }
    // New receipts without an explicit owner still default to Primary.
    db.execSQL(
      "INSERT INTO receipts (barcode, purchaseDate, warehouseName, warehouseNumber, channel, source, dedupKey, createdAt) " +
        "VALUES ('', '2026-12-05', 'X', '1', 'warehouse', 'manual', 'k2', 0)",
    )
    db.query("SELECT accountId FROM receipts WHERE dedupKey = 'k2'").use { c ->
      c.moveToFirst()
      assertEquals(AccountEntity.DEFAULT_ID, c.getLong(0))
    }
    db.close()
  }
}
