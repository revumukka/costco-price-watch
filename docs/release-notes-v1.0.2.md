# Costco Price Watch 1.0.2

A fix for deal sync. Unofficial personal tool, not affiliated with or endorsed by Costco Wholesale.

## Fixed

- Deal sync could finish with "Scanned 0 new page(s)" and errors like "HTTP 403" for the current coupon book and weekly coupons, even though the feed itself loaded. The app now reads the list of coupon pages directly from the Costco Insider feed, so it no longer needs to open each post page. It only falls back to the post page when the feed has no pictures.
- The app now identifies itself honestly to Costco Insider as Costco Price Watch with its version and project link, instead of pretending to be a web browser.
- Coupon dates written in plain sentences, such as "run from December 21st through January 18th", are now understood, so pages are less likely to wait for a retry.

## Improved

- Gentler downloads: at most two coupon pictures at a time with a short pause, the feed is only downloaded again when it has changed, and pictures that were already scanned are never downloaded twice.
- If Costco Insider still refuses a download, the app stops for that sync, keeps all the deals you already have, waits before trying again (respecting the site's own retry time), and shows a calm message: "CostcoInsider is temporarily blocking automated downloads from this network. Existing deals are kept; the app will try again later." Pages that could not be downloaded are retried on a later sync.
- The sync status under your adjustments and on the Deals tab is now a short summary. Tap Details to see the specific web addresses and error codes.

## How to update

1. On your phone, download costco-price-watch-1.0.2.apk from the Assets below, or update it in Komi Store.
2. Open it and tap Update. It installs over 1.0.0 or 1.0.1 and keeps all your receipts, deals and history.
3. Open the app, go to Deals and tap the sync button at the top to sync deals again.
