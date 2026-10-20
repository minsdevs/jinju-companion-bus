import assert from 'node:assert/strict';
import test from 'node:test';
import { ServerClient, ServerError, apiOrigin, type LocalStore } from './serverClient';
function memory(): LocalStore {
  const data = new Map<string,string>();
  return { get: async key => data.get(key) ?? null, set: async (key,value) => { data.set(key,value); }, remove: async key => { data.delete(key); } };
}
const ok = (body: unknown) => new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } });
const selection = { boardingRouteStopId: '11', destinationRouteStopId: '12', candidateVehicleId: null };
test('selection response loss preserves request key across client restart and rejects a different target', async () => {
  const store = memory(); const keys: string[] = []; let lost = true;
  const transport: typeof fetch = async (url, init) => {
    if (String(url).endsWith('/installations')) return ok({ token: 'private-token' });
    if (String(url).endsWith('/rides/active')) return ok({ ride: null });
    keys.push(new Headers(init?.headers).get('Idempotency-Key')!);
    if (lost) { lost = false; throw new TypeError('lost response'); }
    return ok({ rideId: 'same-ride' });
  };
  const first = new ServerClient('http://localhost:8080', store, () => 'one-key', transport);
  await first.connect();
  await assert.rejects(first.select(selection), /같은 탑승/);
  const restarted = new ServerClient('http://localhost:8080', store, () => 'different-key', transport);
  await assert.rejects(restarted.select({ ...selection, destinationRouteStopId: 'other' }), /이전 선택/);
  assert.equal((await restarted.retrySelection()).rideId, 'same-ride');
  assert.deepEqual(keys, ['one-key','one-key']);
});
test('ambiguous rating keeps the same ride/body through restart, never redirects credentials, and removes pending after success', async () => {
  const store = memory(); const bodies: string[] = []; let lost = true;
  const transport: typeof fetch = async (url, init) => {
    assert.equal(init?.redirect, 'error');
    if (String(url).endsWith('/installations')) return ok({ token: 'private-token' });
    if (String(url).endsWith('/rides/active')) return ok({ ride: null });
    assert.match(String(url), /\/rides\/fixed-ride\/rating$/);
    bodies.push(String(init?.body));
    if (lost) { lost = false; throw new TypeError('lost response'); }
    return ok({ rideId: 'fixed-ride', publicEligible: false });
  };
  const client = new ServerClient('https://test.example', store, () => 'key', transport);
  await client.connect();
  const body = { score: 3, reasonCodes: ['OTHER'], otherText: '시연' };
  await assert.rejects(client.rate('fixed-ride', body));
  const restarted = new ServerClient('https://test.example', store, () => 'new', transport);
  assert.deepEqual(await restarted.pendingRating('fixed-ride'), body);
  await assert.rejects(restarted.rate('fixed-ride', { ...body, score: 4 }), /같은 내용/);
  await restarted.rate('fixed-ride', body);
  assert.deepEqual(bodies, [JSON.stringify(body), JSON.stringify(body)]);
  assert.equal(await restarted.pendingRating('fixed-ride'), null);
});
test('separate origins do not share tokens and a 401 never silently creates a new installation', async () => {
  const store = memory(); let registrations = 0;
  const transport: typeof fetch = async (url, init) => {
    if (String(url).endsWith('/installations')) { registrations++; assert.equal(new Headers(init?.headers).has('Authorization'),false); return ok({ token: `token-${registrations}` }); }
    if (String(url).endsWith('/rides/active')) return ok({ ride: null });
    return new Response(JSON.stringify({ code: 'UNAUTHORIZED' }), { status:401 });
  };
  const a = new ServerClient('https://a.example', store, () => '', transport);
  const b = new ServerClient('https://b.example', store, () => '', transport);
  await a.connect(); await b.connect();
  await assert.rejects(a.stops('시청'), error => error instanceof ServerError && error.status === 401);
  assert.equal(registrations,2);
});
test('only HTTPS or local HTTP origins are accepted without embedded credentials or paths', () => {
  assert.equal(apiOrigin('http://192.168.0.9:8080/'),'http://192.168.0.9:8080');
  for (const url of ['http://example.com','https://user:pass@example.com','https://example.com/path','https://example.com/?token=x']) assert.throws(() => apiOrigin(url));
});
test('recovering an accepted selection clears its pending key so a later different ride is not blocked', async () => {
  const store = memory(); let accepted = false; let lose = true; let requestNumber = 0;
  const transport: typeof fetch = async (url) => {
    if (String(url).endsWith('/installations')) return ok({ token:'private-token' });
    if (String(url).endsWith('/rides/active')) return ok({ride:accepted ? { rideId:'restored',boarding:{routeStopId:'11'},destination:{routeStopId:'12'},vehicle:null } : null});
    if (String(url).endsWith('/rides')) { accepted=true; if(lose) {lose=false;throw new TypeError('response lost');} return ok({rideId:'new-ride'}); }
    throw new Error('unexpected request');
  };
  const api = new ServerClient('http://localhost:8080',store,() => `key-${++requestNumber}`,transport);
  await api.connect(); await assert.rejects(api.select(selection));
  assert.equal((await api.restore())!.rideId,'restored');
  assert.equal((await api.select({...selection,destinationRouteStopId:'13'})).rideId,'new-ride');
  assert.equal(requestNumber,2);
});
test('unsubmitted partial draft survives restart and stays isolated by ride and server', async () => {
  const store = memory();
  const a = new ServerClient('https://a.example',store,()=>'');
  const draft = { score:null,reasonCodes:['OTHER'],otherText:'아직 쓰는 중 ' };
  await a.saveRatingDraft('ride-a',draft);
  const restarted = new ServerClient('https://a.example',store,()=>'');
  assert.deepEqual(await restarted.ratingDraft('ride-a'),draft);
  assert.equal(await restarted.ratingDraft('ride-b'),null);
  assert.equal(await new ServerClient('https://b.example',store,()=>'').ratingDraft('ride-a'),null);
});
test('rapid asynchronous draft writes cannot overwrite the latest input or resurrect a cleared draft', async () => {
  const data = new Map<string,string>();
  const store:LocalStore = {
    get:async key=>data.get(key)??null,
    set:async(key,value)=>{ await new Promise(resolve=>setTimeout(resolve,value.includes('first')?20:1));data.set(key,value); },
    remove:async key=>{data.delete(key);},
  };
  const api=new ServerClient('https://a.example',store,()=>'');
  const first=api.saveRatingDraft('r',{score:3,reasonCodes:['OTHER'],otherText:'first'});
  const last=api.saveRatingDraft('r',{score:4,reasonCodes:['OTHER'],otherText:'last'});
  await Promise.all([first,last]);
  assert.equal((await api.ratingDraft('r'))!.otherText,'last');
  const saving=api.saveRatingDraft('r',{score:5,reasonCodes:[],otherText:''});
  await api.clearRatingDraft('r');await saving;
  assert.equal(await api.ratingDraft('r'),null);
});
test('failed submission restores immutable pending body ahead of draft, success removes both', async () => {
  const store=memory();let offline=true;
  const transport:typeof fetch=async url=>{
    if(String(url).endsWith('/installations'))return ok({token:'test-token'});
    if(String(url).endsWith('/rides/active'))return ok({ride:null});
    if(offline)throw new TypeError('offline');
    return ok({rideId:'r',score:3});
  };
  const api=new ServerClient('https://a.example',store,()=>'',transport);
  await api.connect();
  await api.saveRatingDraft('r',{score:4,reasonCodes:['OTHER'],otherText:'draft'});
  const body={score:3,reasonCodes:['OTHER'],otherText:'submitted'};
  await assert.rejects(api.rate('r',body));
  assert.deepEqual(await api.ratingDraft('r'),body);
  offline=false;await api.rate('r',body);
  assert.equal(await api.ratingDraft('r'),null);
});
test('a failed local draft write is reported and does not poison manual save retry', async () => {
  const backing=memory();let fail=true;
  const store:LocalStore={...backing,set:async(key,value)=>{if(fail)throw new Error('storage unavailable');await backing.set(key,value);}};
  const api=new ServerClient('https://a.example',store,()=>'');
  const draft={score:3,reasonCodes:['OTHER'],otherText:'keep this'};
  await assert.rejects(api.saveRatingDraft('r',draft),/storage unavailable/);
  fail=false;await api.saveRatingDraft('r',draft);
  assert.deepEqual(await api.ratingDraft('r'),draft);
});
test('server-confirmed submitted rating clears a local draft on restore without another POST', async () => {
  const store=memory();let active=false;let posts=0;
  const transport:typeof fetch=async(url,init)=>{
    if(String(url).endsWith('/installations'))return ok({token:'test-token'});
    if(String(url).endsWith('/rides/active'))return ok({ride:active?{rideId:'r',boarding:{routeStopId:'11'},destination:{routeStopId:'12'},vehicle:null}:null});
    assert.notEqual(init?.method,'POST');posts++;
    return ok({rideId:'r',status:'COMPLETED',rating:{submitted:true}});
  };
  const api=new ServerClient('https://a.example',store,()=>'',transport);
  await api.connect();active=true;await api.restore();active=false;
  await api.saveRatingDraft('r',{score:3,reasonCodes:['OTHER'],otherText:'draft'});
  await api.restore();assert.equal(await api.ratingDraft('r'),null);assert.equal(posts,1);
});
test('boarding sends optional one-shot coordinates only in the request, never to local storage; destination PATCH keeps the same ride', async()=>{
  const values=new Map<string,string>();const requests:{url:string;method:string;body:unknown}[]=[];
  const store:LocalStore={get:async key=>values.get(key)??null,set:async(key,value)=>{values.set(key,value);},remove:async key=>{values.delete(key);}};
  const transport:typeof fetch=async(url,init)=>{
    if(String(url).endsWith('/installations'))return ok({token:'test-token'});
    if(String(url).endsWith('/rides/active'))return ok({ride:null});
    requests.push({url:String(url),method:init?.method??'GET',body:JSON.parse(String(init?.body))});return ok({rideId:'r'});
  };
  const api=new ServerClient('https://a.example',store,()=>'',transport);await api.connect();
  await api.board('r');await api.board('r',{lat:1.234,lng:5.678,accuracyM:42});await api.changeDestination('r','later');
  assert.deepEqual(requests.map(r=>r.body),[{method:'USER_CONFIRM',deviceLocation:null},{method:'USER_CONFIRM',deviceLocation:{lat:1.234,lng:5.678,accuracyM:42}},{destinationRouteStopId:'later'}]);
  assert.equal(requests[2].method,'PATCH');assert.match(requests[2].url,/\/rides\/r\/destination$/);
  assert.equal([...values.values()].some(value=>value.includes('1.234')||value.includes('5.678')),false);
});
test('an old or ended notification cannot overwrite the saved current ride',async()=>{
  const store=memory();let active:{rideId:string;status:string}|null={rideId:'current',status:'RIDING'};
  const transport:typeof fetch=async url=>String(url).endsWith('/installations')?ok({token:'test-token'}):ok({ride:active});
  const api=new ServerClient('https://a.example',store,()=>'',transport);await api.connect();
  assert.equal(await api.restoreActiveFromAlert('old'),null);
  assert.equal((await api.restoreActiveFromAlert('current'))!.rideId,'current');
  active={rideId:'old',status:'COMPLETED'};assert.equal(await api.restoreActiveFromAlert('old'),null);
  active=null;assert.equal(await api.restoreActiveFromAlert('current'),null);
});
test('push registration and revocation use authenticated contract methods without storing or logging the push token',async()=>{
  const store=memory();const requests:RequestInit[]=[];
  const transport:typeof fetch=async(url,init)=>{
    if(String(url).endsWith('/installations'))return ok({token:'installation-test'});
    if(String(url).endsWith('/rides/active'))return ok({ride:null});
    assert.match(String(url),/\/installations\/me\/push-token$/);requests.push(init!);return new Response(null,{status:204});
  };
  const api=new ServerClient('https://test.example',store,()=>'',transport);
  assert.equal(await api.hasSavedInstallation(),false);await api.connect();assert.equal(await api.hasSavedInstallation(),true);
  await api.setPushToken({expoPushToken:'ExponentPushToken[synthetic-test]',platform:'IOS'});await api.removePushToken();
  assert.deepEqual(requests.map(request=>request.method),['PUT','DELETE']);
  assert.deepEqual(JSON.parse(String(requests[0].body)),{expoPushToken:'ExponentPushToken[synthetic-test]',platform:'IOS'});
  assert.equal(requests[1].body,undefined);
  for(const request of requests)assert.equal(new Headers(request.headers).get('Authorization'),'Bearer installation-test');
});

