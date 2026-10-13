import { test } from 'node:test';
import assert from 'node:assert/strict';
import { arrivals, arrivalDirections } from './fixtures';

test('arrival-free stop retains its name and offers no invented route menu', () => {
  const data = arrivals('empty');
  assert.deepEqual(arrivalDirections(data), []);
});
test('two arrivals on the same route and direction form one menu', () => {
  assert.equal(arrivalDirections(arrivals('normal')).length, 1);
});
test('unresolved directions and boarding occurrences cannot become selectable menus', () => {
  for (const scenario of ['unknownRoute', 'unknownBoarding'] as const) {
    const data = arrivals(scenario);
    assert.equal(data.arrivals.length, 2);
    assert.deepEqual(arrivalDirections(data), []);
  }
});
