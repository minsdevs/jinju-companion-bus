import { strict as assert } from 'node:assert';
import { test } from 'node:test';
import { initial, reduce, ratingRequest, type Flow } from './flow';
import { arrivals, route, scenarios, summaryLabel } from './fixtures';
import { mockPermissions } from './permissions';

function riding(): Flow {
  let state = reduce(initial, { type: 'choose', candidate: 0 });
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
    const state = reduce({ ...initial, screen: 'destination', destination: id }, { type: 'confirm' });
    assert.equal(state.screen, 'destination');
    assert.ok(state.error);
  }
});
test('same stop name after boarding is a valid destination occurrence', () => {
  assert.equal(route.stops[0].stopId, route.stops[2].stopId);
  const state = reduce({ ...initial, screen: 'destination', destination: '5530' }, { type: 'confirm' });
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
test('0 and 4 public samples never show a numeric average', () => {
  assert.equal(summaryLabel(arrivals('zero').arrivals[0].ratingSummary), '아직 평가가 없어요');
  assert.equal(summaryLabel(arrivals('four').arrivals[0].ratingSummary), '평가가 부족해요 · 4/5건');
  assert.match(summaryLabel(arrivals('five').arrivals[0].ratingSummary), /4.3/);
});
test('all fixtures use DEMO, null source timestamps and no invented ETA', () => {
  for (const scenario of Object.keys(scenarios) as (keyof typeof scenarios)[]) {
    const value = arrivals(scenario);
    assert.equal(value.meta.sourceMode, 'DEMO');
    assert.equal(value.meta.observedAt, null);
    for (const item of value.arrivals) {
      assert.equal(item.etaSeconds, null);
      if (item.vehicleMatch !== 'CONFIRMED') assert.equal(item.ratingSummary, null);
    }
  }
  assert.deepEqual(arrivals('empty').arrivals, []);
  assert.deepEqual(arrivals('stale').meta.notices, ['STALE_DATA']);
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
  const next = reduce(saved, { type: 'choose', candidate: 0 });
  assert.equal(next.submittedBody, null);
  assert.equal(next.draft.score, null);
});
test('permission adapter only returns the explicitly chosen Mock result', async () => {
  assert.equal(await mockPermissions('denied').request('location'), 'denied');
  assert.equal(await mockPermissions('granted').request('notifications'), 'granted');
});
