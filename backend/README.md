# Pocket Sense proxy

Run the proxy with Node.js 22 or later.

```sh
cp backend/.env.example backend/.env
# Set COINGECKO_API_KEY in backend/.env.
node backend/server.js
```

The default listener is `localhost:8787`. For hosting behind HTTPS, set `HOST=0.0.0.0` if the host requires it, use its assigned `PORT`, and set `PROXY_PUBLIC_ORIGIN` to the public HTTPS origin so Android can load token images. Keep real credentials in host secrets.

RugPulse is implemented in `pulse.js`. The route returns up to five pools. When an event feed is unavailable, the response retains reserve snapshots and the app marks their movements as estimates. Run `node --test backend/pulse.test.js` to check aggregation and fallback behavior.
