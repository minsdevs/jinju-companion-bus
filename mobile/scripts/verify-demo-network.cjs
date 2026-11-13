// Offline Expo config regression: no map credential, network request or emulator action.
const assert = require('node:assert/strict');
const path = require('node:path');
const fs = require('node:fs/promises');
const { withPlugins, compileModsAsync } = require('expo/config-plugins');
const projectRoot = path.resolve(__dirname, '..');
async function inspect(origin) {
  process.env.EXPO_PUBLIC_API_URL = origin;
  process.env.NAVER_MAP_CLIENT_ID = '';
  const base = require('../app.config.js')();
  const config = withPlugins({ ...base, _internal: { projectRoot } }, base.plugins);
  const result = await compileModsAsync(config, { projectRoot, platforms: ['android'], introspect: true, ignoreExistingNativeFiles: true });
  return result._internal.modResults.android.manifest.manifest.application[0].$;
}
(async () => {
  const local = await inspect('http://10.0.2.2:8080');
  assert.equal(local['android:networkSecurityConfig'], '@xml/demo_emulator_network');
  for (const origin of ['https://example.com', 'http://example.com', 'http://user:password@10.0.2.2:8080', '']) {
    const app = await inspect(origin);
    assert.notEqual(app['android:networkSecurityConfig'], '@xml/demo_emulator_network');
    assert.notEqual(app['android:usesCleartextTraffic'], 'true');
  }
  const xml = await fs.readFile(path.join(projectRoot, 'android/app/src/main/res/xml/demo_emulator_network.xml'), 'utf8');
  assert.match(xml, /<base-config cleartextTrafficPermitted="false"/);
  assert.match(xml, /<domain includeSubdomains="false">10\.0\.2\.2<\/domain>/);
  assert.equal((xml.match(/<domain /g) || []).length, 1);
  console.log('PASS: emulator-only HTTP config; HTTPS/remote/credential/missing origins keep protection; generated XML defaults deny');
})().catch(error => { console.error(error.message); process.exitCode = 1; });
