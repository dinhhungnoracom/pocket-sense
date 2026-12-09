const http = require('http');
const fs = require('fs');
const path = require('path');

function loadEnv() {
  const envPath = path.join(__dirname, '.env');
  if (!fs.existsSync(envPath)) return;
  const lines = fs.readFileSync(envPath, 'utf8').split(/\r?\n/);
  for (const line of lines) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith('#')) continue;
    const eqIndex = trimmed.indexOf('=');
    if (eqIndex === -1) continue;
    const key = trimmed.slice(0, eqIndex).trim();
    const value = trimmed.slice(eqIndex + 1).trim().replace(/^["']|["']$/g, '');
    if (!process.env[key]) process.env[key] = value;
  }
}

loadEnv();

const PORT = Number(process.env.PORT || 8787);
const HOST = process.env.HOST || 'localhost';
const PUBLIC_ORIGIN = process.env.PROXY_PUBLIC_ORIGIN
  ? new URL(process.env.PROXY_PUBLIC_ORIGIN).origin
  : '';
if (PUBLIC_ORIGIN && !/^https?:\/\//.test(PUBLIC_ORIGIN)) {
  throw new Error('PROXY_PUBLIC_ORIGIN must be an HTTP or HTTPS origin');
}
const API_KEY = process.env.COINGECKO_API_KEY || '';
const API_TIER = (process.env.COINGECKO_API_TIER || 'pro').toLowerCase();
const API_HOST =
  API_TIER === 'demo' ? 'api.coingecko.com' : 'pro-api.coingecko.com';
const AUTH_HEADER =
  API_TIER === 'demo' ? 'x-cg-demo-api-key' : 'x-cg-pro-api-key';
const SOLANA_DEVNET_RPC = 'https://api.devnet.solana.com';

const cache = new Map();
const imageCache = new Map();
const CACHE_TTL_MS = 30000;

function getCached(key) {
  const entry = cache.get(key);
  if (!entry) return null;
  if (Date.now() > entry.expiresAt) {
    cache.delete(key);
    return null;
  }
  return entry.data;
}

function setCached(key, data, ttlMs = CACHE_TTL_MS) {
  cache.set(key, { data, expiresAt: Date.now() + ttlMs });
}

const LENS_PRESETS = [
  {
    id: 'solana',
    objectLabel: 'Seeker / Phone',
    category: 'Layer 1',
    symbol: 'SOL',
    name: 'Solana',
    mint: 'So11111111111111111111111111111111111111112',
    coingeckoId: 'solana',
    summary: 'Native gas & staking asset powering Solana Mobile & Seeker.',
  },
  {
    id: 'gold',
    objectLabel: 'Gold / Jewelry',
    category: 'RWA Gold',
    symbol: 'PAXG',
    name: 'PAX Gold',
    mint: '5GgRAEmv8ZxF2PR5hY72Qs5x1bnQ6UK2RbTPoqJ3wSwW',
    coingeckoId: 'pax-gold',
    useMarketEndpoint: true,
    summary: 'Tokenized physical gold backed 1:1 by physical gold reserves.',
  },
  {
    id: 'bonk',
    objectLabel: 'Dog / Meme',
    category: 'Solana Meme',
    symbol: 'BONK',
    name: 'Bonk',
    mint: 'DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263',
    coingeckoId: 'bonk',
    summary: 'Community dog token on Solana with deep DEX liquidity.',
  },
  {
    id: 'jup',
    objectLabel: 'Coffee / DeFi',
    category: 'Solana DeFi',
    symbol: 'JUP',
    name: 'Jupiter',
    mint: 'JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN',
    coingeckoId: 'jupiter-exchange-solana',
    summary: 'Leading Solana DEX aggregator routing swaps across onchain pools.',
  },
  {
    id: 'wif',
    objectLabel: 'Hat / Culture',
    category: 'Solana Meme',
    symbol: 'WIF',
    name: 'dogwifhat',
    mint: 'EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm',
    coingeckoId: 'dogwifcoin',
    summary: 'Solana culture token tracked across 2,000+ DEXes.',
  },
];

