package com.revanthmukka.costcopricewatch.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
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
  ],
  version = 1,
  exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
  abstract fun receiptDao(): ReceiptDao

  abstract fun dealDao(): DealDao

  abstract fun adjustmentDao(): AdjustmentDao

  companion object {
    const val NAME = "costco-price-watch.db"
  }
}
