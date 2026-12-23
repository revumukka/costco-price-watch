# Costco Price Watch 1.0.1

A quick fix for Costco receipt sync. Unofficial personal tool, not affiliated with or endorsed by Costco Wholesale.

## Fixed

- Sync from Costco could say "You're not signed in yet" even when you were clearly signed in, because Costco now keeps its sign-in session in a different place. The importer now finds your session in several ways: it looks through the page's storage for the Costco session (including Microsoft sign-in caches), it reuses the same request headers the Costco site itself sends, and if needed it briefly opens Orders and Purchases so the site loads your session. The app only says you are not signed in when the page really shows a sign-in form.

## New

- Copy diagnostics: if sync still cannot read your session, the error message and the sync screen menu offer Copy diagnostics. It copies a short, privacy-safe report (page path, storage key names, which steps were tried, status codes and app versions) that you can send to the developer. It never includes passwords, tokens, cookie values, your email or your name.

## How to update

1. On your phone, download costco-price-watch-1.0.1.apk from the Assets below.
2. Open it and tap Update. It installs over 1.0.0 and keeps all your receipts, deals and history.
3. Open the app, go to Receipts, tap Sync from Costco and then Import receipts.
