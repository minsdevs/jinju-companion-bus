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
