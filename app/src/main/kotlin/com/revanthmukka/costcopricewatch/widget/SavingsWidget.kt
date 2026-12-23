package com.revanthmukka.costcopricewatch.widget

import android.content.Context
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.revanthmukka.costcopricewatch.MainActivity
import com.revanthmukka.costcopricewatch.R
import com.revanthmukka.costcopricewatch.data.repo.AdjustmentRepository
import com.revanthmukka.costcopricewatch.data.repo.DashboardSummary
import com.revanthmukka.costcopricewatch.data.settings.SettingsRepository
import com.revanthmukka.costcopricewatch.domain.Money
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
  fun adjustments(): AdjustmentRepository

  fun settings(): SettingsRepository
}

/** Home-screen widget: "$ ready to claim", item count and the soonest expiry. */
class SavingsWidget : GlanceAppWidget() {
  override suspend fun provideGlance(
    context: Context,
    id: GlanceId,
  ) {
    val entry = EntryPointAccessors.fromApplication(context, WidgetEntryPoint::class.java)
    val today = LocalDate.now()
    val prefs = entry.settings().current()
    val summary = AdjustmentRepository.summarize(entry.adjustments().currentBestOpen(), today, prefs.expiringSoonDays)
    provideContent { GlanceTheme { Content(context, summary, today) } }
  }

  @androidx.compose.runtime.Composable
  private fun Content(
    context: Context,
    summary: DashboardSummary,
    today: LocalDate,
  ) {
    val amount = Money.format(summary.readyCents)
    val detail =
      when {
        summary.readyCount == 0 -> context.getString(R.string.widget_nothing)
        else -> {
          val days = summary.soonestExpiry?.let { ChronoUnit.DAYS.between(today, it) } ?: 0
          context.resources.getQuantityString(R.plurals.widget_items, summary.readyCount, summary.readyCount) + " · " +
            context.resources.getQuantityString(R.plurals.widget_expires, days.toInt(), days.toInt())
        }
      }
    Column(
      modifier =
        GlanceModifier
          .fillMaxSize()
          .background(GlanceTheme.colors.primaryContainer)
          .cornerRadius(24.dp)
          .padding(16.dp)
          .clickable(actionStartActivity<MainActivity>())
          .semantics { contentDescription = context.getString(R.string.widget_cd, amount, detail) },
      verticalAlignment = Alignment.CenterVertically,
      horizontalAlignment = Alignment.Start,
    ) {
      Text(
        text = context.getString(R.string.widget_label),
        style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 13.sp),
      )
      Text(
        text = amount,
        style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 30.sp, fontWeight = FontWeight.Bold),
      )
      Spacer(GlanceModifier.height(4.dp))
      Text(
        text = detail,
        style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 12.sp),
        maxLines = 2,
      )
    }
  }
}

class SavingsWidgetReceiver : GlanceAppWidgetReceiver() {
  override val glanceAppWidget: GlanceAppWidget = SavingsWidget()
}

@Singleton
class WidgetUpdater
  @Inject
  constructor(
    @param:ApplicationContext private val context: Context,
  ) {
    suspend fun updateAll() {
      if (GlanceAppWidgetManager(context).getGlanceIds(SavingsWidget::class.java).isNotEmpty()) {
        SavingsWidget().updateAll(context)
      }
    }
  }
