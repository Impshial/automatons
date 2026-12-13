"""Normalize runtime blueprints, structure previews and their material metadata to oak.

Run after importing/authoring schematics. Historical supplied reference files remain archival.
"""
from pathlib import Path
import gzip, hashlib, json, re, struct
from import_mine_arch import read_nbt

ROOT = Path(__file__).resolve().parents[1]
WOOD = re.compile(r'minecraft:(stripped_)?(?:spruce|dark_oak)_')

def oak(value):
    return WOOD.sub(lambda m: 'minecraft:' + (m[1] or '') + 'oak_', value)

def normalize(value):
    if isinstance(value, str): return oak(value)
    if isinstance(value, list): return [normalize(v) for v in value]
    if isinstance(value, dict):
        result = {}
        for key, val in value.items():
            key, val = oak(key), normalize(val)
            if key in result:
                assert isinstance(val, (int, float)) and isinstance(result[key], (int, float)), key
                result[key] += val
            else: result[key] = val
        return result
    return value

def normalize_structure(path):
    raw = gzip.decompress(path.read_bytes())
    before = read_nbt(raw)
    # Native structure palettes store each block id as a complete NBT string. Replace its
    # UTF-8 length and payload together, preserving every block/entity tag and index.
    ids = set(re.findall(rb'minecraft:(?:stripped_)?(?:spruce|dark_oak)_[a-z_]+', raw))
    for old in sorted(ids, key=len, reverse=True):
        new = oak(old.decode()).encode()
        raw = raw.replace(struct.pack('>H', len(old)) + old, struct.pack('>H', len(new)) + new)
    assert read_nbt(raw) == normalize(before), f'NBT normalization mismatch: {path}'
    if ids: path.write_bytes(gzip.compress(raw, mtime=0))
    return bool(ids)

def main():
    changed = []
    for path in sorted((ROOT/'src/main/resources/data/automatons/buildings').glob('*.json')):
        before = json.loads(path.read_text(encoding='utf-8-sig'))
        after = normalize(before)
        assert [(b['x'], b['y'], b['z']) for b in before['blocks']] == [(b['x'], b['y'], b['z']) for b in after['blocks']]
        if after != before:
            path.write_text(json.dumps(after, indent=2)+'\n', encoding='utf-8')
            changed.append(str(path.relative_to(ROOT)))
    for folder in [ROOT/'src/main/resources/data/automatons/structures',
                   ROOT/'src/main/resources/assets/automatons/guides/automatons/handbook/assets/structures']:
        for path in sorted(folder.rglob('*.nbt')):
            if normalize_structure(path): changed.append(str(path.relative_to(ROOT)))
    manifest_path = ROOT/'src/main/resources/assets/automatons/guides/automatons/handbook/assets/structures/source-manifest.json'
    manifest = json.loads(manifest_path.read_text())
    for name, entry in manifest.items():
        if name == 'lumber': entry['source'] = 'src/main/resources/data/automatons/buildings/lumber_v1.json'
        entry['sha256'] = hashlib.sha256((ROOT/entry['source']).read_bytes()).hexdigest()
    manifest_path.write_text(json.dumps(manifest, indent=2)+'\n')
    print(json.dumps({'oak_normalized_files': len(changed), 'files': changed}, indent=2))

if __name__ == '__main__': main()
