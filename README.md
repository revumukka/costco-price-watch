# Costco Price Watch (Android)

> Unofficial personal tool, not affiliated with or endorsed by Costco Wholesale.

Costco Price Watch is a native Android app, built for the Samsung Galaxy Z Fold (cover screen
and large inner screen), that finds **Costco price adjustments** for you. Costco refunds the
difference when something you bought goes on sale within 30 days. The app imports your
warehouse receipts, reads the current coupon book and weekly coupons, and tells you exactly
which items to take to the membership counter, how much you will get back, and how many days
you have left.

It is the phone port of the self-hosted
[Costco Adjust](../costco-adjust) web app.

| Cover screen | Dark mode | Inner screen (Fold) |
| --- | --- | --- |
| ![Adjustments on the cover screen](docs/screenshots/adjustments-cover-light.png) | ![Dark mode](docs/screenshots/adjustments-cover-dark.png) | ![Inner screen](docs/screenshots/adjustments-inner-light.png) |

| First run | Empty state |
| --- | --- |
| ![Onboarding](docs/screenshots/onboarding.png) | ![Empty state](docs/screenshots/empty-state.png) |

Screenshots are rendered on the JVM by Robolectric + Roborazzi from the real Compose UI
(`./gradlew :app:testDebugUnitTest -Proborazzi.record=true`).

## Features

- **Sync from Costco**: sign in to costco.com yourself inside the app, then import the last
  6 months of warehouse receipts with one tap. Your password is never stored.
- **Import receipts JSON**: fallback for the Costco GraphQL receipts format (the same format the
  Costco Adjust web app accepts), via the Android file picker.
- **Manual receipts and deals** when you want full control.
- **On-device deal sync**: reads the Costco Insider RSS feed, picks the current coupon book
  posts and the latest weekly coupons, downloads each coupon page image and runs Google ML Kit
  text recognition **on the phone** to extract "SAVE $X" cards, item numbers, "Item numbers vary"
  cards, quantity limits and validity dates. Each page is OCR'd once. Noisy OCR titles are cleaned up for display, and the full coupon text plus the original scan are one tap away.
- **Matching engine** with exact cents math: exact item numbers, name matching for
  "Item numbers vary" cards, corroborated item-number prefix matches, quantity limits, instant
  savings already taken, and promo/adjustment window overlap.
- **Adjustments home**: total ready to claim (animated), expiring-soon highlights, copyable item
  numbers, paid vs. sale price, "Save $X", days left, limit badges, "Auto-matched by name" pills
  with a link to the coupon scan, Mark adjusted (with the actual refund) or Dismiss, with Undo.
- **Multiple Costco accounts**: keep the primary and household (or business add-on) logins side
  by side, each with its own costco.com sign-in, and see which member card to bring for every
  adjustment.
- **History** with lifetime savings and Reopen.
- **Background sync** with WorkManager (default every 12 hours) and notifications for new
  adjustments and items about to expire.
- **Home-screen widget** showing $ ready to claim, item count and the soonest expiry.
- **Made for the Fold**: bottom bar on the cover screen, navigation rail and list-detail layout
  on the inner screen, tabletop posture support, state kept across fold/unfold and rotation.
- Material 3 with a custom Price Watch palette (or wallpaper-based dynamic color), dark mode,
  edge-to-edge, predictive back, TalkBack labels and large-font support.

## Large screens and foldables

Built against Google Play's adaptive app quality guidelines (Tier 2 "optimized", with Tier 1
"differentiated" foldable features). Targets API 37.

