import { test } from 'node:test';
import assert from 'node:assert/strict';
import { arrivals, arrivalDirections } from './fixtures';

test('arrival-free stop retains its name and offers no invented route menu', () => {
  const data = arrivals('empty');
  assert.equal(data.stop.name, '경상국립대학교');
  assert.deepEqual(arrivalDirections(data), []);
});
test('two arrivals on the same route and direction form one menu', () => {
  assert.equal(arrivalDirections(arrivals('normal')).length, 1);
});
