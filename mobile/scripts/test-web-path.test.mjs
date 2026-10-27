import test from 'node:test';
import assert from 'node:assert/strict';
import { posix, win32 } from 'node:path';
import { staticFile } from './test-web-path.mjs';

for (const [name, paths, root] of [['POSIX', posix, '/work/mobile/dist'], ['Windows', win32, 'C:\\work\\mobile\\dist']]) {
  test(`${name}: home and nested export asset remain accessible`, () => {
    assert.equal(staticFile(root, '/', paths), paths.join(root, 'index.html'));
    assert.equal(staticFile(root, '/_expo/static/app.js', paths), paths.join(root, '_expo/static/app.js'));
  });
  test(`${name}: traversal and sibling directory remain blocked`, () => {
    for (const url of ['/../private.txt', '/%2e%2e/private.txt', '/../dist-other/file.js']) assert.equal(staticFile(root, url, paths), null);
  });
  test(`${name}: malformed URL encoding does not crash the host`, () => {
    assert.equal(staticFile(root, '/%E0%A4%A', paths), null);
  });
}