| Area | What the app does |
| --- | --- |
| Orientation and resizing | No orientation lock, no fixed aspect ratio, `resizeableActivity="true"`. Works in portrait and landscape on both screens, in split screen, Samsung pop-up view and free-form windows (tested down to 320 x 400 dp). |
| Continuity | Folding, unfolding, rotating and resizing never restart the screen: size-related configuration changes are handled in place by Compose, so scroll position, typed text, the costco.com sign-in page and an in-progress sync all stay put. Everything else (theme, language) recreates normally and restores from `ViewModel` + `SavedStateHandle` + `rememberSaveable`. |
| Window size classes | Bottom navigation bar on compact windows (cover screen, split screen), navigation rail on medium and expanded windows (inner screen), permanent navigation drawer from 1200 dp (Large and Extra-large widths, desktop windows). |
| Layouts | List-detail for receipts on wide windows; adaptive card grids that add columns instead of stretching; text and forms capped at a readable max width. |
| Postures | Tabletop (half-open, horizontal hinge): the amount ready to claim sits above the hinge and the list below it. Book posture (vertical separating hinge): grids split into two columns on either side of the hinge, and the list-detail panes avoid it. |
| Keyboard | Full Tab and arrow-key focus navigation. Ctrl+R sync, Ctrl+F search deals, Ctrl+N new deal or receipt, Ctrl+O import receipts JSON, Ctrl+1 to Ctrl+5 switch tabs, Esc closes dialogs and sheets. Shortcuts are listed in the system shortcut helper (Meta + /). |
| Mouse, trackpad, S Pen | Hover states on all actionable elements. Right-click (or long-press, or the Menu key) on an adjustment card opens a context menu with Copy item number, Mark adjusted, Dismiss and View coupon. Stylus taps work everywhere; no gesture is touch-only. |
| Drag and drop | Drop a receipts `.json` file (or JSON text) from My Files or a browser onto the Receipts list to import it. Long-press an item number to drag it out as text, for example into Samsung Notes in split screen. |
| Multi-window | Supports multiple instances ("Open in new window"). |
| Edge-to-edge | Draws behind the status and navigation bars and the taskbar with correct insets on both screens; content stays clear of display cutouts. |
| Widget | Resizable home-screen widget with small, medium and large layouts (the large one lists the top items). |

How this is verified: Robolectric tests render the real navigation shell and screens at compact,
tiny (pop-up), medium, expanded and large window sizes and assert the navigation type and grid
layout; `DeviceConfigurationOverride.ForcedSize` tests check grid reflow; a state restoration test
recreates the UI and confirms onboarding progress survives; a tabletop test checks the split above
and below the hinge; Android Lint (which includes the large-screen checks such as locked
orientation) runs with warnings as errors. On a foldable emulator (7.6 inch class, Android 16) the
app was checked folded, unfolded, half-open in book posture, rotated, and shrunk to a 320 x 400 dp
window: the process never restarted, the search text, selected receipt and costco.com sign-in page
stayed put, and the grid split around the hinge.

| Book posture | Receipts list-detail | Pop-up size window | Tabletop (test render) |
| --- | --- | --- | --- |
| ![Book posture](docs/screenshots/emulator-book-posture.png) | ![List-detail](docs/screenshots/emulator-inner-receipts-list-detail.png) | ![Pop-up](docs/screenshots/emulator-popup-320x400dp.png) | ![Tabletop](docs/screenshots/tabletop.png) |

## Install with Komi Store (recommended)

[Komi Store](https://komistore.app) installs and updates apps straight from GitHub releases.
Search **costco-price-watch** in Komi Store, or open or share this repository's link
(`https://github.com/revumukka/costco-price-watch`) with Komi Store, then tap **Install**.
Komi Store checks for new releases automatically.

## Install the APK on a Galaxy Z Fold

1. On the phone, open the project's **GitHub Releases** page and download the latest
   `costco-price-watch-<version>.apk`.
2. Open the downloaded file. Android will ask you to allow installs from your browser (or
   My Files): tap **Settings**, turn on **Allow from this source**, then go back.
3. Tap **Install**, then **Open**.
4. Updates: download the newer APK from Releases and install it over the old one. Your data is
   kept because every release is signed with the same key.

> Google Play Protect may show a warning for apps installed outside the Play Store. That is
> expected for a personally signed APK.

## How Costco sync works

1. Receipts tab, **Sync from Costco**, opens costco.com in a secure in-app browser.
2. You sign in with your own credentials and complete any verification (MFA, CAPTCHA) yourself.
   The app never automates, solves or bypasses sign-in or bot challenges and never stores your
   password.
3. Once you are signed in, tap **I'm signed in, import receipts**. A small script runs inside the
   costco.com page and asks Costco's own receipts service (the same GraphQL API the
   "Orders & Purchases" page uses, `ecom-api.costco.com`) for your warehouse receipts in
   month-sized date ranges, using your existing session. Results are passed back to the app
   through a bridge that only `https://www.costco.com` can reach.
