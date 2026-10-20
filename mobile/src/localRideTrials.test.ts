import assert from 'node:assert/strict';
import test from 'node:test';
import { LocalRideTrials, type TrialPort } from './localRideTrials';
const local = (identifier: string) => ({identifier,data:{type:'DEMO_RIDE_OPEN'}});
const remote = {identifier:'remote',data:{type:'RIDE_STOP_ALERT'}};
test('ending a ride during a slow OS scheduling call removes the late pending trial, preserving other notifications',async()=>{
  let entered!:()=>void,release!:()=>void;
  const started=new Promise<void>(resolve=>{entered=resolve;});
  const gate=new Promise<void>(resolve=>{release=resolve;});
  let pending=[remote];
  const port:TrialPort={pending:async()=>[...pending],cancel:async id=>{pending=pending.filter(item=>item.identifier!==id);},schedule:async()=>{entered();await gate;pending.push(local('late'));}};
  const trials=new LocalRideTrials(port);
  const scheduling=trials.schedule('ride');await started;
  const ending=trials.cancel();release();await Promise.all([scheduling,ending]);
  assert.deepEqual(pending,[remote]);
});
test('repeated scheduling leaves only the newest pending local trial',async()=>{
  let pending=[remote];
  const trials=new LocalRideTrials({pending:async()=>[...pending],cancel:async id=>{pending=pending.filter(item=>item.identifier!==id);},schedule:async id=>{pending.push(local(id));}});
  await Promise.all([trials.schedule('first'),trials.schedule('second')]);
  assert.deepEqual(pending,[remote,local('second')]);
});
test('an OS cancellation failure remains visible and a later manual cancellation can recover',async()=>{
  let pending=[remote,local('trial')],fail=true;
  const trials=new LocalRideTrials({pending:async()=>[...pending],cancel:async id=>{if(fail){fail=false;throw new Error('OS cancellation failed');}pending=pending.filter(item=>item.identifier!==id);},schedule:async()=>{}});
  await assert.rejects(trials.cancel(),/OS cancellation failed/);
  await trials.cancel();assert.deepEqual(pending,[remote]);
});
