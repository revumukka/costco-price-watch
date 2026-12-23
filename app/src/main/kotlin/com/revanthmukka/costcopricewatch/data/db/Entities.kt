package com.revanthmukka.costcopricewatch.data.db

import androidx.room.ColumnInfo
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

enum class MembershipRole(
  val label: String,
) {
  PRIMARY("Primary member"),
  HOUSEHOLD("Household member"),
  BUSINESS_ADDON("Business add-on"),
}

/** One costco.com login (primary member, household card, business add-on...). */
@Entity(tableName = "accounts")
data class AccountEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val label: String,
  val colorIndex: Int,
  val role: MembershipRole?,
  val sortOrder: Int,
  /** Card number (or its last digits) used to decide which login owns a shared receipt. */
  val membershipNumber: String = "",
  val lastSyncAt: Instant? = null,
  val lastSyncOk: Boolean = true,
  val lastSyncMessage: String = "",
  val lastReminderAt: Instant? = null,
  val createdAt: Instant,
) {
  val initial: String get() = label.trim().firstOrNull()?.uppercase() ?: "?"

  companion object {
    const val DEFAULT_ID = 1L
  }
}

@Entity(
  tableName = "receipts",
  indices = [Index(value = ["dedupKey"], unique = true), Index("purchaseDate"), Index("accountId")],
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
  /** Account (costco.com login) the receipt belongs to; v1 data migrates to the default "Primary". */
  @ColumnInfo(defaultValue = "1") val accountId: Long = AccountEntity.DEFAULT_ID,
  /** Other accounts whose sync returned the same receipt, comma separated. */
  @ColumnInfo(defaultValue = "") val alsoSeenIn: String = "",
  /** Membership card on the receipt payload, when Costco exposes it. */
  @ColumnInfo(defaultValue = "") val membershipNumber: String = "",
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