4. Receipts are de-duplicated by receipt barcode (or date + warehouse + total), so syncing again
   never creates duplicates. Each item gets an adjustment deadline of purchase date + 30 days
   (configurable).

**This is unofficial and may break if Costco changes its site.** If that happens the app shows a
clear error, and you can still import a receipts `.json` file. The sync screen's menu also lets
you save the raw JSON that Costco returned, which helps when reporting a breakage.

Receipt sync only runs when you tap it (it needs your signed-in session). Background sync covers
deals and matching, and reminds you to sync receipts if it has been a while.

## Multiple accounts

Households often pay with more than one membership card, and each card has its own costco.com
login. Costco Price Watch keeps them apart:

- **Accounts list** (Settings, Costco accounts): each account has a name such as "Primary" or
  "Household", a color and initial, an optional membership role (Primary, Household, Business
  add-on), an optional membership number, and its last sync time and result. You can add, edit,
  recolor, reorder, sign out and remove accounts. Removing an account asks whether to keep its
  receipts under another account or delete them. First-run onboarding creates "Primary" and offers
  "Add another member".
- **Separate sign-ins**: when the phone's Android System WebView supports profiles (current
  WebView releases do; the app checks at runtime), every additional account gets its own isolated WebView profile
  (`acct-<id>`) with its own cookies and storage (Primary keeps the default profile, so a 1.0.x
  sign-in carries over), so both members stay signed in at once. Signing
  out or removing an account deletes only that profile. On an older WebView the app falls back to a
  single shared session: it clears the costco.com session when you switch accounts and tells you to
  sign in again.
- **Sync**: Sync from Costco asks which account to sync, or offers **Sync all accounts**, which
  walks through each account in turn. An account whose session is still valid imports right away;
  otherwise you see that account's sign-in page. The 1.0.1 session discovery (storage scan, header
  capture, Orders and Purchases fallback) runs separately inside each account's profile.
- **Shared receipts**: a household's receipts can show up under both logins. Receipts are
  de-duplicated across accounts by their barcode (or date, warehouse and total), so you never get
  two copies. If the receipt data names a membership number that matches one account, that account
  owns it; otherwise the first account that imported it keeps it. The receipt notes "Also seen
  under ..." for transparency.
- **Where it shows**: receipt rows, receipt details and adjustment cards carry a colored account
  chip ("Bought with Household") because the refund has to be claimed with the right member card.
  Adjustments, Receipts and History have account filter chips, the "ready to claim" card breaks the
  total down per account, manual receipts and JSON imports ask which account they belong to, and
  the widget lists per-account totals when it has room.
- **Reminders**: each account gets its own reminder when its receipts have not been synced for 14
  days.
- **Upgrading from 1.0.x** keeps everything: the database migrates in place and all existing
  receipts belong to "Primary".

| Adjustments by account | Receipts filter | Sync picker | Accounts in Settings |
| --- | --- | --- | --- |
| ![Adjustments](docs/screenshots/emulator-accounts-adjustments.png) | ![Receipts](docs/screenshots/emulator-accounts-receipts.png) | ![Sync picker](docs/screenshots/emulator-sync-account-picker.png) | ![Settings](docs/screenshots/emulator-settings-accounts.png) |

## Moving to Price Track

Price Track is the multi-store successor (Costco, Best Buy, Target, Home Depot and more), installed as a
separate app. From 1.2.0, Settings, **Export data for Price Track** writes your receipts, items,
accounts, claim history and manual deals to a JSON file that Price Track can import. The file is only
saved where you choose.

## Troubleshooting Costco sync

- **"You're not signed in yet" while you are clearly signed in**: fixed in 1.0.1. The importer no
  longer relies on a single storage key. It scans the page's storage for the Costco session (including
  Microsoft sign-in caches), reuses the headers the Costco site itself sends, and if needed opens
  Orders and Purchases for a moment to pick them up.