async function fetchCoinGecko(endpointPath, signal) {
  if (!API_KEY || API_KEY === 'your_coingecko_analyst_api_key_here') {
    throw new Error('COINGECKO_API_KEY is not configured in backend-proxy/.env');
  }
  const url = `https://${API_HOST}/api/v3${endpointPath}`;
  const res = await fetch(url, {
    signal,
    headers: {
      accept: 'application/json',
      [AUTH_HEADER]: API_KEY,
    },
  });
  if (!res.ok) {
    const body = await res.text();
    throw new Error(`CoinGecko API ${res.status}: ${body.slice(0, 200)}`);
  }
  return res.json();
}

async function solanaRpc(method, params) {
  const res = await fetch(SOLANA_DEVNET_RPC, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ jsonrpc: '2.0', id: 1, method, params }),
  });
  const json = await res.json();
  if (json.error) {
    throw new Error(json.error.message || 'Solana RPC error');
  }
  return json.result;
}

async function getMarketsMap() {
  const cached = getCached('presets:markets');
  if (cached) return cached;

  const ids = LENS_PRESETS.map((p) => p.coingeckoId).join(',');
  const marketById = {};
  try {
    const markets = await fetchCoinGecko(
      `/coins/markets?vs_currency=usd&ids=${encodeURIComponent(ids)}`
    );
    for (const m of markets) {
      marketById[m.id] = m;
    }
    setCached('presets:markets', marketById, 60000);
  } catch (err) {
    console.warn('[Markets warning]', err.message);
  }
  return marketById;
}

async function handleWalletBalances(address) {
  let solBalance = 0;
  let splTokenCount = 0;
  try {
    const balRes = await solanaRpc('getBalance', [address]);
    solBalance = Number(balRes?.value || 0) / 1e9;
  } catch (err) {
    console.warn('[Solana getBalance warning]', err.message);
  }

  try {
    const splRes = await solanaRpc('getTokenAccountsByOwner', [
      address,
      { programId: 'TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA' },
      { encoding: 'jsonParsed' },
    ]);
    splTokenCount = Array.isArray(splRes?.value) ? splRes.value.length : 0;
  } catch (_) {
    splTokenCount = 0;
  }

  const markets = await getMarketsMap();
  const solPriceUsd = Number(markets?.solana?.current_price || 0);

  return {
    address,
    network: 'solana:devnet',
    solBalance,
    solPriceUsd,
    solValueUsd: solBalance * solPriceUsd,
    splTokenCount,
    attribution: 'Data powered by CoinGecko',
  };
}

async function handleDevnetAirdrop(address) {
  const sig = await solanaRpc('requestAirdrop', [address, 1_000_000_000]);
  return {
    ok: true,
    amountSol: 1.0,
    signature: sig,
  };
}

async function handleLensPresets(hostHeader) {
  const marketById = await getMarketsMap();
  const baseOrigin = PUBLIC_ORIGIN || `http://${hostHeader || `localhost:${PORT}`}`;

  return {
    presets: LENS_PRESETS.map((p) => {
      const m = marketById[p.coingeckoId] || {};
      return {
        id: p.id,
        objectLabel: p.objectLabel,
        category: p.category,
        symbol: p.symbol,
        name: p.name,
        imageUrl: m.image ? `${baseOrigin}/api/logo/${p.id}` : '',
        priceUsd: Number(m.current_price || 0),
        priceChange24h: Number(m.price_change_percentage_24h || 0),
      };
    }),
    attribution: 'Data powered by CoinGecko',
  };
}

async function handleLogoRequest(id, res) {
  const preset = LENS_PRESETS.find((p) => p.id === id);
  if (!preset) {
    res.writeHead(404);
    return res.end('Logo not found');
  }

  const cachedImg = imageCache.get(id);
  if (cachedImg) {
    res.writeHead(200, {
      'Content-Type': cachedImg.contentType,
      'Cache-Control': 'public, max-age=3600',
    });
    return res.end(cachedImg.buffer);
  }

  const marketById = await getMarketsMap();
  const imgUrl = marketById[preset.coingeckoId]?.image;
  if (!imgUrl) {
    res.writeHead(404);
    return res.end('No CoinGecko logo available');
  }

  const upstream = await fetch(imgUrl);
  if (!upstream.ok) {
    res.writeHead(502);
    return res.end('Failed to fetch logo');
  }
  const contentType = upstream.headers.get('content-type') || 'image/png';
  const buffer = Buffer.from(await upstream.arrayBuffer());
  imageCache.set(id, { buffer, contentType });

  res.writeHead(200, {
    'Content-Type': contentType,
    'Cache-Control': 'public, max-age=3600',
  });
  return res.end(buffer);
}

