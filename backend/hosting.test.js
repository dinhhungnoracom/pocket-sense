const assert = require('node:assert/strict');
const { test } = require('node:test');
const handler = require('./api/pocket-sense');

function request(url, method = 'GET') {
  return new Promise((resolve, reject) => {
    const response = {
      writeHead(status, headers) {
        this.status = status;
        this.headers = headers;
      },
      end(body) {
        resolve({ status: this.status, headers: this.headers, body });
      },
    };
    Promise.resolve(handler({ url, method }, response)).catch(reject);
  });
}

test('serves Android identity and forwards read-only proxy routes', async (t) => {
  const fingerprint = Array(32).fill('AB').join(':');
  const originalFingerprint = process.env.WALLET_CERT_SHA256;
  process.env.WALLET_CERT_SHA256 = fingerprint;
  t.after(() => {
    if (originalFingerprint === undefined) delete process.env.WALLET_CERT_SHA256;
    else process.env.WALLET_CERT_SHA256 = originalFingerprint;
  });
  const dal = await request('/api/pocket-sense?__pocket_path=/.well-known/assetlinks.json');
  assert.equal(dal.status, 200);
  assert.equal(dal.headers['Content-Type'], 'application/json');
  assert.deepEqual(JSON.parse(dal.body), [{
    relation: ['delegate_permission/common.handle_all_urls'],
    target: {
      namespace: 'android_app',
      package_name: 'com.kotlin_compose_minimal',
      sha256_cert_fingerprints: [fingerprint],
    },
  }]);
  const health = await request('/api/pocket-sense?__pocket_path=/health');
  assert.equal(health.status, 200);
  assert.equal(JSON.parse(health.body).service, 'pocket-sense-proxy');
  const nonGet = await request('/health', 'POST');
  assert.equal(nonGet.status, 405);
  const airdrop = await request('/api/wallet/test/airdrop');
  assert.equal(airdrop.status, 404);
});
