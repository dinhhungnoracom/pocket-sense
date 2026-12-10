const { handleRequest } = require('../server');

module.exports = function pocketSense(req, res) {
  const url = new URL(req.url, 'http://localhost');
  const route = url.searchParams.get('__pocket_path');
  url.searchParams.delete('__pocket_path');
  if (route) url.pathname = route;

  if (url.pathname === '/' && req.method === 'GET') {
    res.writeHead(302, { Location: 'https://github.com/dinhhungnoracom/pocket-sense' });
    return res.end();
  }

  if (url.pathname === '/.well-known/assetlinks.json' && req.method === 'GET') {
    const fingerprint = process.env.WALLET_CERT_SHA256;
    if (!/^(?:[A-F0-9]{2}:){31}[A-F0-9]{2}$/.test(fingerprint || '')) {
      res.writeHead(503);
      return res.end();
    }
    res.writeHead(200, { 'Content-Type': 'application/json', 'Cache-Control': 'public, max-age=300' });
    return res.end(JSON.stringify([{
      relation: ['delegate_permission/common.handle_all_urls'],
      target: {
        namespace: 'android_app',
        package_name: 'com.kotlin_compose_minimal',
        sha256_cert_fingerprints: [fingerprint],
      },
    }]));
  }

  return handleRequest(req, res, url);
};
