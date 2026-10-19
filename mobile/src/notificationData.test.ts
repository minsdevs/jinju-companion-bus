import assert from 'node:assert/strict';
import test from 'node:test';
import { parseRideOpen, resolveRideOpen } from './notificationData';
import type { components } from './api.generated';
const rideId='11111111-1111-4111-8111-111111111111';
test('notification opens accept exact protocol shapes and never accept a payload URL or arbitrary destination',()=>{
  const data={type:'RIDE_STOP_ALERT',rideId,threshold:1,remainingStops:0};
  assert.equal(parseRideOpen(data,'request')!.kind,'server');
  assert.equal(parseRideOpen({type:'DEMO_RIDE_OPEN',rideId},'trial')!.kind,'local-demo');
  for(const invalid of [null,{}, {...data,url:'https://attacker.example'}, {...data,remainingStops:-1},{...data,threshold:3},{...data,remainingStops:1.2},{...data,rideId:'not-a-uuid'}, {type:'DEMO_RIDE_OPEN',rideId,origin:'https://other.example'}]) assert.equal(parseRideOpen(invalid,'request'),null);
});
test('only same current RIDING opens; ended, selected, stale and absent rides do not resume',async()=>{
  const event=parseRideOpen({type:'DEMO_RIDE_OPEN',rideId},'trial')!;
  const make=(id:string,status:string)=>({rideId:id,status} as components['schemas']['Ride']);
  for(const ride of [null,make(rideId,'COMPLETED'),make(rideId,'CANCELLED'),make(rideId,'SELECTED'),make('old','RIDING')]) assert.equal(await resolveRideOpen({restoreActiveFromAlert:async()=>ride},event),null);
  assert.equal((await resolveRideOpen({restoreActiveFromAlert:async()=>make(rideId,'RIDING')},event))!.rideId,rideId);
});
