import assert from 'node:assert/strict';
import test from 'node:test';
import { route } from './fixtures';
import { destinationOptions, rideProgress } from './ridePresentation';
import { oneLocation } from './locationEvidence';
import type { components } from './api.generated';
const ride: components['schemas']['Ride'] = {
  rideId:'r',status:'RIDING',sourceMode:'DEMO',route:{routeId:route.routeId,routeNo:route.routeNo,direction:route.direction},
  boarding:route.stops[0],destination:route.stops[1],vehicle:null,
  verification:{method:'USER_CONFIRM',result:'UNCERTAIN',gpsEvidence:'UNAVAILABLE'},
  progress:{currentSequence:14,remainingStops:1,meta:{sourceMode:'DEMO',freshnessState:'FRESH',observedAt:null,fetchedAt:'2026-10-19T00:00:00Z',notices:[]}},
  rating:{canSubmit:false,submitted:false,publicEligible:null},createdAt:'2026-10-19T00:00:00Z',expiresAt:null,boardedAt:'2026-10-19T00:00:00Z',endedAt:null,
};
test('offline, stale, unknown and non-riding responses hide progress while retaining destination and route list',()=>{
  assert.equal(rideProgress(ride,route,true).remaining,1);
  for(const state of ['STALE','UNKNOWN'] as const){
    const changed={...ride,progress:{...ride.progress!,meta:{...ride.progress!.meta,freshnessState:state}}};
    const result=rideProgress(changed,route,true);assert.equal(result.current,null);assert.equal(result.remaining,null);
  }
  const offline=rideProgress(ride,route,false);assert.equal(offline.remaining,null);assert.equal(offline.stops.length,3);
  assert.equal(ride.destination.name,route.stops[1].name);
  assert.equal(rideProgress({...ride,status:'COMPLETED'},route,true).remaining,null);
});
test('passed destination is an advisory and never changes the Ride, vehicle or rating target',()=>{
  const passed={...ride,progress:{...ride.progress!,currentSequence:43,remainingStops:0}};
  const before=JSON.stringify(passed);const result=rideProgress(passed,route,true);
  assert.equal(result.passed,true);assert.equal(result.next,null);assert.equal(JSON.stringify(passed),before);
  assert.equal(passed.status,'RIDING');assert.equal(passed.rideId,'r');assert.equal(passed.vehicle,null);
});
test('fresh progress from another source mode cannot appear as current ride progress',()=>{
  for (const sourceMode of ['DEMO','LIVE'] as const) {
    const progressMode = sourceMode === 'DEMO' ? 'LIVE' : 'DEMO';
    const mixed: components['schemas']['Ride'] = {...ride,sourceMode,progress:{...ride.progress!,meta:{...ride.progress!.meta,sourceMode:progressMode}}};
    const result = rideProgress(mixed,{...route,sourceMode},true);
    assert.equal(result.remaining,null);assert.equal(result.current,null);assert.equal(result.next,null);assert.equal(result.passed,false);
    assert.equal(mixed.status,'RIDING');assert.equal(mixed.destination.routeStopId,ride.destination.routeStopId);
  }
});
test('destination options use same route/direction and strictly later boarding occurrence',()=>{
  assert.deepEqual(destinationOptions(ride,route).map(stop=>stop.sequence),[15,43]);
  assert.deepEqual(destinationOptions(ride,{...route,direction:{code:'opposite',label:null}}),[]);
  assert.deepEqual(destinationOptions(ride,{...route,routeId:'other'}),[]);
  assert.deepEqual(destinationOptions(ride,{...route,sourceMode:'LIVE'}),[]);
  assert.equal(rideProgress(ride,{...route,sourceMode:'LIVE'},true).current,null);
  assert.equal(rideProgress(ride,{...route,routeId:'other'},true).current,null);
});
test('denied location permission never reads coordinates and granted evidence preserves reported accuracy/time',async()=>{
  let reads=0;
  assert.equal(await oneLocation({permission:async()=>false,position:async()=>{reads++;throw new Error('must not read');}}),null);
  assert.equal(reads,0);
  const sample=await oneLocation({permission:async()=>true,position:async()=>({latitude:0,longitude:0,accuracy:35,timestamp:0})});
  assert.deepEqual(sample,{location:{lat:0,lng:0,accuracyM:35},observedAt:'1970-01-01T00:00:00.000Z'});
});
test('invalid or unavailable GPS is not converted to zero accuracy, and location lookup has a bounded timeout',async()=>{
  for(const accuracy of [null,NaN,-1]) await assert.rejects(oneLocation({permission:async()=>true,position:async()=>({latitude:0,longitude:0,accuracy,timestamp:0})}));
  await assert.rejects(oneLocation({permission:async()=>true,position:()=>new Promise(()=>{})},1),/시간/);
});
