package com.revanthmukka.costcopricewatch.di

import android.content.Context
import androidx.room.Room
import androidx.work.WorkManager
import com.revanthmukka.costcopricewatch.data.db.AppDatabase
import com.revanthmukka.costcopricewatch.data.net.HttpFetcher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.time.Clock
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
  @Provides
  @Singleton
  fun database(
    @ApplicationContext context: Context,
  ): AppDatabase = Room.databaseBuilder(context, AppDatabase::class.java, AppDatabase.NAME).build()

  @Provides
  fun clock(): Clock = Clock.systemDefaultZone()

  @Provides
  @Singleton
  fun okHttp(): OkHttpClient =
    OkHttpClient
      .Builder()
      .connectTimeout(15, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .callTimeout(90, TimeUnit.SECONDS)
      .followRedirects(true)
      .addInterceptor { chain ->
        chain.proceed(chain.request().newBuilder().header("User-Agent", HttpFetcher.USER_AGENT).build())
      }.build()

  @Provides
  fun workManager(
    @ApplicationContext context: Context,
  ): WorkManager = WorkManager.getInstance(context)

  @Provides
  @Singleton
  @ApplicationScope
  fun applicationScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}