function computeSafety(liquidityUsd, volume24hUsd, priceChange24h) {
  if (!liquidityUsd && !volume24hUsd) {
    return null;
  }
  const reasons = [];
  let score = 50;

  if (liquidityUsd >= 5000000) {
    score += 30;
    reasons.push('Deep DEX pool liquidity (>$5M)');
  } else if (liquidityUsd >= 250000) {
    score += 15;
    reasons.push('Healthy onchain liquidity (>$250K)');
  } else if (liquidityUsd > 0) {
    score -= 15;
    reasons.push('Thin pool liquidity — watch slippage');
  }

  if (volume24hUsd >= 1000000) {
    score += 15;
    reasons.push('Active 24h trading volume');
  } else if (volume24hUsd > 0) {
    score += 5;
    reasons.push('Moderate 24h trading activity');
  }

  if (typeof priceChange24h === 'number' && Number.isFinite(priceChange24h)) {
    if (Math.abs(priceChange24h) > 25) {
      score -= 20;
      reasons.push(`High 24h volatility (${priceChange24h.toFixed(1)}%)`);
    } else {
      score += 5;
      reasons.push('Normal 24h price volatility');
    }
  }

  score = Math.max(5, Math.min(98, score));
  const level = score >= 75 ? 'SAFE' : score >= 45 ? 'CAUTION' : 'HIGH_RISK';
  return { score, level, reasons };
}

