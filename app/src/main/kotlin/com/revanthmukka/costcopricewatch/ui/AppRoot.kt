package com.revanthmukka.costcopricewatch.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.revanthmukka.costcopricewatch.R
import com.revanthmukka.costcopricewatch.ui.adjustments.AdjustmentsScreen
import com.revanthmukka.costcopricewatch.ui.deals.DealsScreen
import com.revanthmukka.costcopricewatch.ui.history.HistoryScreen
import com.revanthmukka.costcopricewatch.ui.receipts.AddReceiptScreen
import com.revanthmukka.costcopricewatch.ui.receipts.ReceiptsScreen
import com.revanthmukka.costcopricewatch.ui.settings.SettingsScreen
import com.revanthmukka.costcopricewatch.ui.sync.CostcoSyncScreen
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

@Serializable data object AdjustmentsRoute

@Serializable data object ReceiptsRoute

@Serializable data object DealsRoute

@Serializable data object HistoryRoute

@Serializable data object SettingsRoute

@Serializable data object CostcoSyncRoute

@Serializable data object AddReceiptRoute

private enum class TopLevel(
  val route: Any,
  val routeClass: KClass<*>,
  @param:StringRes val label: Int,
  val icon: ImageVector,
) {
  ADJUSTMENTS(AdjustmentsRoute, AdjustmentsRoute::class, R.string.nav_adjustments, Icons.Outlined.Savings),
  RECEIPTS(ReceiptsRoute, ReceiptsRoute::class, R.string.nav_receipts, Icons.AutoMirrored.Outlined.ReceiptLong),
  DEALS(DealsRoute, DealsRoute::class, R.string.nav_deals, Icons.Outlined.LocalOffer),
  HISTORY(HistoryRoute, HistoryRoute::class, R.string.nav_history, Icons.Outlined.History),
  SETTINGS(SettingsRoute, SettingsRoute::class, R.string.nav_settings, Icons.Outlined.Settings),
}

/**
 * Adaptive shell: bottom navigation bar on the Fold cover screen, navigation rail on the wide
 * inner screen (NavigationSuiteScaffold picks automatically from the window size class).
 */
@Composable
fun AppRoot() {
  val navController = rememberNavController()
  val snackbar = remember { SnackbarHostState() }
  val backStack by navController.currentBackStackEntryAsState()
  val destination = backStack?.destination
  val onTopLevel = TopLevel.entries.any { tl -> destination?.hierarchy?.any { it.hasRoute(tl.routeClass) } == true }
  val adaptiveInfo = currentWindowAdaptiveInfoV2()
  val layoutType =
    if (onTopLevel || destination == null) {
      NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(adaptiveInfo)
    } else {
      NavigationSuiteType.None
    }

  NavigationSuiteScaffold(
    layoutType = layoutType,
    navigationSuiteItems = {
      TopLevel.entries.forEach { tl ->
        val selected = destination?.hierarchy?.any { it.hasRoute(tl.routeClass) } == true
        item(
          selected = selected,
          onClick = { navController.navigateTopLevel(tl.route) },
          icon = { Icon(tl.icon, contentDescription = null) },
          label = { Text(stringResource(tl.label)) },
        )
      }
    },
  ) {
    NavHost(navController = navController, startDestination = AdjustmentsRoute, modifier = Modifier.fillMaxSize()) {
      composable<AdjustmentsRoute> {
        AdjustmentsScreen(
          snackbar = snackbar,
          onOpenSync = { navController.navigate(CostcoSyncRoute) },
          onOpenDeals = { navController.navigateTopLevel(DealsRoute) },
        )
      }
      composable<ReceiptsRoute> {
        ReceiptsScreen(
          snackbar = snackbar,
          onOpenSync = { navController.navigate(CostcoSyncRoute) },
          onAddReceipt = { navController.navigate(AddReceiptRoute) },
        )
      }
      composable<DealsRoute> { DealsScreen(snackbar = snackbar) }
      composable<HistoryRoute> { HistoryScreen(snackbar = snackbar) }
      composable<SettingsRoute> { SettingsScreen(snackbar = snackbar) }
      composable<CostcoSyncRoute> {
        CostcoSyncScreen(
          onBack = { navController.popBackStack() },
          onDone = {
            navController.popBackStack()
            navController.navigateTopLevel(AdjustmentsRoute)
          },
        )
      }
      composable<AddReceiptRoute> {
        AddReceiptScreen(onBack = { navController.popBackStack() })
      }
    }
  }
}

private fun NavHostController.navigateTopLevel(route: Any) {
  navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
  }
}