- **"You're signed in, but Costco Price Watch couldn't read your Costco session"**: tap **Copy
  diagnostics** (in the error banner or the sync screen's menu) and send the text to the developer.
  Diagnostics contain only page paths, storage key names, which strategies ran, HTTP status codes and
  short error messages, plus app and WebView versions. They never include tokens, cookie values, your
  email or your name.
- **Session expired**: sign in again in the sync screen, then tap Import receipts.
- **Still stuck**: you can always import a receipts `.json` file from the Receipts tab.

## Troubleshooting deal sync

- **"CostcoInsider is temporarily blocking automated downloads from this network"**: the coupon site's
  CDN refused a download (for example HTTP 403 on some mobile networks). Since 1.0.2 the app reads the
  coupon page list straight from the RSS feed instead of opening each post page, identifies itself
  honestly (`CostcoPriceWatch/<version>`), downloads at most two scans at a time, revalidates the feed
  with ETag and If-Modified-Since, and never downloads a scanned page twice. When it is still refused it
  stops for that run, keeps every deal it already has, honors Retry-After (otherwise waits about three
  hours), and tries again later. It never tries to get around a block or a challenge. Tap **Details**
  under the status line to see which URL and HTTP code were involved. Switching from mobile data to
  Wi-Fi (or the other way) often helps.

## Privacy

- Everything (receipts, deals, history, settings) is stored **only on your phone** in a local
  database. There is no account, server, analytics or ads.
- Cloud backup and device-transfer backup are disabled for app data.
- Network access is limited to costco.com (when you sync receipts) and public Costco Insider
  pages (for coupons). All traffic is HTTPS.
- Text recognition of coupon pages runs on the device (ML Kit bundled model).
- Settings, Costco accounts, **Sign out of costco.com** clears that account's in-app browser
  cookies and storage only.

## Build from source

Requirements: JDK 17, Android SDK with `platforms;android-37.2` and `build-tools;37.0.0`.

```bash
./gradlew :domain:test :app:testDebugUnitTest   # unit tests
./gradlew ktlintCheck :app:lintDebug            # code style + Android Lint
./gradlew :app:assembleDebug                    # debug APK
./gradlew :app:assembleRelease                  # signed, minified release APK
swift tools/importer-test/run.swift             # macOS: run the Costco importer script against a mocked costco.com
```

### Release signing

Release builds read signing details from a properties file **outside** the repository,
`~/.android/costco-adjust-keystore.properties` (override with the
`COSTCO_ADJUST_KEYSTORE_PROPERTIES` environment variable):

```properties
storeFile=/Users/you/.android/costco-adjust-release.jks
storePassword=...
keyAlias=costco-price-watch
keyPassword=...
```

If the file is missing (for example on CI), release builds fall back to the debug key. Never
commit keystores or passwords; `.gitignore` blocks them.

## Project layout

| Module | What it contains |
| --- | --- |
| `domain/` | Pure Kotlin, JVM-tested: receipt JSON parser, coupon date rules, coupon card parser, Costco Insider feed parsing, matcher and money math. |
| `app/` | Android app: Compose UI (MVVM + unidirectional data flow), Hilt DI, Room, DataStore, WorkManager, ML Kit OCR, WebView sync, Glance widget. |

## Known limitations

- Costco's receipts API is undocumented. Field names, headers or date formats can change at any
  time; the importer adapts to removed fields but cannot follow a redesigned API.
- Only warehouse receipts are imported (gas station and car wash receipts are skipped).
  Costco.com online orders are not imported.
- Coupon OCR quality depends on the scan. Name-matched ("Item numbers vary") suggestions are
  marked "verify" and link to the coupon image.
- Pages whose validity dates cannot be read are retried on the next sync and are never saved
  with made-up dates.
- Deal sync depends on Costco Insider allowing the download of its feed and coupon images. If its CDN
  blocks a network, deal sync pauses and retries later; manual deals and receipts keep working.
- Separate sign-ins per account need Android System WebView with profile support. Older WebViews
  share one session, so you sign in again when switching accounts.
- Costco does not reliably include the membership number in receipt data, so a receipt shared by
  two logins usually stays with whichever account imported it first. You can enter each account's
  membership number in Settings to help.

## License

MIT License, see [LICENSE](LICENSE). Parts of the parsing and matching logic are adapted from
[Costco Adjust](https://github.com/rmcf1/costco-adjust) (MIT).

Unofficial personal tool, not affiliated with or endorsed by Costco Wholesale. Costco and Costco Wholesale are trademarks of Costco Wholesale Corporation,
used here only to describe compatibility.
