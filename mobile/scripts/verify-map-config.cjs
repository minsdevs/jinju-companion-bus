// Offline config inspection only; no native SDK build, map view, real Client ID or map request.
const assert = require('node:assert/strict');
const fs = require('node:fs/promises');
const path = require('node:path');
const crypto = require('node:crypto');
const { compileModsAsync, withPlugins } = require('expo/config-plugins');
const projectRoot = path.resolve(__dirname, '..');
const scratch = '/private/tmp/min46-sdk-preflight';
const integrity = 'dx2Tw6EF2G+9OhYxkN4Rqs78dAt0P3P30DaInIGENIVG1waupMoX9c212sJlQuSYE3Yh46OLmY3uyM+qO2cDww==';
async function main() {
  const bytes = await fs.readFile(path.join(scratch,'sdk.tgz'));
  assert.equal(crypto.createHash('sha512').update(bytes).digest('base64'),integrity);
  const pluginDir = path.join(scratch,'package');
  const expoRoot = path.dirname(require.resolve('expo/package.json'));
  const pluginsRoot = path.dirname(require.resolve('@expo/config-plugins/package.json',{paths:[expoRoot]}));
  await fs.mkdir(path.join(pluginDir,'node_modules/@expo'),{recursive:true});
  await fs.symlink(pluginsRoot,path.join(pluginDir,'node_modules/@expo/config-plugins'),'dir').catch(error=>{if(error.code!=='EEXIST')throw error;});
  const naver = require(path.join(pluginDir,'app.plugin.js')).default;
  const app = require('../app.json').expo;
  const location = app.plugins.find(item=>Array.isArray(item)&&item[0]==='expo-location');
  async function inspect(options, includeLocation) {
    let config = {name:'Map config preflight',slug:'map-config-preflight',ios:{bundleIdentifier:app.ios.bundleIdentifier},android:{package:'com.minsdevs.jinjucompanionbus.demo'},_internal:{projectRoot}};
    config = withPlugins(config,[...(includeLocation?[location]:[]),[naver,{client_id:'PRECHECK_NOT_A_KEY',...options}]]);
    return (await compileModsAsync(config,{projectRoot,platforms:['ios','android'],introspect:true,ignoreExistingNativeFiles:true}))._internal.modResults;
  }
  const mapping = await inspect({ios:{NSLocationWhenInUseUsageDescription:'PRECHECK_FOREGROUND'}},false);
  assert.notEqual(mapping.ios.infoPlist.NSLocationWhenInUseUsageDescription,'PRECHECK_FOREGROUND');
  assert.equal(mapping.ios.infoPlist.NSLocationAlwaysUsageDescription,'PRECHECK_FOREGROUND');
  const safe = await inspect({},true);
  const plist = safe.ios.infoPlist;
  assert.equal(plist.NMFNcpKeyId,'PRECHECK_NOT_A_KEY');
  assert.equal(plist.NMFClientId,'PRECHECK_NOT_A_KEY');
  assert.equal(plist.NSLocationWhenInUseUsageDescription,location[1].locationWhenInUsePermission);
  const meta = safe.android.manifest.manifest.application[0]['meta-data'];
  for(const name of ['com.naver.maps.map.NCP_KEY_ID','com.naver.maps.map.CLIENT_ID'])
    assert.ok(meta.some(item=>item.$['android:name']===name&&item.$['android:value']==='PRECHECK_NOT_A_KEY'));
  assert.ok(!safe.android.manifest.manifest['uses-permission']?.some(item=>item.$['android:name']==='android.permission.ACCESS_BACKGROUND_LOCATION'));
  const result={date:'2026-10-19',actor:'Codex AI',sdk:'@mj-studio/react-native-naver-map@2.9.1',expo:require('expo/package.json').version,integrityVerified:true,configIntrospectionPassed:true,newAndLegacyAuthKeysPresent:true,upstreamForegroundOptionWritesAlwaysKey:true,existingExpoLocationForegroundDescriptionPreserved:true,androidBackgroundLocationNotAdded:true,nativeBuildVerified:false,mapRenderingVerified:false,realKeyUsed:false,mapRequestsSent:false};
  await fs.writeFile(path.join(scratch,'result.json'),JSON.stringify(result,null,2)+'\n');
  console.log(JSON.stringify(result,null,2));
}
main().catch(error=>{console.error(error.message);process.exitCode=1;});
