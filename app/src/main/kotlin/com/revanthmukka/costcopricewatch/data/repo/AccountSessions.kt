package com.revanthmukka.costcopricewatch.data.repo

import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.revanthmukka.costcopricewatch.data.db.AccountEntity
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One isolated costco.com session per account using the WebView Multi-Profile API (separate cookies,
 * localStorage and cache per profile, so every member can stay signed in). On WebView builds without
 * MULTI_PROFILE there is one shared session: it is cleared whenever the user switches accounts.
 */
@Singleton
class AccountSessions
  @Inject
  constructor() {
    // Each branch below checks the feature inline (not via this property) so Lint can verify the guard.
    val isolated: Boolean get() = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    /** Account whose cookies currently live in the shared (non-isolated) session, if any. */
    @Volatile private var sharedSessionOwner: Long? = null

    /**
     * The Primary account (id 1) keeps WebView's default profile, so a costco.com sign-in from
     * 1.0.x survives the upgrade. Every other account gets its own isolated profile "acct-<id>".
     */
    fun profileName(accountId: Long): String =
      if (accountId == AccountEntity.DEFAULT_ID) Profile.DEFAULT_PROFILE_NAME else "acct-$accountId"

    /**
     * Attaches [webView] to the account's session. Must be called right after the WebView is
     * created, before it loads anything. Returns true when the shared session was cleared.
     */
    fun attach(
      webView: WebView,
      accountId: Long,
    ): Boolean {
      if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
        ProfileStore.getInstance().getOrCreateProfile(profileName(accountId))
        WebViewCompat.setProfile(webView, profileName(accountId))
        return false
      }
      val previous = sharedSessionOwner
      sharedSessionOwner = accountId
      if (previous != null && previous != accountId) {
        clearShared()
        return true
      }
      return false
    }

    fun cookieManager(accountId: Long): CookieManager =
      if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
        ProfileStore.getInstance().getOrCreateProfile(profileName(accountId)).cookieManager
      } else {
        CookieManager.getInstance()
      }

    /** Signs the account out: clears its cookies and web storage (only its own when isolated). */
    fun clear(accountId: Long) {
      if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
        val profile = ProfileStore.getInstance().getProfile(profileName(accountId)) ?: return
        profile.cookieManager.removeAllCookies(null)
        profile.cookieManager.flush()
        profile.webStorage.deleteAllData()
      } else if (sharedSessionOwner == null || sharedSessionOwner == accountId) {
        clearShared()
        sharedSessionOwner = null
      }
    }

    /**
     * Deletes the account's profile entirely (signed out or removed). Safe to call when no WebView uses
     * it. The default profile (Primary) cannot be deleted, so it is cleared instead.
     */
    fun delete(accountId: Long) {
      if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
        runCatching { clear(accountId) }
        runCatching { ProfileStore.getInstance().deleteProfile(profileName(accountId)) }
      } else {
        clear(accountId)
      }
    }

    private fun clearShared() {
      CookieManager.getInstance().removeAllCookies(null)
      CookieManager.getInstance().flush()
      WebStorage.getInstance().deleteAllData()
    }
  }
