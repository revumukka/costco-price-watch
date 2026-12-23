package com.revanthmukka.costcopricewatch.data.repo

import androidx.room.withTransaction
import com.revanthmukka.costcopricewatch.data.db.AppDatabase
import com.revanthmukka.costcopricewatch.data.db.ReceiptEntity
import com.revanthmukka.costcopricewatch.data.db.ReceiptItemEntity
import com.revanthmukka.costcopricewatch.data.db.ReceiptSummary
import com.revanthmukka.costcopricewatch.data.db.ReceiptWithItems
import com.revanthmukka.costcopricewatch.data.settings.SettingsRepository
import com.revanthmukka.costcopricewatch.domain.ParsedReceipt
import com.revanthmukka.costcopricewatch.domain.ParsedReceiptItem
import com.revanthmukka.costcopricewatch.domain.ReceiptParseResult
import com.revanthmukka.costcopricewatch.domain.receipt.ReceiptJsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

data class ImportSummary(
  val imported: Int,
  val duplicates: Int,
  val items: Int,
  val warnings: List<String>,
) {
  val message: String
    get() =
      buildString {
        append(if (imported == 1) "Imported 1 receipt" else "Imported $imported receipts")
        append(" ($items items)")
        if (duplicates > 0) append(", skipped $duplicates already saved")
        append('.')
      }
}

@Singleton
class ReceiptRepository
  @Inject
  constructor(
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    private val matching: MatchingEngine,
    private val clock: Clock,
  ) {
    private val dao get() = db.receiptDao()

    fun observeSummaries(): Flow<List<ReceiptSummary>> = dao.observeSummaries()

    fun observeReceipt(id: Long): Flow<ReceiptWithItems?> = dao.observeWithItems(id)

    fun observeCount(): Flow<Int> = dao.observeCount()

    /** Parses Costco GraphQL / exported JSON and imports it with de-duplication. */
    suspend fun importJson(
      raw: String,
      source: String,
    ): ImportSummary {
      val parsed = withContext(Dispatchers.Default) { ReceiptJsonParser.parse(raw, LocalDate.now(clock)) }
      return importParsed(parsed, source)
    }

    suspend fun importParsed(
      result: ReceiptParseResult,
      source: String,
    ): ImportSummary {
      val window = settings.current().windowDays.toLong()
      val now = Instant.now(clock)
      var imported = 0
      var duplicates = 0
      var items = 0
      db.withTransaction {
        for (receipt in result.receipts) {
          if (dao.findIdByDedupKey(receipt.dedupKey) != null) {
            duplicates++
            continue
          }
          insert(receipt, source, window, now)
          imported++
          items += receipt.items.size
        }
      }
      if (imported > 0) matching.recompute()
      val warnings = result.warnings + result.receipts.flatMap { it.warnings }
      return ImportSummary(imported, duplicates, items, warnings.distinct())
    }

    private suspend fun insert(
      receipt: ParsedReceipt,
      source: String,
      windowDays: Long,
      now: Instant,
    ): Long {
      val id =
        dao.insertReceipt(
          ReceiptEntity(
            barcode = receipt.barcode,
            purchaseDate = receipt.purchaseDate,
            warehouseName = receipt.warehouseName,
            warehouseNumber = receipt.warehouseNumber,
            channel = receipt.channel,
            source = source,
            subtotalCents = receipt.subtotalCents,
            totalCents = receipt.totalCents,
            dedupKey = receipt.dedupKey,
            createdAt = now,
          ),
        )
      val expires = receipt.purchaseDate.plusDays(windowDays)
      dao.insertItems(receipt.items.map { it.toEntity(id, expires) })
      return id
    }

    /** Manual receipt entry. Returns the new receipt id, or null if an identical receipt exists. */
    suspend fun addManual(
      purchaseDate: LocalDate,
      warehouseName: String,
      warehouseNumber: String,
      barcode: String,
      items: List<ParsedReceiptItem>,
    ): Long? {
      val receipt =
        ParsedReceipt(
          barcode = barcode.trim(),
          purchaseDate = purchaseDate,
          warehouseName = warehouseName.trim(),
          warehouseNumber = warehouseNumber.trim().trimStart('#'),
          channel = "warehouse",
          subtotalCents = null,
          totalCents = items.sumOf { it.netUnitCents * it.qty },
          items = items,
          warnings = emptyList(),
        )
      val window = settings.current().windowDays.toLong()
      val id =
        db.withTransaction {
          if (dao.findIdByDedupKey(receipt.dedupKey) != null) null else insert(receipt, "manual", window, Instant.now(clock))
        }
      if (id != null) matching.recompute()
      return id
    }

    suspend fun addItem(
      receiptId: Long,
      purchaseDate: LocalDate,
      item: ParsedReceiptItem,
    ) {
      val window = settings.current().windowDays.toLong()
      dao.insertItem(item.toEntity(receiptId, purchaseDate.plusDays(window)))
      matching.recompute()
    }

    suspend fun deleteReceipt(id: Long) {
      dao.deleteReceipt(id)
      matching.recompute()
    }

    suspend fun deleteItem(id: Long) {
      dao.deleteItem(id)
      matching.recompute()
    }

    private fun ParsedReceiptItem.toEntity(
      receiptId: Long,
      expires: LocalDate,
    ) = ReceiptItemEntity(
      receiptId = receiptId,
      itemNumber = itemNumber,
      description = description.ifBlank { "Item $itemNumber" },
      qty = qty,
      unitPriceCents = unitPriceCents,
      instantSavingsCents = instantSavingsCents,
      netUnitCents = netUnitCents,
      expiresOn = expires,
    )
  }
