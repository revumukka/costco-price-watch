package com.revanthmukka.costcopricewatch.data.repo

import android.util.Log
import com.revanthmukka.costcopricewatch.data.db.CouponPageEntity
import com.revanthmukka.costcopricewatch.data.net.HttpFetcher
import com.revanthmukka.costcopricewatch.data.ocr.CouponOcr
import com.revanthmukka.costcopricewatch.data.settings.SettingsRepository
import com.revanthmukka.costcopricewatch.domain.DateRange
import com.revanthmukka.costcopricewatch.domain.MatchMode
import com.revanthmukka.costcopricewatch.domain.PromoType
import com.revanthmukka.costcopricewatch.domain.coupon.CostcoInsiderFeed
import com.revanthmukka.costcopricewatch.domain.coupon.CouponCardParser
import com.revanthmukka.costcopricewatch.domain.coupon.CouponDates
import com.revanthmukka.costcopricewatch.domain.coupon.FeedPost
import com.revanthmukka.costcopricewatch.domain.coupon.RawCouponCard
import com.revanthmukka.costcopricewatch.domain.match.MatchPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

data class DealSyncResult(
  val ok: Boolean,
  val message: String,
  val pagesScanned: Int = 0,
  val pagesCached: Int = 0,
  val dealsSaved: Int = 0,
  val pagesDeferred: Int = 0,
  val plan: MatchPlan? = null,
)

/**
 * On-device deal sync: Costco Insider RSS -> newest coupon book + weekly posts -> page images ->
 * ML Kit OCR -> coupon cards -> deals. Each page is OCR'd once; pages whose dates cannot be
 * determined are not marked scanned, so they are retried on the next sync.
 */
