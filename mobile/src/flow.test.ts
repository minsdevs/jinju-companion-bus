import { strict as assert } from 'node:assert';
import { test } from 'node:test';
import { initial, reduce, ratingRequest, type Flow } from './flow';
import { arrivals } from './fixtures';

function riding(): Flow {
  let state = reduce(initial, { type: 'choose', candidate: 0, arrival: arrivals('normal').arrivals[0] });
  state = reduce(state, { type: 'destination', id: '5502' });
  state = reduce(state, { type: 'confirm' });
  return reduce(state, { type: 'board' });
}
test('normal flow reaches completed rating and DEMO result', () => {
  let state = riding();
  assert.equal(state.rideStatus, 'RIDING');
  state = reduce(state, { type: 'complete' });
  assert.equal(state.rideStatus, 'COMPLETED');
  state = reduce(state, { type: 'draft', draft: { score: 5, other: false, text: '' } });
  assert.equal(reduce(state, { type: 'submit', unavailable: false }).screen, 'done');
});
test('boarding occurrence and unknown destination cannot advance', () => {
  for (const id of ['5501', 'unknown']) {
    const selected = reduce(initial, { type: 'choose', candidate: 0, arrival: arrivals('normal').arrivals[0] });
    const state = reduce({ ...selected, destination: id }, { type: 'confirm' });
    assert.equal(state.screen, 'destination');
    assert.ok(state.error);
  }
});
test('same stop name after boarding is a valid destination occurrence', () => {
  const selected = reduce(initial, { type: 'choose', candidate: 0, arrival: arrivals('normal').arrivals[0] });
  const state = reduce({ ...selected, destination: '5530' }, { type: 'confirm' });
  assert.equal(state.rideStatus, 'SELECTED');
});
test('back from destination editing restores the original destination', () => {
  let state = reduce(riding(), { type: 'edit' });
  state = reduce(state, { type: 'destination', id: '5530' });
  state = reduce(state, { type: 'back' });
  assert.equal(state.screen, 'riding');
  assert.equal(state.destination, '5502');
});
test('back does not end a ride, cancellation is not completed, early exit is completed', () => {
  const state = riding();
  assert.equal(reduce(state, { type: 'back' }).rideStatus, 'RIDING');
  assert.equal(reduce(state, { type: 'cancel' }).rideStatus, 'CANCELLED');
  assert.equal(reduce(state, { type: 'complete' }).rideStatus, 'COMPLETED');
  assert.equal(reduce(initial, { type: 'complete' }).rideStatus, null);
});
test('rating validates reasons, score, OTHER length and control characters', () => {
  for (const score of [null, 0, 6, 1.5]) assert.equal(typeof ratingRequest({ score, other: false, text: '' }), 'string');
  assert.equal(typeof ratingRequest({ score: 3, other: false, text: '' }), 'string');
  for (const text of ['', '   ', 'a'.repeat(101), '줄\n바꿈'])
    assert.equal(typeof ratingRequest({ score: 3, other: true, text }), 'string');
  assert.deepEqual(ratingRequest({ score: 3, other: true, text: '  사유  ' }), { score: 3, reasonCodes: ['OTHER'], otherText: '사유' });
  assert.deepEqual(ratingRequest({ score: 5, other: true, text: '이전 입력' }), { score: 5, reasonCodes: [], otherText: null });
});
test('offline and retry preserve the same rating draft and completed ride', () => {
  const draft = { score: 3, other: true, text: '시험 사유' };
  const state = { ...riding(), rideStatus: 'COMPLETED' as const, screen: 'rating' as const, draft };
  const failed = reduce(state, { type: 'submit', unavailable: true });
  assert.equal(failed.screen, 'rating');
  assert.deepEqual(failed.draft, draft);
  assert.equal(failed.rideStatus, 'COMPLETED');
  assert.equal(failed.rideId, state.rideId);
  assert.equal(reduce(failed, { type: 'submit', unavailable: false }).screen, 'done');
});
test('submitted rating replay is stable and changed content is a conflict', () => {
  const state = { ...riding(), rideStatus: 'COMPLETED' as const, screen: 'rating' as const, draft: { score: 5, other: false, text: '' } };
  const saved = reduce(state, { type: 'submit', unavailable: false });
  assert.equal(reduce(saved, { type: 'submit', unavailable: false }).submittedBody, saved.submittedBody);
  const changed = reduce(saved, { type: 'draft', draft: { score: 3, other: true, text: '다른 내용' } });
  assert.ok(reduce(changed, { type: 'submit', unavailable: false }).error);
  const next = reduce(saved, { type: 'choose', candidate: 0, arrival: arrivals('normal').arrivals[0] });
  assert.equal(next.submittedBody, null);
  assert.equal(next.draft.score, null);
});
test('unresolved or foreign route occurrences cannot start or replace a selection', () => {
  const normal = arrivals('normal').arrivals[0];
  const invalid = [
    { ...normal, direction: null },
    { ...normal, boardingRouteStopId: null },
    { ...normal, boardingRouteStopId: 'not-in-route' },
    { ...normal, routeId: 'other-route' },
    { ...normal, direction: { code: 'other-direction', label: null } },
  ];
  for (const arrival of invalid) {
    const state = reduce(initial, { type: 'choose', candidate: 0, arrival });
    assert.equal(state.screen, 'home');
    assert.equal(state.rideStatus, null);
    assert.equal(state.boardingRouteStopId, null);
    const active = riding();
    const rejected = reduce(active, { type: 'choose', candidate: 0, arrival });
    assert.equal(rejected.rideId, active.rideId);
    assert.equal(rejected.rideStatus, 'RIDING');
  }
});
test('destination ordering uses the selected occurrence, not the first route stop', () => {
  const arrival = { ...arrivals('normal').arrivals[0], boardingRouteStopId: '5502' };
  const selected = reduce(initial, { type: 'choose', candidate: 0, arrival });
  for (const destination of ['5501', '5502']) {
    const rejected = reduce({ ...selected, destination }, { type: 'confirm' });
    assert.equal(rejected.rideStatus, null);
    assert.equal(rejected.screen, 'destination');
  }
  const accepted = reduce({ ...selected, destination: '5530' }, { type: 'confirm' });
  assert.equal(accepted.rideStatus, 'SELECTED');
  assert.equal(accepted.boardingRouteStopId, '5502');
  const repeated = reduce(initial, { type: 'choose', candidate: 0, arrival: { ...arrival, boardingRouteStopId: '5530' } });
  assert.equal(reduce({ ...repeated, destination: '5502' }, { type: 'confirm' }).rideStatus, null);
});