async function handleLensScan(query, hostHeader) {
  const cleanQuery = (query || 'solana').trim();
  const baseOrigin = PUBLIC_ORIGIN || `http://${hostHeader || `localhost:${PORT}`}`;
  const isSolanaMint = /^[1-9A-HJ-NP-Za-km-z]{32,44}$/.test(cleanQuery);
  const lower = cleanQuery.toLowerCase();
  const cacheKey = `lens:${isSolanaMint ? 'mint:' + cleanQuery : 'keyword:' + lower}`;
  const cached = getCached(cacheKey);
  if (cached) return { ...cached, cached: true };

  const preset = LENS_PRESETS.find(
    (p) => isSolanaMint
      ? p.mint === cleanQuery
      : p.id === lower || p.symbol.toLowerCase() === lower || p.objectLabel.toLowerCase().includes(lower)
  );

  const targetMint = isSolanaMint ? cleanQuery : preset?.mint;

  let result;

  if (preset?.useMarketEndpoint && !isSolanaMint) {
    const market = await fetchCoinGecko(
      `/coins/markets?vs_currency=usd&ids=${encodeURIComponent(preset.coingeckoId)}`
    );
    const coin = market[0];
    if (!coin) throw new Error('Token not found on CoinGecko');
    const liquidityUsd = coin.total_volume || 0;
    const volume24hUsd = coin.total_volume || 0;
    const priceChange24h = coin.price_change_percentage_24h || 0;
    const safety = computeSafety(liquidityUsd, volume24hUsd, priceChange24h);

    result = {
      objectLabel: preset.objectLabel,
      category: preset.category,
      name: coin.name,
      symbol: (coin.symbol || preset.symbol).toUpperCase(),
      mint: preset.mint,
      imageUrl: `${baseOrigin}/api/logo/${preset.id}`,
      priceUsd: coin.current_price || 0,
      priceChange24h,
      liquidityUsd,
      volume24hUsd,
      marketCapUsd: coin.market_cap || 0,
      summary: preset.summary,
      safety,
      source: 'CoinGecko Markets API',
      attribution: 'Data powered by CoinGecko',
    };
  } else if (targetMint) {
    const onchain = await fetchCoinGecko(
      `/onchain/networks/solana/tokens/${encodeURIComponent(targetMint)}`
    );
    const attr = onchain?.data?.attributes || {};
    const priceUsd = Number(attr.price_usd || 0);
    const liquidityUsd = Number(attr.total_reserve_in_usd || 0);
    const volume24hUsd = Number(attr.volume_usd?.h24 || 0);
    const marketCapUsd = Number(attr.fdv_usd || attr.market_cap_usd || 0);
    let imageUrl = preset ? `${baseOrigin}/api/logo/${preset.id}` : attr.image_url || '';

    let priceChange24h = 0;
    if (preset?.coingeckoId) {
      const marketById = await getMarketsMap();
      const coin = marketById[preset.coingeckoId];
      if (coin) {
        priceChange24h = Number(coin.price_change_percentage_24h || 0);
      }
    }

    const safety = computeSafety(liquidityUsd, volume24hUsd, priceChange24h);

    result = {
      objectLabel: preset ? preset.objectLabel : 'Solana Onchain Token',
      category: preset ? preset.category : 'Onchain Scan',
      name: attr.name || preset?.name || 'Unknown Token',
      symbol: (attr.symbol || preset?.symbol || 'TOKEN').toUpperCase(),
      mint: targetMint,
      imageUrl,
      priceUsd,
      priceChange24h,
      liquidityUsd,
      volume24hUsd,
      marketCapUsd,
      summary:
        preset?.summary ||
        'Live Solana onchain token metrics fetched via CoinGecko Onchain API.',
      safety,
      source: 'CoinGecko Onchain API (solana)',
      attribution: 'Data powered by CoinGecko',
    };
  } else {
    const search = await fetchCoinGecko(`/search?query=${encodeURIComponent(cleanQuery)}`);
    const topCoin = search?.coins?.[0];
    if (!topCoin) throw new Error(`No token found for "${cleanQuery}"`);

    const market = await fetchCoinGecko(
      `/coins/markets?vs_currency=usd&ids=${encodeURIComponent(topCoin.id)}`
    );
    const coin = market[0];
    const liquidityUsd = coin?.total_volume || 0;
    const volume24hUsd = coin?.total_volume || 0;
    const priceChange24h = coin?.price_change_percentage_24h || 0;
    const safety = computeSafety(liquidityUsd, volume24hUsd, priceChange24h);

    result = {
      objectLabel: `Detected: ${cleanQuery}`,
      category: 'Market Search',
      name: coin?.name || topCoin.name,
      symbol: (coin?.symbol || topCoin.symbol || '').toUpperCase(),
      mint: 'Solana / Multi-chain',
      imageUrl: coin?.image || topCoin.large || topCoin.thumb || '',
      priceUsd: coin?.current_price || 0,
      priceChange24h,
      liquidityUsd,
      volume24hUsd,
      marketCapUsd: coin?.market_cap || 0,
      summary: 'Matched via CoinGecko live market search.',
      safety,
      source: 'CoinGecko Search & Markets API',
      attribution: 'Data powered by CoinGecko',
    };
  }

  setCached(cacheKey, result);
  return { ...result, cached: false };
}

const SPLIT_COINGECKO_IDS = {
  SOL: 'solana',
  USDC: 'usd-coin',
  BONK: 'bonk',
  JUP: 'jupiter-exchange-solana',
  WIF: 'dogwifcoin',
  PAXG: 'pax-gold',
};

