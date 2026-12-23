package com.revanthmukka.costcopricewatch

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.revanthmukka.costcopricewatch.ui.AppRoot
import com.revanthmukka.costcopricewatch.ui.AppViewModel
import com.revanthmukka.costcopricewatch.ui.onboarding.OnboardingScreen
import com.revanthmukka.costcopricewatch.ui.theme.CostcoPriceWatchTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
  private val appViewModel: AppViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    val splash = installSplashScreen()
    super.onCreate(savedInstanceState)
    splash.setKeepOnScreenCondition { appViewModel.state.value.loading }
    enableEdgeToEdge()
    setContent {
      val state by appViewModel.state.collectAsStateWithLifecycle()
      CostcoPriceWatchTheme(dynamicColor = state.settings.dynamicColor) {
        if (!state.loading) {
          if (state.settings.onboardingDone) {
            AppRoot()
          } else {
            OnboardingScreen(
              onFinish = appViewModel::finishOnboarding,
              onNotificationsChoice = appViewModel::setNotifications,
            )
          }
        }
      }
    }
  }
}