@Singleton
class DealSyncService
  @Inject
  constructor(
    private val http: HttpFetcher,
    private val ocr: CouponOcr,
    private val deals: DealRepository,
    private val matching: MatchingEngine,
    private val settings: SettingsRepository,
    private val clock: Clock,
  ) {
    private val mutex = Mutex()

    suspend fun sync(): DealSyncResult =
      mutex.withLock {
        val result =
          try {
            runSync()
          } catch (e: CancellationException) {
            throw e
          } catch (e: IOException) {
            DealSyncResult(false, "Couldn't reach Costco Insider (${e.message?.take(120)}). Existing deals stay active.")
          } catch (
            @Suppress("TooGenericExceptionCaught") e: Exception,
          ) {
            Log.w(TAG, "Deal sync failed", e)
            DealSyncResult(false, "Deal sync failed: ${e.javaClass.simpleName} ${e.message?.take(120).orEmpty()}")
          }
        val plan = runCatching { matching.recompute() }.getOrNull()
        settings.recordDealSync(result.ok, result.message, Instant.now(clock))
        result.copy(plan = plan)
      }

    private suspend fun runSync(): DealSyncResult {
      val today = LocalDate.now(clock)
      val xml = http.text(CostcoInsiderFeed.FEED_URL)
      val posts = withContext(Dispatchers.Default) { CostcoInsiderFeed.parseFeed(xml) }

      var saved = 0
      // Deal lines written in post text ("1234567 Name - $5 off"), only when the post has dates.
      val textDeals =
        posts.flatMap { post ->
          val range = post.range ?: return@flatMap emptyList()
          post.textDeals.map { td ->
            NewDeal(
              itemNumber = td.itemNumber,
              itemName = td.itemName,
              source = post.source,
              promoType = td.promoType,
              discountCents = td.amountCents.takeIf { td.promoType == PromoType.AMOUNT_OFF },
              promoPriceCents = td.amountCents.takeIf { td.promoType == PromoType.FIXED_PRICE },
              promoStart = range.start,
              promoEnd = range.end,
              quantityLimit = null,
              sourceUrl = post.link,
              notes = "From Costco Insider post text",
            )
          }
        }
      if (textDeals.isNotEmpty()) saved += runCatching { deals.saveDeals(textDeals) }.getOrDefault(0)

      var scanned = 0
      var cached = 0
      var deferred = 0
      val notes = mutableListOf<String>()
      for (post in CostcoInsiderFeed.selectPostsToScan(posts, today)) {
        try {
          val r = scanPost(post)
          scanned += r.scanned
          cached += r.cached
          deferred += r.deferred
          saved += r.saved
        } catch (e: IOException) {
          notes += "${post.title.take(40)}: ${e.message?.take(80)}"
        }
      }
      val msg =
        buildString {
          append("Scanned $scanned new page(s) ($cached cached), saved $saved deal(s).")
          if (deferred > 0) append(" $deferred page(s) had no readable dates and will be retried.")
          if (posts.isEmpty()) append(" No coupon posts in the feed right now.")
          if (notes.isNotEmpty()) append(" Issues: ").append(notes.joinToString("; "))
        }
      return DealSyncResult(true, msg, scanned, cached, saved, deferred)
    }

    private data class PostScan(
      val scanned: Int,
      val cached: Int,
      val deferred: Int,
      val saved: Int,
    )

    private data class ScannedPage(
      val url: String,
      val text: String,
      val range: DateRange?,
      val cards: List<RawCouponCard>,
    )

    private suspend fun scanPost(post: FeedPost): PostScan {
      val html = http.text(post.link)
      val pageUrls = CostcoInsiderFeed.discoverCouponPageImages(html, post.link).take(MAX_PAGES_PER_POST)
      val already = deals.scannedPages(post.link)
      val todo = pageUrls.filter { it !in already }
      val pages = mutableListOf<ScannedPage>()
      for ((idx, url) in todo.withIndex()) {
        try {
          val bytes = http.bytes(url)
          val page = ocr.recognize(bytes) ?: continue
          val pageRange = CouponDates.findRange(page.fullText)
          val refYear = (pageRange ?: post.range)?.end?.year
          val cards =
            withContext(Dispatchers.Default) { CouponCardParser.parse(page.words, page.width, page.height, refYear) }
          pages += ScannedPage(url, page.fullText, pageRange, cards)
        } catch (e: CancellationException) {
          throw e
        } catch (
          @Suppress("TooGenericExceptionCaught") e: Exception,
        ) {
          Log.w(TAG, "OCR failed for $url", e)
        }
        if (idx + 1 < todo.size) delay(PAGE_DELAY_MS)
      }

      // If a page has no readable range, use the most common range on other pages of this post.
      val common = CouponDates.mostCommon(pages.mapNotNull { it.range } + deals.knownPageRanges(post.link))
      var deferred = 0
      var saved = 0
      for (page in pages) {
        val resolved = page.cards.map { it to CouponDates.resolve(it.dateOverride, page.range, common, post.range) }
        val dealsForPage = resolved.flatMap { (card, range) -> if (range == null) emptyList() else card.toDeals(post, page.url, range) }
        val complete = resolved.all { it.second != null }
        val pageRow =
          if (complete) {
            CouponPageEntity(
              pageUrl = page.url,
              postUrl = post.link,
              postTitle = post.title.take(200),
              promoStart = page.range?.start,
              promoEnd = page.range?.end,
              source = post.source,
              ocrText = page.text.take(20_000),
              dealsExtracted = dealsForPage.size,
              scannedAt = Instant.now(clock),
            )
          } else {
            deferred++
            null
          }
        saved += deals.savePage(pageRow, dealsForPage)
      }
      return PostScan(scanned = pages.size - deferred, cached = already.size, deferred = deferred, saved = saved)
    }

    private fun RawCouponCard.toDeals(
      post: FeedPost,
      pageUrl: String,
      range: DateRange,
    ): List<NewDeal> =
      if (itemNumbers.isNotEmpty()) {
        itemNumbers.map { num ->
          NewDeal(
            itemNumber = num,
            itemName = title,
            source = post.source,
            promoType = PromoType.AMOUNT_OFF,
            discountCents = discountCents,
            promoPriceCents = null,
            promoStart = range.start,
            promoEnd = range.end,
            quantityLimit = quantityLimit,
            sourceUrl = pageUrl,
            notes = "Auto-extracted via coupon OCR",
            ocrText = rawTitle,
          )
        }
      } else if (keywords.isNotEmpty()) {
        listOf(
          NewDeal(
            itemNumber = "VAR",
            itemName = title,
            source = post.source,
            promoType = PromoType.AMOUNT_OFF,
            discountCents = discountCents,
            promoPriceCents = null,
            promoStart = range.start,
            promoEnd = range.end,
            quantityLimit = quantityLimit,
            sourceUrl = pageUrl,
            notes = "Auto-extracted (Item numbers vary, verify scan)",
            ocrText = rawTitle,
            matchMode = MatchMode.KEYWORD,
            keywords = keywords,
          ),
        )
      } else {
        emptyList()
      }

    private companion object {
      const val TAG = "DealSync"
      const val MAX_PAGES_PER_POST = 24
      const val PAGE_DELAY_MS = 200L
    }
  }
