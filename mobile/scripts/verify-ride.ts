// Disposable local DEMO only. No real device coordinates, tokens or Ride IDs in output.
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { writeFile } from 'node:fs/promises';
import { ServerClient, ServerError, type LocalStore } from '../src/serverClient';
async function main() {
  assert.equal(process.env.TEST_API_ORIGIN, 'http://127.0.0.1:8080', 'Use disposable local bootTestRun explicitly');
  const data = new Map<string,string>();
  const store: LocalStore = { get:async key=>data.get(key)??null,set:async(key,value)=>{data.set(key,value);},remove:async key=>{data.delete(key);} };
  const make = () => new ServerClient(process.env.TEST_API_ORIGIN!,store,randomUUID);
  const api=make();await api.connect();
  const stop=(await api.stops('시연 대학')).items[0];
  const bus=(await api.arrivals(stop.stopId)).arrivals.find(bus=>bus.direction&&bus.boardingRouteStopId)!;
  const route=await api.route(bus.routeId,bus.direction!.code);
  const boarding=route.stops.find(stop=>stop.routeStopId===bus.boardingRouteStopId)!;
  const later=route.stops.filter(stop=>stop.sequence>boarding.sequence);
  assert.ok(later.length>=2);
  const body={boardingRouteStopId:boarding.routeStopId,destinationRouteStopId:later[0].routeStopId,candidateVehicleId:null};
  const selected=await api.select(body);
  // Model a fresh installation using an independent store; never print either token.
  const otherData=new Map<string,string>();
  const otherStore:LocalStore={get:async key=>otherData.get(key)??null,set:async(key,value)=>{otherData.set(key,value);},remove:async key=>{otherData.delete(key);}};
  const other=new ServerClient(process.env.TEST_API_ORIGIN!,otherStore,randomUUID);
  assert.equal(await other.connect(),null);
  const token=(values:Map<string,string>)=>[...values].find(([key])=>key.endsWith('.token'))?.[1];
  assert.ok(!!token(data)&&!!token(otherData)&&token(data)!==token(otherData),'Independent installations must receive distinct nonempty tokens');
  const hidden=await fetch(`${process.env.TEST_API_ORIGIN}/api/v1/rides/${encodeURIComponent(selected.rideId)}`,{headers:{Authorization:`Bearer ${token(otherData)}`}});
  assert.equal(hidden.status,404);
  for(const request of [()=>other.board(selected.rideId),()=>other.complete(selected.rideId),()=>other.changeDestination(selected.rideId,later[0].routeStopId)]) {
    await assert.rejects(request,error=>error instanceof ServerError&&error.status===404);
  }
  assert.equal(await other.restore(),null);
  assert.equal((await api.board(selected.rideId)).status,'RIDING');
  const restored=await make().connect();assert.equal(restored!.rideId,selected.rideId);assert.equal(restored!.status,'RIDING');
  const changed=await api.changeDestination(selected.rideId,later[1].routeStopId);
  assert.equal(changed.rideId,selected.rideId);assert.equal(changed.destination.routeStopId,later[1].routeStopId);
  await assert.rejects(api.changeDestination(selected.rideId,boarding.routeStopId),error=>error instanceof ServerError&&error.status===400);
  assert.equal((await api.restore())!.destination.routeStopId,later[1].routeStopId);
  assert.equal((await api.restoreActiveFromAlert('old-notification')),null);
  assert.equal((await api.complete(selected.rideId)).status,'COMPLETED');
  assert.equal((await api.complete(selected.rideId)).status,'COMPLETED');
  assert.equal((await api.rate(selected.rideId,{score:5,reasonCodes:[]})).publicEligible,false);
  const cancelled=await api.select(body);assert.equal((await api.cancel(cancelled.rideId)).status,'CANCELLED');
  assert.equal((await api.restore())!.rating.canSubmit,false);
  await assert.rejects(api.rate(cancelled.rideId,{score:5,reasonCodes:[]}),error=>error instanceof ServerError&&error.status===409);
  const gpsRide=await api.select(body);
  const gps=await api.board(gpsRide.rideId,{lat:0,lng:0,accuracyM:100}); // synthetic API sample, not a user's location
  assert.equal(gps.verification.result,'UNCERTAIN');assert.equal(gps.vehicle,null);
  assert.equal(gps.verification.gpsEvidence,'INCONCLUSIVE');await api.cancel(gpsRide.rideId);
  const evidence={sourceMode:'DEMO',execution:'Codex AI / real local HTTP',independentInstallationToken:true,otherInstallationReadStatus:404,otherInstallationMutationsStatus:404,otherInstallationActiveRide:null,recreatedClientRestoresSameRidingRide:true,destinationPatchPreservesRide:true,invalidEarlierDestinationStatus:400,oldNotificationIgnored:true,repeatedCompleteStable:true,earlyCompletionRatingPublicEligible:false,cancelledRatingStatus:409,syntheticLocationDoesNotConfirmVehicle:true,gpsEvidence:gps.verification.gpsEvidence};
  if(process.env.TEST_EVIDENCE_PATH)await writeFile(process.env.TEST_EVIDENCE_PATH,JSON.stringify(evidence,null,2)+'\n');
  console.log(JSON.stringify(evidence,null,2));
}
main().catch(error=>{console.error(error instanceof Error?error.message:'Verification failed');process.exitCode=1;});
