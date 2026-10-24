const base = require('./app.json').expo;
const { withEntitlementsPlist } = require('expo/config-plugins');
// Local notifications need no APNs entitlement; keep free Personal Team signing.
function localNotificationsOnly(config) {
  return withEntitlementsPlist(config, config => {
    delete config.modResults['aps-environment'];
    return config;
  });
}
// Client ID is supplied locally at prebuild time. Never commit ID/Secret values.
module.exports = () => {
  const clientId = process.env.NAVER_MAP_CLIENT_ID?.trim();
  return {
    ...base,
    plugins: [...base.plugins, ...(clientId ? [['@mj-studio/react-native-naver-map', { client_id: clientId }]] : []), localNotificationsOnly],
  };
};
