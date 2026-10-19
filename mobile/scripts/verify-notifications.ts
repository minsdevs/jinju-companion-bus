// Disposable bootTestRun only; synthetic token, no Expo/APNs/FCM request or delivery claim.
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { writeFile } from 'node:fs/promises';
import { ServerClient, ServerError, type LocalStore } from '../src/serverClient';
import { parseRideOpen, resolveRideOpen } from '../src/notificationData';
async function main(){
  assert.equal(process.env.TEST_API_ORIGIN,'http://127.0.0.1:8080');
  const data=new Map<string,string>();
  const store:LocalStore={get:async key=>data.get(key)??null,set:async(key,value)=>{data.set(key,value);},remove:async key=>{data.delete(key);}};
  const statuses:{action:string;status:number}[]=[];
  const transport:typeof fetch=async(url,options)=>{
    const response=await fetch(url,options);
    if(String(url).endsWith('/push-token'))statuses.push({action:options?.method??'GET',status:response.status});
    return response;
  };
  const api=new ServerClient(process.env.TEST_API_ORIGIN!,store,randomUUID,transport);await api.connect();
  await api.setPushToken({expoPushToken:'ExponentPushToken[synthetic-local-only]',platform:'IOS'});
  await api.setPushToken({expoPushToken:'ExponentPushToken[synthetic-local-only]',platform:'IOS'});
  await api.removePushToken();await api.removePushToken();
  await assert.rejects(api.setPushToken({expoPushToken:'',platform:'IOS'}),error=>error instanceof ServerError&&error.status===400);
  const stop=(await api.stops('시연 대학')).items[0];
  const bus=(await api.arrivals(stop.stopId)).arrivals.find(bus=>bus.direction&&bus.boardingRouteStopId)!;
  const route=await api.route(bus.routeId,bus.direction!.code);
  const boarding=route.stops.find(stop=>stop.routeStopId===bus.boardingRouteStopId)!;
  const destination=route.stops.find(stop=>stop.sequence>boarding.sequence)!;
  const ride=await api.select({boardingRouteStopId:boarding.routeStopId,destinationRouteStopId:destination.routeStopId,candidateVehicleId:null});await api.board(ride.rideId);
  const event=parseRideOpen({type:'DEMO_RIDE_OPEN',rideId:ride.rideId},'local-trial')!;
  assert.equal((await resolveRideOpen(api,event))!.rideId,ride.rideId);
  assert.equal(await resolveRideOpen(api,{...event,rideId:randomUUID(),requestId:'old'}),null);
  await api.cancel(ride.rideId);assert.equal(await resolveRideOpen(api,event),null);
  const evidence={execution:'Codex AI / real local HTTP',sourceMode:'DEMO',pushToken:'synthetic API fixture only; not a real device token',statuses,sameActiveRideOpens:true,otherRideIgnored:true,cancelledRideIgnored:true,remoteDeliveryVerified:false};
  if(process.env.TEST_EVIDENCE_PATH)await writeFile(process.env.TEST_EVIDENCE_PATH,JSON.stringify(evidence,null,2)+'\n');console.log(JSON.stringify(evidence,null,2));
}
main().catch(error=>{console.error(error instanceof Error?error.message:'Verification failed');process.exitCode=1;});
