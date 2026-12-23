package com.revanthmukka.costcopricewatch.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.revanthmukka.costcopricewatch.domain.AdjustmentStatus
import com.revanthmukka.costcopricewatch.domain.MatchMode
import com.revanthmukka.costcopricewatch.domain.MatchType
import com.revanthmukka.costcopricewatch.domain.PromoType
import java.time.Instant
import java.time.LocalDate

object ReceiptSources {
  const val COSTCO_SYNC = "costco_sync"
  const val JSON_IMPORT = "json_import"
  const val MANUAL = "manual"
}

@Entity(
  tableName = "receipts",
  indices = [Index(value = ["dedupKey"], unique = true), Index("purchaseDate")],
)
data class ReceiptEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val barcode: String,
  val purchaseDate: LocalDate,
  val warehouseName: String,
  val warehouseNumber: String,
  val channel: String,
  val source: String,
  val subtotalCents: Long?,
  val totalCents: Long?,
  val dedupKey: String,
  val createdAt: Instant,
)

@Entity(
  tableName = "receipt_items",
  foreignKeys = [
    ForeignKey(
      entity = ReceiptEntity::class,
      parentColumns = ["id"],
      childColumns = ["receiptId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index("receiptId"), Index("itemNumber")],
)
data class ReceiptItemEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val receiptId: Long,
  val itemNumber: String,
  val description: String,
  val qty: Int,
  val unitPriceCents: Long,
  /** Per-unit instant savings already applied at the register. */
  val instantSavingsCents: Long,
  val netUnitCents: Long,
  val expiresOn: LocalDate,
)

@Entity(
  tableName = "deals",
  indices = [Index(value = ["dedupKey"], unique = true), Index("itemNumber"), Index("promoEnd")],
)
data class DealEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  /** Digits for exact deals, "VAR" for keyword ("Item numbers vary") deals. */
  val itemNumber: String,
  val itemName: String,
  val source: String,
  val promoType: PromoType,
  val discountCents: Long?,
  val promoPriceCents: Long?,
  val promoStart: LocalDate,
  val promoEnd: LocalDate?,
  val quantityLimit: Int?,
  val sourceUrl: String,
  val notes: String,
  val matchMode: MatchMode,
  /** Comma-separated lowercase keywords for KEYWORD deals. */
  val matchKeywords: String,
  val dedupKey: String,
  val fetchedAt: Instant,
  /** Full OCR text of the coupon card (the display title is a cleaned version of it). */
  val ocrText: String = "",
)

@Entity(
  tableName = "adjustments",
  foreignKeys = [
    ForeignKey(
      entity = ReceiptItemEntity::class,
      parentColumns = ["id"],
      childColumns = ["receiptItemId"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = DealEntity::class,
      parentColumns = ["id"],
      childColumns = ["dealId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["receiptItemId", "dealId"], unique = true),
    Index("dealId"),
    Index("status"),
    Index("supersededById"),
  ],
)
data class AdjustmentEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val receiptItemId: Long,
  val dealId: Long,
  val savingsPerUnitCents: Long,
  val totalSavingsCents: Long,
  val estimatedSaleCents: Long?,
  val status: AdjustmentStatus,
  val matchType: MatchType,
  /** Set when this suggestion was auto-dismissed because another one for the same item was resolved. */
  val supersededById: Long? = null,
  val actualRefundCents: Long? = null,
  val resolvedAt: Instant? = null,
  val createdAt: Instant,
  val updatedAt: Instant,
)

/** Each coupon page image is OCR'd once; the row is written in the same transaction as its deals. */
@Entity(tableName = "coupon_pages", indices = [Index("postUrl")])
data class CouponPageEntity(
  @PrimaryKey val pageUrl: String,
  val postUrl: String,
  val postTitle: String,
  val promoStart: LocalDate?,
  val promoEnd: LocalDate?,
  val source: String,
  val ocrText: String,
  val dealsExtracted: Int,
  val scannedAt: Instant,
)
