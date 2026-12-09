'use strict';

const solanaAddressPattern = /^[1-9A-HJ-NP-Za-km-z]{32,44}$/;
const windowMs = 300000;

function summarizePool(attributes, events, now) {
  const reserve = attributes.reserve_in_usd == null ? NaN : Number(attributes.reserve_in_usd);
  const entries = Array.isArray(events?.data) ? events.data : null;
  const listedRemovals = (entries ?? []).filter((entry) => entry?.attributes?.kind === 'remove');
  const unique = new Map(listedRemovals.filter((entry) => entry.id).map((entry) => [entry.id, entry.attributes]));
  const recent = [...unique.values()].flatMap((event) => {
    const atMs = Date.parse(event.block_timestamp);
    const usd = Number(event.volume_in_usd);
    return atMs >= now - windowMs && atMs <= now && Number.isFinite(usd) && usd > 0 ? [{ atMs, usd }] : [];
  });
  const removedUsd = recent.reduce((total, event) => total + event.usd, 0);
  const oldest = Math.min(...listedRemovals.map((entry) => Date.parse(entry.attributes.block_timestamp)).filter(Number.isFinite));
  return {
    address: attributes.address,
    name: attributes.name || attributes.address,
    liquidityUsd: Number.isFinite(reserve) && reserve >= 0 ? reserve : null,
    eventsAvailable: entries !== null,
    removals: recent.length === 0 ? null : {
      usd: removedUsd,
      count: recent.length,
      firstAtMs: Math.min(...recent.map((event) => event.atMs)),
      lastAtMs: Math.max(...recent.map((event) => event.atMs)),
      partial: Boolean(events?.meta?.next_cursor) && oldest >= now - windowMs,
    },
  };
}

async function fetchPulseSnapshot(mint, fetchCoinGecko) {
  const network = '/onchain/networks/solana';
  const signal = AbortSignal.timeout(12000);
  const get = (endpoint) => fetchCoinGecko(endpoint, signal);
  const pools = await get(`${network}/tokens/${mint}/pools`);
  const tokenId = `solana_${mint}`;
  const candidates = (pools.data ?? []).filter((candidate) =>
    solanaAddressPattern.test(candidate.attributes?.address || '') &&
    [candidate.relationships?.base_token?.data?.id, candidate.relationships?.quote_token?.data?.id].includes(tokenId)
  ).slice(0, 5);
  const [pool] = candidates;
  if (!pool) return null;

  const poolPath = `${network}/pools/${pool.attributes.address}`;
  const [candles, trades, ...events] = await Promise.allSettled([
    get(`${poolPath}/ohlcv/minute?aggregate=1&limit=65&currency=usd&token=${mint}`),
    get(`${poolPath}/trades`),
    ...candidates.map(({ attributes }) =>
      get(`${network}/pools/${attributes.address}/liquidity_events?kind=remove&per_page=50`)
    ),
  ]);
  const now = Date.now();
  const ohlcv = candles.value?.data?.attributes?.ohlcv_list ?? [];
  const closes = ohlcv.filter(([time, , , , close]) =>
    Number.isFinite(time) && time * 1000 <= now && Number.isFinite(close) && close > 0
  ).sort((a, b) => b[0] - a[0]);
  const [latest] = closes;
  const freshPrice = latest && now - latest[0] * 1000 <= 120000;
  function change(minutes) {
    if (!freshPrice) return null;
    const target = latest[0] - minutes * 60;
    const older = closes.find(([time]) => time <= target && time >= target - 120);
    return older ? (latest[4] / older[4] - 1) * 100 : null;
  }

  let sellUsd = 0;
  let buyUsd = 0;
  for (const { attributes: trade } of trades.value?.data ?? []) {
    const time = Date.parse(trade?.block_timestamp);
    const volume = Number(trade?.volume_in_usd);
    if (trade?.is_anomalous || !Number.isFinite(time) || time < now - 300000 || time > now ||
        !Number.isFinite(volume) || volume <= 0) continue;
    if (trade.from_token_address === mint && trade.to_token_address !== mint) sellUsd += volume;
    if (trade.to_token_address === mint && trade.from_token_address !== mint) buyUsd += volume;
  }
  const reserve = Number(pool.attributes.reserve_in_usd);
  return {
    mint,
    pool: pool.attributes.address,
    observedAtMs: now,
    priceUsd: freshPrice ? latest[4] : null,
    change5m: change(5),
    change1h: change(60),
    sellShare5m: sellUsd + buyUsd > 0 ? sellUsd / (sellUsd + buyUsd) : null,
    liquidityUsd: Number.isFinite(reserve) && reserve > 0 ? reserve : null,
    pools: candidates.map(({ attributes }, index) => summarizePool(attributes, events[index]?.value, now)),
  };
}


function createPulseHandler(fetchCoinGecko) {
  const cached = new Map();
  const requests = new Map();
  return async function handlePulse(mint) {
    const last = cached.get(mint);
    if (last && Date.now() - last.observedAtMs < 30_000) return last;
    if (!requests.has(mint)) {
      const request = fetchPulseSnapshot(mint, fetchCoinGecko).then((snapshot) => {
        if (snapshot) {
          cached.delete(mint);
          if (cached.size >= 128) cached.delete(cached.keys().next().value);
          cached.set(mint, snapshot);
        }
        return snapshot;
      }).finally(() => requests.delete(mint));
      requests.set(mint, request);
    }
    return requests.get(mint);
  };
}

function createPulseRoute(fetchCoinGecko, sendJson) {
  const handlePulse = createPulseHandler(fetchCoinGecko);
  return async function pulseRoute(url, res) {
    const mint = url.searchParams.get('mint') || '';
    if (!solanaAddressPattern.test(mint)) return sendJson(res, 400, { error: 'Invalid Solana mint' });
    const data = await handlePulse(mint);
    return data
      ? sendJson(res, 200, data)
      : sendJson(res, 404, { error: 'No CoinGecko pool for this mint' });
  };
}

module.exports = { createPulseHandler, createPulseRoute, summarizePool };
