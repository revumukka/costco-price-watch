package com.revanthmukka.costcopricewatch.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.Instant
import java.time.LocalDate

class Converters {
  @TypeConverter
  fun localDateToString(value: LocalDate?): String? = value?.toString()

  @TypeConverter
  fun stringToLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

  @TypeConverter
  fun instantToLong(value: Instant?): Long? = value?.toEpochMilli()

  @TypeConverter
  fun longToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)
}

@Database(
  entities = [
    ReceiptEntity::class,
    ReceiptItemEntity::class,
    DealEntity::class,
    AdjustmentEntity::class,
    CouponPageEntity::class,
    AccountEntity::class,
  ],
  version = 2,
  exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
  abstract fun receiptDao(): ReceiptDao

  abstract fun dealDao(): DealDao

  abstract fun adjustmentDao(): AdjustmentDao

  abstract fun accountDao(): AccountDao

  companion object {
    const val NAME = "costco-price-watch.db"

    val MIGRATIONS = arrayOf(MIGRATION_1_2)

    /** Inserts the default "Primary" account (id 1) that pre-existing receipts belong to. */
    fun insertDefaultAccount(db: SupportSQLiteDatabase) {
      db.execSQL(
        "INSERT OR IGNORE INTO accounts (id, label, colorIndex, role, sortOrder, membershipNumber, lastSyncAt, " +
          "lastSyncOk, lastSyncMessage, lastReminderAt, createdAt) VALUES (1, 'Primary', 0, 'PRIMARY', 0, '', NULL, 1, '', NULL, ?)",
        arrayOf<Any>(System.currentTimeMillis()),
      )
    }
  }
}

/**
 * v1.0.x -> v1.1.0: adds the accounts table and receipts.accountId / alsoSeenIn / membershipNumber,
 * then creates the default "Primary" account so existing receipts (accountId DEFAULT 1) keep an owner.
 *
 * Written by hand with ALTER TABLE ... ADD COLUMN on purpose: an auto-migration would rebuild the
 * receipts table (copy, DROP, rename), and dropping a parent table can cascade into receipt_items
 * and adjustments. Adding columns in place never touches existing rows. Nothing is dropped.
 */
val MIGRATION_1_2 =
  object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
      db.execSQL(
        "CREATE TABLE IF NOT EXISTS `accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `label` TEXT NOT NULL, " +
          "`colorIndex` INTEGER NOT NULL, `role` TEXT, `sortOrder` INTEGER NOT NULL, `membershipNumber` TEXT NOT NULL, " +
          "`lastSyncAt` INTEGER, `lastSyncOk` INTEGER NOT NULL, `lastSyncMessage` TEXT NOT NULL, `lastReminderAt` INTEGER, " +
          "`createdAt` INTEGER NOT NULL)",
      )
      db.execSQL("ALTER TABLE `receipts` ADD COLUMN `accountId` INTEGER NOT NULL DEFAULT 1")
      db.execSQL("ALTER TABLE `receipts` ADD COLUMN `alsoSeenIn` TEXT NOT NULL DEFAULT ''")
      db.execSQL("ALTER TABLE `receipts` ADD COLUMN `membershipNumber` TEXT NOT NULL DEFAULT ''")
      db.execSQL("CREATE INDEX IF NOT EXISTS `index_receipts_accountId` ON `receipts` (`accountId`)")
      AppDatabase.insertDefaultAccount(db)
    }
  }
