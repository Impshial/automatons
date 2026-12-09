"""Rebuild the five worksite revisions that move their Totem into the rear wall."""
import hashlib
import json
import re
from pathlib import Path

from author_courtyard import native_nbt
from author_handbook_catalog import costs

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / 'src/main/resources/data/automatons'
BOOK = ROOT / 'resourcepacks/Automatons-Guide/assets/automatons/guides/automatons/handbook'
# Local coordinates in the authored orientation. For two-door sites, use the settlement entrance.
# An old interior Totem leaves air; an old wall Totem leaves a matching wall plank.
WALLS = {
    'crafterton_workshop': ((3, 1, 0), 'minecraft:air'),
    'fisherton_hut_dock': ((2, 2, 4), 'minecraft:oak_planks'),
    'landscaper_shack': ((3, 1, 4), 'minecraft:oak_planks'),
    'quarryton_surface': ((9, 1, 6), 'minecraft:oak_planks'),
    'rancherton_ranch': ((3, 1, 4), 'minecraft:air'),
}


def write_json(path, data):
    path.write_bytes((json.dumps(data, indent=2) + '\n').encode('utf8'))


def main():
    manifest_file = BOOK / 'assets/structures/source-manifest.json'
    catalog_file = BOOK / 'assets/building-materials.json'
    manifest = json.loads(manifest_file.read_text(encoding='utf8'))
    catalog = json.loads(catalog_file.read_text(encoding='utf8'))
    for name, (rear, replacement) in WALLS.items():
        source = DATA / 'buildings' / (name + '.json')
        data = json.loads((source.parent / 'v14' / source.name).read_text(encoding='utf8'))
        grid = {tuple(b[k] for k in 'xyz'): b for b in data['blocks']}
        old, new = grid[tuple(data['anchor'])], grid[rear]
        assert old['state'] == 'automatons:totem' and new['state'] == 'minecraft:oak_planks'
        new['state'], old['state'] = old['state'], replacement
        if 'role' in new:
            new['role'] = 'anchor'
            old['role'], old['operation'] = ('clear', 'clear') if replacement == 'minecraft:air' else ('structure', 'place')
        data['anchor'] = list(rear)
        data['layout_revision'] = data.get('layout_revision', 1) + 1
        data['features']['totem'] = [a + b for a, b in zip(rear, data.get('logical_min', [0, 0, 0]))]
        if replacement == 'minecraft:air':
            data['materials']['minecraft:oak_planks'] -= 1
            data['material_bill']['construction_items']['minecraft:oak_planks'] -= 1
        write_json(source, data)

        model = {'dimensions': data['size'], 'blocks': [
            {'pos': list(p), 'state': block['state']} for p, block in grid.items()]}
        (BOOK / 'assets/structures' / (name + '.nbt')).write_bytes(native_nbt(model))
        if name in ('quarryton_surface', 'rancherton_ranch'):
            model['frames'] = [dict(f) for f in data['frames']]
        if name == 'rancherton_ranch':
            model['frames'][0].update(ItemRotation=0, Rotation=[-90., 0.])
        (DATA / 'structures/expansion' / (name + '.nbt')).write_bytes(native_nbt(model))
        digest = hashlib.sha256(source.read_bytes()).hexdigest()
        manifest[name].update(anchor=list(rear), sha256=digest)
        catalog[name].update(materials=costs(data), sha256=digest)
        if replacement == 'minecraft:air':
            page = BOOK / catalog[name]['page']
            row = r'(^\| <ItemLink id="minecraft:oak_planks" /> \| )\d+( \|$)'
            count = catalog[name]['materials']['minecraft:oak_planks']
            updated, matches = re.subn(row, rf'\g<1>{count}\2', page.read_text(encoding='utf8'), flags=re.M)
            assert matches == 1, page
            page.write_text(updated, encoding='utf8')

    write_json(manifest_file, manifest)
    write_json(catalog_file, catalog)


if __name__ == '__main__':
    main()
