package com.revanthmukka.costcopricewatch.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.revanthmukka.costcopricewatch.R
import com.revanthmukka.costcopricewatch.ui.theme.Spacing
import kotlinx.coroutines.launch

private data class Page(
  @param:DrawableRes val art: Int,
  val title: Int,
  val body: Int,
)

private val pages =
  listOf(
    Page(R.drawable.illus_tag, R.string.onb1_title, R.string.onb1_body),
    Page(R.drawable.illus_receipt, R.string.onb2_title, R.string.onb2_body),
    Page(R.drawable.illus_bell, R.string.onb3_title, R.string.onb3_body),
  )

/** Three-step first run: what it does, connecting Costco, notifications. */
@Composable
fun OnboardingScreen(
  onFinish: () -> Unit,
  onNotificationsChoice: (Boolean) -> Unit,
) {
  val pager = rememberPagerState { pages.size }
  val scope = rememberCoroutineScope()
  val permission =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      onNotificationsChoice(granted)
      onFinish()
    }
  Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
      Row(Modifier.fillMaxWidth().padding(Spacing.sm), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onFinish) { Text(stringResource(R.string.action_skip)) }
      }
      HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { index ->
        val page = pages[index]
        Column(
          Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xl),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Image(painterResource(page.art), contentDescription = null, modifier = Modifier.size(200.dp))
          Spacer(Modifier.height(Spacing.xl))
          Text(stringResource(page.title), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
          Spacer(Modifier.height(Spacing.md))
          Text(
            stringResource(page.body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 480.dp),
          )
        }
      }
      val pagePosition = stringResource(R.string.page_of, pager.currentPage + 1, pages.size)
      Row(
        Modifier.fillMaxWidth().padding(Spacing.md).semantics { contentDescription = pagePosition },
        horizontalArrangement = Arrangement.Center,
      ) {
        repeat(pages.size) { i ->
          val selected = pager.currentPage == i
          val width by animateDpAsState(if (selected) 24.dp else 8.dp, label = "dot")
          val color by animateColorAsState(
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            label = "dotColor",
          )
          Box(Modifier.padding(4.dp).height(8.dp).width(width).clip(CircleShape).background(color))
        }
      }
      Box(Modifier.fillMaxWidth().padding(Spacing.xl), contentAlignment = Alignment.Center) {
        val last = pager.currentPage == pages.lastIndex
        Button(
          modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth(),
          onClick = {
            if (!last) {
              scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
              onNotificationsChoice(true)
              onFinish()
            }
          },
        ) { Text(stringResource(if (last) R.string.action_enable_notifications else R.string.action_next)) }
      }
    }
  }
}
