package com.revanthmukka.costcopricewatch.ui.settings

import android.Manifest
import android.os.Build
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.revanthmukka.costcopricewatch.BuildConfig
import com.revanthmukka.costcopricewatch.R
import com.revanthmukka.costcopricewatch.data.settings.AppSettings
import com.revanthmukka.costcopricewatch.data.settings.SettingsRepository
import com.revanthmukka.costcopricewatch.domain.Money
import com.revanthmukka.costcopricewatch.ui.theme.Spacing
import com.revanthmukka.costcopricewatch.work.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel
  @Inject
  constructor(
    private val repo: SettingsRepository,
    private val scheduler: SyncScheduler,
  ) : ViewModel() {
    val settings: StateFlow<AppSettings?> = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun update(transform: (AppSettings) -> AppSettings) {
      viewModelScope.launch {
        repo.update(transform)
        scheduler.applySettings()
      }
    }
  }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
  snackbar: SnackbarHostState,
  viewModel: SettingsViewModel = hiltViewModel(),
) {
  val s by viewModel.settings.collectAsStateWithLifecycle()
  val scope = rememberCoroutineScope()
  val signedOutMessage = stringResource(R.string.costco_signed_out)
  val permission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      viewModel.update { it.copy(notifications = granted) }
    }
  Scaffold(
    snackbarHost = { SnackbarHost(snackbar) },
    topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_settings)) }) },
  ) { padding ->
    val current = s ?: return@Scaffold
    Column(
      Modifier
        .fillMaxSize()
        .padding(padding)
        .verticalScroll(rememberScrollState())
        .padding(horizontal = Spacing.lg),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Column(Modifier.widthIn(max = Spacing.contentMaxWidth).fillMaxWidth()) {
        Section(stringResource(R.string.settings_matching))
        NumberSetting(
          label = stringResource(R.string.setting_window),
          help = stringResource(R.string.setting_window_help),
          value = current.windowDays.toString(),
          onCommit = { v -> v.toIntOrNull()?.let { n -> viewModel.update { it.copy(windowDays = n) } } },
        )
        NumberSetting(
          label = stringResource(R.string.setting_min_savings),
          help = stringResource(R.string.setting_min_savings_help),
          value = Money.plain(current.minSavingsCents),
          decimal = true,
          onCommit = { v -> Money.parseCents(v)?.let { c -> viewModel.update { it.copy(minSavingsCents = c) } } },
        )
        NumberSetting(
          label = stringResource(R.string.setting_expiring),
          help = stringResource(R.string.setting_expiring_help),
          value = current.expiringSoonDays.toString(),
          onCommit = { v -> v.toIntOrNull()?.let { n -> viewModel.update { it.copy(expiringSoonDays = n) } } },
        )
        NumberSetting(
          label = stringResource(R.string.setting_lookback),
          help = stringResource(R.string.setting_lookback_help),
          value = current.receiptLookbackMonths.toString(),
          onCommit = { v -> v.toIntOrNull()?.let { n -> viewModel.update { it.copy(receiptLookbackMonths = n) } } },
        )

        Section(stringResource(R.string.settings_sync))
        SwitchSetting(
          title = stringResource(R.string.setting_background_sync),
          summary = stringResource(R.string.setting_background_sync_help),
          checked = current.backgroundSync,
          onChange = { v -> viewModel.update { it.copy(backgroundSync = v) } },
        )
        if (current.backgroundSync) {
          Text(stringResource(R.string.setting_interval), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = Spacing.sm))
          val choices = AppSettings.SYNC_INTERVAL_CHOICES
          SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            choices.forEachIndexed { i, hours ->
              SegmentedButton(
                selected = current.syncIntervalHours == hours,
                onClick = { viewModel.update { it.copy(syncIntervalHours = hours) } },
                shape = SegmentedButtonDefaults.itemShape(i, choices.size),
              ) { Text(stringResource(R.string.every_hours, hours)) }
            }
          }
        }
        SwitchSetting(
          title = stringResource(R.string.setting_notifications),
          summary = stringResource(R.string.setting_notifications_help),
          checked = current.notifications,
          onChange = { v ->
            if (v && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
              viewModel.update { it.copy(notifications = v) }
            }
          },
        )

        Section(stringResource(R.string.settings_appearance))
        SwitchSetting(
          title = stringResource(R.string.setting_dynamic_color),
          summary = stringResource(R.string.setting_dynamic_color_help),
          checked = current.dynamicColor,
          enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
          onChange = { v -> viewModel.update { it.copy(dynamicColor = v) } },
        )

        Section(stringResource(R.string.settings_costco))
        Text(stringResource(R.string.costco_session_help), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.sm))
        OutlinedButton(onClick = {
          CookieManager.getInstance().removeAllCookies(null)
          CookieManager.getInstance().flush()
          WebStorage.getInstance().deleteAllData()
          scope.launch { snackbar.showSnackbar(signedOutMessage) }
        }) { Text(stringResource(R.string.action_sign_out_costco)) }

        Section(stringResource(R.string.settings_about))
        Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(Spacing.sm))
        Text(stringResource(R.string.about_privacy), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.sm))
        Text(stringResource(R.string.disclaimer), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.xxl))
      }
    }
  }
}

@Composable
private fun Section(title: String) {
  Column {
    Spacer(Modifier.height(Spacing.xl))
    Text(
      title,
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.primary,
      modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(Spacing.sm))
    HorizontalDivider()
  }
}

@Composable
private fun SwitchSetting(
  title: String,
  summary: String,
  checked: Boolean,
  onChange: (Boolean) -> Unit,
  enabled: Boolean = true,
) {
  ListItem(
    supportingContent = { Text(summary) },
    trailingContent = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
    modifier = Modifier.toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange),
  ) { Text(title) }
}

@Composable
private fun NumberSetting(
  label: String,
  help: String,
  value: String,
  onCommit: (String) -> Unit,
  decimal: Boolean = false,
) {
  var text by rememberSaveable(value) { mutableStateOf(value) }
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = Spacing.xs)) {
    OutlinedTextField(
      value = text,
      onValueChange = {
        text = it
        onCommit(it)
      },
      label = { Text(label) },
      supportingText = { Text(help) },
      singleLine = true,
      keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
      modifier = Modifier.fillMaxWidth(),
    )
  }
}