test('damaged pending selection cannot block authoritative active ride recovery or silently create a replacement', async()=>{
  for (const damaged of ['{broken', 'null', JSON.stringify({body:'{broken',key:'original'}), JSON.stringify({body:'null',key:'original'})]) {
    const values=new Map<string,string>();let posts=0;
    const store:LocalStore={get:async key=>values.get(key)??null,set:async(key,value)=>{values.set(key,value);},remove:async key=>{values.delete(key);}};
    const current={rideId:'current',status:'RIDING',boarding:{routeStopId:'11'},destination:{routeStopId:'12'},vehicle:null};
    const transport:typeof fetch=async(url)=>{
      if(String(url).endsWith('/installations'))return ok({token:'test-token'});
      if(String(url).endsWith('/rides/active'))return ok({ride:current});
      posts++;throw new Error('must not send a replacement selection');
    };
    const api=new ServerClient('https://a.example',store,()=> 'new-key',transport);
    await api.connect();
    const prefix=[...values.keys()].find(key=>key.endsWith('.token'))!.slice(0,-5);
    values.set(prefix+'selection',damaged);
    assert.deepEqual(await api.restore(),current);
    assert.equal(values.get(prefix+'selection'),damaged);
    await assert.rejects(api.retrySelection(),/저장된 선택 정보를 읽지 못했어요/);
    await assert.rejects(api.select(selection),/저장된 선택 정보를 읽지 못했어요/);
    assert.equal(posts,0);
    assert.equal(values.get(prefix+'selection'),damaged);
  }
});
