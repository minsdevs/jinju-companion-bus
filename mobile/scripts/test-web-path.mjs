import * as nativePath from 'node:path';

// Accept a path implementation so Windows containment can be checked on macOS.
export function staticFile(root, pathname, paths = nativePath) {
  let decoded;
  try { decoded = decodeURIComponent(pathname); } catch { return null; }
  const file = paths.resolve(root, '.' + (decoded === '/' ? '/index.html' : decoded));
  return file.startsWith(root + paths.sep) ? file : null;
}
