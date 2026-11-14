"""Reassemble the named demo bundle, verifying each part and the complete archive."""
import hashlib
import json
import sys
from pathlib import Path

def digest(path):
    h = hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b''):
            h.update(block)
    return h.hexdigest()

def main():
    manifest = Path(sys.argv[1] if len(sys.argv) > 1 else 'delivery-manifest.json').resolve()
    spec = json.loads(manifest.read_text(encoding='utf-8'))
    root = manifest.parent
    name = spec['filename']
    if Path(name).name != name or not name.endswith('.zip'):
        raise ValueError('Invalid archive filename')
    target = root / name
    if target.exists():
        if target.stat().st_size == spec['bytes'] and digest(target) == spec['sha256']:
            print('Already verified:', target.name)
            return
        raise ValueError('Different output file already exists; use an empty folder')
    parts = []
    for entry in spec['parts']:
        if Path(entry['name']).name != entry['name']:
            raise ValueError('Invalid part filename')
        part = root / entry['name']
        if part.stat().st_size != entry['bytes'] or digest(part) != entry['sha256']:
            raise ValueError('Missing, incomplete or modified part: ' + entry['name'])
        parts.append(part)
    pending = target.with_name(target.name + '.assembling')
    with pending.open('xb') as output:
        for part in parts:
            with part.open('rb') as stream:
                for block in iter(lambda: stream.read(1024 * 1024), b''):
                    output.write(block)
    if pending.stat().st_size != spec['bytes'] or digest(pending) != spec['sha256']:
        raise ValueError('Archive hash mismatch; original parts were preserved')
    if target.exists():
        raise ValueError('Output appeared while assembling; no overwrite performed')
    pending.rename(target)
    print('Verified archive:', target.name)

if __name__ == '__main__':
    try:
        main()
    except (KeyError, ValueError, OSError, json.JSONDecodeError) as error:
        print('Cannot assemble:', error, file=sys.stderr)
        sys.exit(1)
