# Chartist

Native Android chart app (Kotlin + Jetpack Compose), candlestick chart written from scratch on Canvas — no TradingView, no chart library.

## Features
- Forex, gold, crypto, indices (data: [biquote.io](https://biquote.io) API)
- Custom candlestick chart: pan, pinch zoom (time axis), drag/pinch on the price axis to scale price, long-press crosshair, double-tap reset
- Regular / logarithmic price scale
- Candle colour presets
- Timeframes 1m · 5m · 15m · 30m · 1h · 4h · 1D · 1W · 1M
  (biquote serves 1m–1d natively; 1W/1M are aggregated client-side from daily bars, ~500 days of history)
- Symbol search (biquote symbol list), watchlist with live prices, persisted locally
- Auto-refresh every 15 seconds, dark minimal UI

## Build
Requires JDK 17 + Android SDK 35.

```bash
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions (`.github/workflows/build.yml`) builds the debug APK on every push to `main` and uploads it as a workflow artifact.

## Roadmap
- Windows version (separate project sharing the design)
- Drawing tools, indicators

## Signing (fixed key, from v1.7)
Every build is signed with one fixed key so updates install over the
previous version. The keystore is committed base64-encoded at
`app/keystore.b64` (PKCS12, alias `chartist`, password `chartist123`) and
decoded by `app/build.gradle.kts` at configuration time; both debug and
release use it. This is a personal app, so the key lives in the repo on
purpose — losing/changing it would break update installs. Switching from
the old per-build random debug key to this fixed key required uninstalling
the old version once (v1.7); after that, updates install over.
