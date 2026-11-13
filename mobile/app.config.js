const base = require('./app.json').expo;
const fs = require('node:fs/promises');
const path = require('node:path');
const { withAndroidManifest, withDangerousMod, withEntitlementsPlist } = require('expo/config-plugins');
// Local notifications need no APNs entitlement; keep free Personal Team signing.
function localNotificationsOnly(config) {
  return withEntitlementsPlist(config, config => {
    delete config.modResults['aps-environment'];
    return config;
  });
}
// Only the explicitly configured Android emulator DEMO origin may use HTTP.
// HTTPS and every other destination keep Android's cleartext protection.
function emulatorDemoNetwork(config) {
  let enabled = false;
  try {
    const url = new URL(process.env.EXPO_PUBLIC_API_URL ?? '');
    enabled = url.protocol === 'http:' && url.hostname === '10.0.2.2' && !url.username && !url.password;
  } catch { /* Missing/invalid address stays closed; the UI explains missing setup. */ }
  config = withAndroidManifest(config, config => {
    const app = config.modResults.manifest.application[0].$;
    if (enabled) {
      if (app['android:networkSecurityConfig'] && app['android:networkSecurityConfig'] !== '@xml/demo_emulator_network') throw new Error('Review the existing Android network security configuration before enabling emulator HTTP');
      app['android:networkSecurityConfig'] = '@xml/demo_emulator_network';
    } else if (app['android:networkSecurityConfig'] === '@xml/demo_emulator_network') delete app['android:networkSecurityConfig'];
    return config;
  });
  return withDangerousMod(config, ['android', async config => {
    if (enabled) {
      const dir = path.join(config.modRequest.platformProjectRoot, 'app/src/main/res/xml');
      await fs.mkdir(dir, { recursive: true });
      await fs.writeFile(path.join(dir, 'demo_emulator_network.xml'), `<?xml version="1.0" encoding="utf-8"?>
<network-security-config>
  <base-config cleartextTrafficPermitted="false" />
  <domain-config cleartextTrafficPermitted="true">
    <domain includeSubdomains="false">10.0.2.2</domain>
  </domain-config>
</network-security-config>
`);
    }
    return config;
  }]);
}
// Client ID is supplied locally at prebuild time. Never commit ID/Secret values.
module.exports = () => {
  const clientId = process.env.NAVER_MAP_CLIENT_ID?.trim();
  return {
    ...base,
    plugins: [...base.plugins, ...(clientId ? [['@mj-studio/react-native-naver-map', { client_id: clientId }]] : []), localNotificationsOnly, emulatorDemoNetwork],
  };
};
