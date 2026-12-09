# RugPulse proxy

The Pulse module is versioned here. The local Pocket Sense proxy lives in the sibling `backend-proxy` directory, where its CoinGecko credentials stay on the server.

Wire the module into the proxy's request router:

```js
const { createPulseRoute } = require('../kotlin-compose-minimal/backend/pulse.js');
const pulseRoute = createPulseRoute(fetchCoinGecko, sendJson);
// Inside the existing async request handler, with its standard error handling.
if (parsedUrl.pathname === '/api/pulse/snapshot') return await pulseRoute(parsedUrl, res);
```

Pass the optional second argument from `fetchCoinGecko(path, signal)` through to `fetch` as its abort signal. When deploying the proxy separately, package `pulse.js` with it and load the module from that path. The local proxy accepts an absolute `PULSE_MODULE_PATH` override.

The endpoint returns up to five pools. An unavailable withdrawal feed leaves reserve snapshots available. The app compares reserve samples gathered while that token is being viewed and saves alert timelines locally. Run the backend checks with `node --test backend/pulse.test.js`.