async function handleSplitQuote(amount, currency, people, tokenSymbol) {
  if (!Number.isFinite(amount) || amount <= 0) {
    throw new Error('Bill amount must be greater than 0');
  }
  const fiatKey = currency.toLowerCase();
  const cgId = SPLIT_COINGECKO_IDS[tokenSymbol] || 'solana';
  const cacheKey = `split-rates:${fiatKey}`;
  let rates = getCached(cacheKey);
  if (!rates) {
    const ids = Object.values(SPLIT_COINGECKO_IDS).join(',');
    rates = await fetchCoinGecko(
      `/simple/price?ids=${encodeURIComponent(ids)}&vs_currencies=${encodeURIComponent(fiatKey)},usd`
    );
    setCached(cacheKey, rates, 30000);
  }

  const perPersonFiat = amount / people;
  const usdcInFiat = Number(rates?.['usd-coin']?.[fiatKey] || 0);
  const tokenInFiat = Number(rates?.[cgId]?.[fiatKey] || 0);
  const perPersonUsdc = usdcInFiat > 0 ? perPersonFiat / usdcInFiat : null;
  const perPersonTokenAmount = tokenInFiat > 0 ? perPersonFiat / tokenInFiat : null;

  return {
    totalFiat: amount,
    currency,
    people,
    perPersonFiat,
    perPersonUsdc,
    tokenSymbol,
    tokenPriceInFiat: tokenInFiat > 0 ? tokenInFiat : null,
    perPersonTokenAmount,
    attribution: 'Data powered by CoinGecko',
  };
}

const pulseModule = process.env.PULSE_MODULE_PATH || path.join(__dirname, 'pulse.js');
const { createPulseRoute } = require(pulseModule);
const pulseRoute = createPulseRoute(fetchCoinGecko, sendJson);

function sendJson(res, statusCode, payload) {
  res.writeHead(statusCode, {
    'Content-Type': 'application/json; charset=utf-8',
    'Access-Control-Allow-Origin': '*',
  });
  res.end(JSON.stringify(payload, null, 2));
}

const server = http.createServer(async (req, res) => {
  try {
    const parsedUrl = new URL(req.url, `http://localhost:${PORT}`);
    const pathname = parsedUrl.pathname;

    if (pathname === '/health') {
      return sendJson(res, 200, {
        ok: true,
        service: 'pocket-sense-proxy',
        tier: API_TIER,
        keyConfigured: Boolean(API_KEY && API_KEY !== 'your_coingecko_analyst_api_key_here'),
      });
    }

    if (pathname === '/api/lens/presets') {
      const data = await handleLensPresets(req.headers.host);
      return sendJson(res, 200, data);
    }

    if (pathname.startsWith('/api/logo/')) {
      const id = pathname.replace('/api/logo/', '').trim().toLowerCase();
      return await handleLogoRequest(id, res);
    }

    if (pathname === '/api/lens/scan') {
      const query = parsedUrl.searchParams.get('query') || 'solana';
      const data = await handleLensScan(query, req.headers.host);
      return sendJson(res, 200, data);
    }

    if (pathname === '/api/pulse/snapshot') {
      return await pulseRoute(parsedUrl, res);
    }

    if (pathname.startsWith('/api/wallet/') && pathname.endsWith('/balances')) {
      const address = pathname.split('/')[3];
      const data = await handleWalletBalances(address);
      return sendJson(res, 200, data);
    }

    if (pathname.startsWith('/api/wallet/') && pathname.endsWith('/airdrop')) {
      const address = pathname.split('/')[3];
      const data = await handleDevnetAirdrop(address);
      return sendJson(res, 200, data);
    }

    if (pathname === '/api/split/quote') {
      const amount = Number(parsedUrl.searchParams.get('amount') || 0);
      const currency = (parsedUrl.searchParams.get('currency') || 'USD').toUpperCase();
      const people = Math.max(1, Math.min(20, Number(parsedUrl.searchParams.get('people') || 2)));
      const tokenSymbol = (parsedUrl.searchParams.get('token') || 'SOL').toUpperCase();
      const data = await handleSplitQuote(amount, currency, people, tokenSymbol);
      return sendJson(res, 200, data);
    }

    return sendJson(res, 404, { error: 'Not found' });
  } catch (err) {
    console.error('[Proxy Error]', err.message);
    return sendJson(res, 500, { error: err.message });
  }
});

server.listen(PORT, HOST, () => {
  console.log(`Pocket Sense Proxy (Lens, BillSnap, RugPulse) on http://${HOST}:${PORT}`);
  console.log(
    `CoinGecko API Key configured: ${Boolean(
      API_KEY && API_KEY !== 'your_coingecko_analyst_api_key_here'
    )} (tier: ${API_TIER})`
  );
});
