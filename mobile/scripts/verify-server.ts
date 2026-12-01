// Explicit integration check against disposable bootTestRun only. Never prints installation tokens.
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { writeFile } from 'node:fs/promises';
import { ServerClient, ServerError, type LocalStore } from '../src/serverClient';

async function main() {
const origin = process.env.TEST_API_ORIGIN;
if (!origin) throw new Error('Set TEST_API_ORIGIN to the disposable bootTestRun origin');
const data = new Map<string,string>();
const store: LocalStore = { get: async key => data.get(key) ?? null, set: async (key,value) => { data.set(key,value); }, remove: async key => { data.delete(key); } };
const statuses: { path: string; status: number }[] = [];
const transport: typeof fetch = async (url, options) => {
  const response = await fetch(url, options);
  statuses.push({ path: new URL(String(url)).pathname.replace(/[0-9a-f]{8}-[0-9a-f-]{27}/g, ':ride'), status:response.status });
  return response;
};
const api = new ServerClient(origin, store, randomUUID, transport);
await api.connect();
const stops = await api.stops('경상국립대');
assert.equal(stops.sourceMode,'DEMO');
assert.equal(stops.items.length,2);
const arrivals = await api.arrivals(stops.items[0].stopId);
assert.equal(arrivals.meta.sourceMode,'DEMO');
const bus = arrivals.arrivals.find(item => item.boardingRouteStopId && item.direction)!;
assert.ok(bus);
const route = await api.route(bus.routeId, bus.direction!.code);
const boarding = route.stops.find(stop => stop.routeStopId === bus.boardingRouteStopId)!;
const destination = route.stops.find(stop => stop.sequence > boarding.sequence)!;
assert.ok(destination);
const ride = await api.select({ boardingRouteStopId: boarding.routeStopId, destinationRouteStopId: destination.routeStopId, candidateVehicleId: bus.vehicle?.vehicleId ?? null });
assert.equal(ride.status,'SELECTED');
assert.equal((await api.restore())!.rideId,ride.rideId);
assert.equal((await api.board(ride.rideId)).status,'RIDING');
assert.equal((await api.complete(ride.rideId)).status,'COMPLETED');
const body = { score:3, reasonCodes:['OTHER'], otherText:'시험용 고정 입력' };
// Response is deliberately discarded after the actual server accepted the rating.
let discard = true;
const interrupted = new ServerClient(origin, store, randomUUID, async (url,options) => {
  const response = await transport(url,options);
  if (discard && String(url).endsWith('/rating')) { discard = false; throw new TypeError('simulated response loss'); }
  return response;
});
await assert.rejects(interrupted.rate(ride.rideId,body));
assert.deepEqual(await interrupted.pendingRating(ride.rideId),body);
const restarted = new ServerClient(origin, store, randomUUID, transport);
const saved = await restarted.rate(ride.rideId,body);
const replay = await restarted.rate(ride.rideId,body);
assert.deepEqual(replay,saved);
assert.equal(saved.publicEligible,false);
assert.equal(await restarted.pendingRating(ride.rideId),null);
await assert.rejects(restarted.rate(ride.rideId,{...body,score:4}), error => error instanceof ServerError && error.status === 409);
await assert.rejects(api.stops(' '), error => error instanceof ServerError && error.status === 400);
await assert.rejects(api.arrivals('999999999'), error => error instanceof ServerError && error.status === 404);
const unauthenticated = await fetch(origin + '/api/v1/rides/active');
assert.equal(unauthenticated.status,401);
const report = { sourceMode:'DEMO', installation:'token kept in memory, not printed', selectedRestored:true, board:'RIDING', complete:'COMPLETED', ratingResponseLossRetry:'same ride/body, replay matches', publicEligible:saved.publicEligible, invalidInput:400, missingStop:404, missingToken:401, statuses };
if (process.env.TEST_EVIDENCE_PATH) await writeFile(process.env.TEST_EVIDENCE_PATH,JSON.stringify(report,null,2)+'\n');
// Optional local-only lookup for a read-only DB count. Contains no installation token or private input.
if (process.env.TEST_RIDE_ID_PATH) await writeFile(process.env.TEST_RIDE_ID_PATH,ride.rideId+'\n',{mode:0o600});
console.log(JSON.stringify(report,null,2));
}
void main().catch(error => { console.error(error instanceof Error ? error.message : 'Integration check failed'); process.exitCode = 1; });
