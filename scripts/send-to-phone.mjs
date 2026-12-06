// Send a file to a LocalSend receiver (default 192.168.1.6:53317) using Node's TLS stack.
import https from 'node:https';
import fs from 'node:fs';
import crypto from 'node:crypto';

const file = process.argv[2] || 'C:\\Users\\Admin\\Desktop\\TV-Settings.apk';
const ip = process.argv[3] || '192.168.1.6';
const PORT = 53317;
const stat = fs.statSync(file);
const senderId = crypto.randomUUID();
const fileId = crypto.randomUUID();
const fingerprint = crypto.createHash('sha256').update(crypto.randomUUID()).digest('hex');

function request(method, path, body, headers = {}) {
  return new Promise((resolve, reject) => {
    const req = https.request(
      { hostname: ip, port: PORT, path, method, rejectUnauthorized: false, timeout: 180000, headers },
      (res) => {
        const chunks = [];
        res.on('data', (c) => chunks.push(c));
        res.on('end', () => resolve({
          status: res.statusCode,
          body: Buffer.concat(chunks).toString('utf8'),
        }));
      },
    );
    req.on('timeout', () => req.destroy(new Error('request timed out')));
    req.on('error', reject);
    if (body) req.write(body);
    req.end();
  });
}

console.log(`info: GET /api/localsend/v2/info (sender ${senderId})`);
const infoResp = await request('GET', `/api/localsend/v2/info?senderId=${senderId}`);
console.log(`info status=${infoResp.status} body=${infoResp.body}`);
let receiverId = '';
try { receiverId = JSON.parse(infoResp.body).fingerprint || ''; } catch {}

const prepareBody = JSON.stringify({
  info: {
    alias: 'Windows PC',
    version: '2.0',
    deviceModel: 'Windows',
    deviceType: 'desktop',
    fingerprint,
    port: PORT,
    protocol: 'https',
    download: false,
  },
  files: {
    [fileId]: {
      id: fileId,
      fileName: requirePathBasename(file),
      size: stat.size,
      fileType: 'application/vnd.android.package-archive',
      preview: null,
    },
  },
});
function requirePathBasename(p) { return p.split(/[\\/]/).pop(); }

const preparePath =
  `/api/localsend/v2/prepare-upload?senderId=${senderId}&receiverId=${receiverId}&fileIds=${fileId}`;
console.log(`prepare-upload: POST ${preparePath} (accept on the phone)`);
const prep = await request('POST', preparePath, prepareBody, { 'Content-Type': 'application/json' });
console.log(`prepare status=${prep.status} body=${prep.body}`);
const prepJson = JSON.parse(prep.body || '{}');
const token = prepJson.files && prepJson.files[fileId];
if (!prepJson.sessionId || !token) {
  throw new Error(`No session/token (status ${prep.status}) - was it accepted on the phone?`);
}

console.log('uploading...');
const data = fs.readFileSync(file);
const up = await request(
  'PUT',
  `/api/localsend/v2/upload?sessionId=${prepJson.sessionId}&fileId=${fileId}&token=${token}`,
  data,
  { 'Content-Type': 'application/vnd.android.package-archive', 'Content-Length': data.length },
);
console.log(`upload status=${up.status} body=${up.body}`);
console.log('DONE - file sent to phone.');
