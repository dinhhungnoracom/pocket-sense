'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { createPulseHandler, summarizePool } = require('./pulse');

test('counts recent removals once and marks truncated history', () => {
  const now = Date.parse('2026-12-09T02:00:00Z');
  const event = (id, seconds, usd, kind = 'remove') => ({
    id, attributes: { kind, block_timestamp: new Date(now - seconds * 1000).toISOString(), volume_in_usd: usd },
  });
  const pool = summarizePool({ address: 'pool', reserve_in_usd: '64000' }, {
    data: [event('a', 12, '400'), event('a', 12, '400'), event('b', 35, '900'), event('c', 60, '500', 'add')],
    meta: { next_cursor: 'next' },
  }, now);
  assert.equal(pool.removals.usd, 1300);
  assert.equal(pool.removals.count, 2);
  assert.equal(pool.removals.lastAtMs - pool.removals.firstAtMs, 23000);
  assert.equal(pool.removals.partial, true);
  assert.equal(summarizePool({ address: 'pool', reserve_in_usd: '64000' }, null, now).eventsAvailable, false);
  assert.equal(summarizePool({ address: 'pool', reserve_in_usd: '64000' }, { data: [] }, now).eventsAvailable, true);
});

test('keeps reserve coverage when a pool does not support removal events', async () => {
  const mint = 'DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263';
  const addresses = ['So11111111111111111111111111111111111111112', 'EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v'];
  let discoveryCalls = 0;
  const handler = createPulseHandler(async (path) => {
    if (path.endsWith('/pools')) {
      discoveryCalls++;
      return { data: addresses.map(address => ({
        attributes: { address, reserve_in_usd: '8000' },
        relationships: { base_token: { data: { id: 'solana_' + mint } } },
      })) };
    }
    if (path.includes('liquidity_events') && path.includes(addresses[1])) throw new Error('Unsupported DEX');
    return { data: [] };
  });
  const snapshot = await handler(mint);
  assert.deepEqual(snapshot.pools.map(pool => pool.eventsAvailable), [true, false]);
  assert.deepEqual(snapshot.pools.map(pool => pool.liquidityUsd), [8000, 8000]);
  assert.strictEqual(await handler(mint), snapshot);
  assert.equal(discoveryCalls, 1);
});
