import { strict as assert } from 'node:assert';
import { readFileSync } from 'node:fs';
import { URL } from 'node:url';
import { test } from 'node:test';
import { parse } from 'yaml';
import { route, reasons } from './fixtures';

test('route and reason fixtures match the current OpenAPI examples except DEMO source mode', () => {
  const contract = parse(readFileSync(new URL('../../contracts/openapi.yaml', import.meta.url), 'utf8'));
  const normal = contract.paths['/api/v1/routes/{routeId}/stops'].get.responses['200'].content['application/json'].examples.normal.value;
  assert.deepEqual(route, { ...normal, sourceMode: 'DEMO' });
  const catalogue = contract.paths['/api/v1/rating-reasons'].get.responses['200'].content['application/json'].examples.current.value.items;
  assert.deepEqual(reasons, catalogue);
});
