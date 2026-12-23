package com.revanthmukka.costcopricewatch.data.repo

import com.revanthmukka.costcopricewatch.BuildConfig
import com.revanthmukka.costcopricewatch.data.db.AppDatabase
import com.revanthmukka.costcopricewatch.domain.AdjustmentStatus
import com.revanthmukka.costcopricewatch.domain.DealSources
import com.revanthmukka.costcopricewatch.domain.account.ReceiptOwnership
import com.revanthmukka.costcopricewatch.domain.export.ExportAccount
import com.revanthmukka.costcopricewatch.domain.export.ExportBundle
import com.revanthmukka.costcopricewatch.domain.export.ExportCodec
import com.revanthmukka.costcopricewatch.domain.export.ExportDeal
import com.revanthmukka.costcopricewatch.domain.export.ExportItem
import com.revanthmukka.costcopricewatch.domain.export.ExportPurchase
import com.revanthmukka.costcopricewatch.domain.export.ExportResolution
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Writes everything the user saved into the store-neutral Price Track export format. */
@Singleton
class ExportRepository
  @Inject
  constructor(
    private val db: AppDatabase,
    private val clock: Clock,
  ) {
    suspend fun buildBundle(): ExportBundle {
      val receipts = db.receiptDao().allWithItems()
      val orderIdByReceipt = receipts.associate { it.receipt.id to it.receipt.orderId() }
      val history =
        db.adjustmentDao().observeHistory().first().mapNotNull { row ->
          val orderId = orderIdByReceipt[row.receiptId] ?: return@mapNotNull null
          ExportResolution(
            store = STORE,
            orderId = orderId,
            productId = row.itemNumber,
            status = if (row.status == AdjustmentStatus.ADJUSTED) "ADJUSTED" else "DISMISSED",
            refundCents = row.actualRefundCents,
            savingsCents = row.totalSavingsCents,
            resolvedAt = row.resolvedAt?.toString(),
            dealTitle = row.dealTitle,
          )
        }
      return ExportBundle(
        exportedAt = Instant.now(clock).toString(),
        app = "Costco Price Watch ${BuildConfig.VERSION_NAME}",
        accounts =
          db.accountDao().all().map { a ->
            ExportAccount(a.id, STORE, a.label, a.role?.name, a.colorIndex, a.sortOrder, a.membershipNumber)
          },
        purchases =
          receipts.map { r ->
            val e = r.receipt
            ExportPurchase(
              store = STORE,
              accountId = e.accountId,
              orderId = e.orderId(),
              purchaseDate = e.purchaseDate.toString(),
              location = e.warehouseName,
              locationNumber = e.warehouseNumber,
              totalCents = e.totalCents,
              source = e.source,
              alsoSeenIn = ReceiptOwnership.decodeSeen(e.alsoSeenIn).sorted(),
              items =
                r.items.map { i ->
                  ExportItem(i.itemNumber, "costco_item", i.description, i.qty, i.unitPriceCents, i.instantSavingsCents, i.netUnitCents)
                },
            )
          },
        history = history,
        manualDeals =
          db.dealDao().all().filter { it.source == DealSources.MANUAL }.map { d ->
            ExportDeal(
              store = STORE,
              productId = d.itemNumber,
              name = d.itemName,
              promoType = d.promoType.name,
              discountCents = d.discountCents,
              promoPriceCents = d.promoPriceCents,
              start = d.promoStart.toString(),
              end = d.promoEnd?.toString(),
              quantityLimit = d.quantityLimit,
              notes = d.notes,
            )
          },
      )
    }

    suspend fun exportJson(): String = ExportCodec.encode(buildBundle())

    private fun com.revanthmukka.costcopricewatch.data.db.ReceiptEntity.orderId(): String = barcode.ifBlank { dedupKey }

    private companion object {
      const val STORE = "costco"
    }
  }
