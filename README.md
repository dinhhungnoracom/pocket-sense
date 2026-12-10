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
node --test backend/*.test.js
```

### APK for judging

[Download the signed Pocket Sense judging APK](https://github.com/dinhhungnoracom/pocket-sense/releases/download/long-tail-2026/Pocket-Sense-Long-Tail.apk). It connects to the hosted HTTPS proxy on a fresh install.

[Watch the 2-minute Android demo on YouTube](https://www.youtube.com/shorts/vRyntsEvoJE) to see CoinLens, BillSnap, RugPulse and an off-chain IOU signed in Fake Wallet.

To test the wallet flow, install a Devnet-capable wallet or [Solana Mobile Fake Wallet](https://github.com/solana-mobile/mobile-wallet-adapter/releases). In Pocket Sense, tap **Connect with Seeker**. In **Split**, get a quote, then choose **Friend Paid (Pay)** and **No Wallet Yet**. **Sign Payment IOU (Unpaid)** signs a shareable message without sending a payment.

To build against your own proxy, see the [backend setup](backend/README.md). Set `-PPROXY_RELEASE_URL` and `-PWALLET_IDENTITY_ORIGIN` to your HTTPS origins when running `./gradlew assembleRelease` and sign the APK with the certificate declared in Digital Asset Links.

## How CoinGecko API is used

CoinLens uses CoinGecko Markets and Solana Onchain token data for price and liquidity. BillSnap uses CoinGecko prices to convert fiat shares to USDC. RugPulse reads top pools, OHLCV, recent trades and liquidity withdrawal events where the feed is available. The app labels simulated alerts and treats changes in USD pool reserves as estimates. Requests go through the Node.js proxy.

## How Solana Mobile is used

Pocket Sense started from the Solana Mobile Kotlin/Compose template. Seeker Connect handles Devnet wallet connection and off-chain message signing for paper intents and unpaid BillSnap IOUs. BillSnap uses Solana Pay QR codes for USDC Devnet collection. RugPulse uses Android vibration and acceleration hardware to present risk alerts and open a review of an exit to Paper USDC.

The debug build uses the Pocket Sense wallet QA origin. Its [Digital Asset Links file](https://pocket-sense-wallet-qa.vercel.app/.well-known/assetlinks.json) lists the certificate of the debug APK used for emulator QA. For another signing certificate or a release build, set `-PWALLET_IDENTITY_ORIGIN=https://your-app.example`. Serve `/.well-known/assetlinks.json` directly with HTTP 200 and `Content-Type: application/json`. Fake Wallet expects that exact content type. The file must declare `delegate_permission/common.handle_all_urls` for the APK package name and its signing certificate SHA-256 fingerprint. Use `apksigner verify --print-certs <apk>` to read the fingerprint. Serve the app logo at `/pocket-sense-logo.png` on the same origin.

## Testing status

The signed judging APK passed a clean emulator install, Fake Wallet Devnet verification and BillSnap off-chain message signing. Emulator checks also cover a Solflare QR preview, multi-pool demo alerts, replay and haptic profiles. Physical Seeker vibration and shake tests are pending.
