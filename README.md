# Pocket Sense

<img src="app/src/main/res/drawable-nodpi/pocket_sense_logo.png" width="120" alt="Pocket Sense logo">

Pocket Sense is a native Android app for exploring Solana tokens, splitting receipts, and following liquidity risk. Built with Kotlin and Jetpack Compose for the [Long Tail Seeker Mobile Apps track](https://superteam.fun/earn/listing/long-tail-seeker-mobile-apps-with-coingecko-data).

| CoinLens | BillSnap | RugPulse |
| --- | --- | --- |
| <img src="docs/screenshots/coinlens.png" width="235" alt="CoinLens showing a recognized gallery photo and related token suggestions"> | <img src="docs/screenshots/billsnap.png" width="235" alt="BillSnap QR requesting an individual USDC Devnet share"> | <img src="docs/screenshots/rugpulse.png" width="235" alt="RugPulse showing a simulated dump at 166 BPM"> |
| Use the camera or gallery for themed token suggestions, inspect the mint, and review a paper intent. | Read receipt totals on-device, split fiat offline, and create a USDC Devnet QR for each friend. | Follow up to five pools for a selected token, replay alerts, and configure haptic bursts. |

## Run locally

Use JDK 21, Android SDK 37, Node.js 22 or later, and an Android device or emulator. Use a Devnet-capable wallet or the [Solana Mobile Fake Wallet](https://github.com/solana-mobile/mobile-wallet-adapter/releases) for local testing.

```sh
cp backend/.env.example backend/.env
# Set COINGECKO_API_KEY in backend/.env before running the proxy.
node backend/server.js
```

In a second terminal:

```sh
adb reverse tcp:8787 tcp:8787
./gradlew installDebug
```

```sh
./gradlew testDebugUnitTest
node --test backend/pulse.test.js
```

### APK for judging

The judging APK will be linked here after the HTTPS proxy and a clean install have been verified. The debug build above uses the local proxy through ADB.

For the judging build, host the proxy over HTTPS, set `PROXY_PUBLIC_ORIGIN` to its public origin, and build with `./gradlew assembleRelease -PPROXY_RELEASE_URL=https://your-proxy.example`. Sign the resulting APK with your release keystore, verify the signature and install the APK on a clean device. The CoinGecko key stays on the proxy.

## How CoinGecko API is used

CoinLens uses CoinGecko Markets and Solana Onchain token data for price and liquidity. BillSnap uses CoinGecko prices to convert fiat shares to USDC. RugPulse reads top pools, OHLCV, recent trades and liquidity withdrawal events where the feed is available. The app labels simulated alerts and treats changes in USD pool reserves as estimates. Requests go through the Node.js proxy.

## How Solana Mobile is used

Pocket Sense started from the Solana Mobile Kotlin/Compose template. Seeker Connect handles Devnet wallet connection and off-chain message signing for paper intents and unpaid BillSnap IOUs. BillSnap uses Solana Pay QR codes for USDC Devnet collection. RugPulse uses Android vibration and acceleration hardware to present risk alerts and open a review of an exit to Paper USDC.

The debug build uses the Pocket Sense wallet QA origin. Its [Digital Asset Links file](https://pocket-sense-wallet-qa.vercel.app/.well-known/assetlinks.json) lists the certificate of the debug APK used for emulator QA. For another signing certificate or a release build, set `-PWALLET_IDENTITY_ORIGIN=https://your-app.example`. Serve `/.well-known/assetlinks.json` directly with HTTP 200 and `Content-Type: application/json`. Fake Wallet expects that exact content type. The file must declare `delegate_permission/common.handle_all_urls` for the APK package name and its signing certificate SHA-256 fingerprint. Use `apksigner verify --print-certs <apk>` to read the fingerprint. Serve the app logo at `/pocket-sense-logo.png` on the same origin.

## Testing status

Emulator checks cover Fake Wallet message signing, a Solflare QR preview, multi-pool demo alerts, replay and haptic profiles. Physical Seeker vibration and shake tests are pending.
