package com.revanthmukka.costcopricewatch.data.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

class HttpException(
  val code: Int,
  url: String,
) : IOException("HTTP $code for $url")

/** Small HTTP facade with timeouts (set on the client) and retries with backoff for transient errors. */
@Singleton
class HttpFetcher
  @Inject
  constructor(
    private val client: OkHttpClient,
  ) {
    suspend fun text(url: String): String = String(bytes(url), Charsets.UTF_8)

    suspend fun bytes(
      url: String,
      maxBytes: Long = MAX_BYTES,
    ): ByteArray =
      withRetries {
        withContext(Dispatchers.IO) {
          client.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
            if (!resp.isSuccessful) throw HttpException(resp.code, url)
            val body = resp.body
            val length = body.contentLength()
            if (length > maxBytes) throw IOException("Response too large ($length bytes) for $url")
            body.bytes().also { if (it.size > maxBytes) throw IOException("Response too large for $url") }
          }
        }
      }

    private suspend fun <T> withRetries(block: suspend () -> T): T {
      var attempt = 0
      var wait = 800L
      while (true) {
        try {
          return block()
        } catch (e: IOException) {
          val retryable = e !is HttpException || e.code == 429 || e.code >= 500
          attempt++
          if (!retryable || attempt >= MAX_ATTEMPTS) throw e
          delay(wait)
          wait *= 2
        }
      }
    }

    companion object {
      const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0 Mobile Safari/537.36 CostcoPriceWatch/1.0"
      private const val MAX_ATTEMPTS = 3
      private const val MAX_BYTES = 15L * 1024 * 1024
    }
  }
