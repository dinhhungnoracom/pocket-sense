# Pocket Sense proxy

Run the proxy with Node.js 22 or later.

```sh
cp backend/.env.example backend/.env
# Set COINGECKO_API_KEY in backend/.env.
node backend/server.js
```

The default listener is `localhost:8787`. For hosting behind HTTPS, set `HOST=0.0.0.0` if the host requires it, use its assigned `PORT`, and set `PROXY_PUBLIC_ORIGIN` to the public HTTPS origin so Android can load token images. Keep real credentials in host secrets.

For Vercel, stage `server.js`, `pulse.js`, `api/pocket-sense.js` and `vercel.json` with their relative paths. Copy the Android asset `app/src/main/res/drawable-nodpi/pocket_sense_logo.png` to the staging root as `pocket-sense-logo.png`. Set `COINGECKO_API_KEY` as a production secret, `PROXY_PUBLIC_ORIGIN` to the public HTTPS origin, and `WALLET_CERT_SHA256` to the release certificate fingerprint in uppercase colon-separated format. The function serves the wallet association at `/.well-known/assetlinks.json`.

Build the release APK with `./gradlew assembleRelease -PPROXY_RELEASE_URL=https://your-proxy.example -PWALLET_IDENTITY_ORIGIN=https://your-identity.example` from the repository root. Sign it with the certificate registered on the identity origin. That origin must serve the association directly with HTTP 200 and `Content-Type: application/json`, and serve the app logo at `/pocket-sense-logo.png`.

RugPulse is implemented in `pulse.js`. The route returns up to five pools. When an event feed is unavailable, the response retains reserve snapshots and the app marks their movements as estimates. Run `node --test backend/*.test.js` to check aggregation, fallback behavior and the hosting adapter.
