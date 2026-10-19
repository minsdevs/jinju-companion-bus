import assert from 'node:assert/strict';
import test from 'node:test';
import { destinationError, findStops, laterStops, staticRoutes } from './destinations';

test('MIN-44 city hall opposite-side IDs remain distinct and cannot cross directions', () => {
  const matches = findStops(staticRoutes, '시청');
  assert.ok(matches.some(({ stop }) => stop.stopId.endsWith(':35005')));
  assert.ok(matches.some(({ stop }) => stop.stopId.endsWith(':35006')));
  const from = matches.find(({ stop }) => stop.stopId.endsWith(':35005'))!;
  const opposite = matches.find(({ route, stop }) => route.routeId === from.route.routeId && route.direction.code !== from.route.direction.code && stop.stopId.endsWith(':35006'))!;
  assert.ok(destinationError(from.route, from.stop.routeStopId, opposite.route, opposite.stop.routeStopId));
});
test('all four route directions reject boarding/previous stops and have no destinations after terminal', () => {
  assert.equal(staticRoutes.length, 4);
  for (const route of staticRoutes) {
    const [first, next] = route.stops;
    assert.equal(destinationError(route, first.routeStopId, route, next.routeStopId), null);
    assert.ok(destinationError(route, next.routeStopId, route, first.routeStopId));
    assert.ok(destinationError(route, first.routeStopId, route, first.routeStopId));
    assert.deepEqual(laterStops(route, route.stops.at(-1)!.routeStopId), []);
    assert.deepEqual(laterStops(route, 'missing'), []);
  }
});
test('a later repeated stop uses its occurrence, not its name or stop ID', () => {
  const base = staticRoutes[0];
  const route = { ...base, stops: [base.stops[0], { ...base.stops[0], routeStopId: 'repeat', sequence: 99 }] };
  assert.equal(destinationError(route, route.stops[0].routeStopId, route, 'repeat'), null);
  assert.equal(laterStops(route, route.stops[0].routeStopId)[0].routeStopId, 'repeat');
  assert.deepEqual(findStops([route], '없는정류장'), []);
});
