"""Convert the supplied Sponge v2 Infirmary into the Builder's local coordinate system."""
import gzip
import json
from collections import Counter
from pathlib import Path
from import_mine_arch import read_nbt

ROOT = Path(__file__).resolve().parents[1]
source = read_nbt(gzip.decompress((ROOT / 'reference/worksites/Infirmary.schem').read_bytes()))
assert (source['Version'], source['DataVersion']) == (2, 3465)
assert [source[k] for k in ('Width', 'Height', 'Length')] == [9, 8, 8]
assert list(source['Offset']) == [-4, -1, -6] and not source['BlockEntities']
palette = {i: state for state, i in source['Palette'].items()}
assert len(source['BlockData']) == 576 and max(palette) < 128
cells, materials = [], Counter()
for index, code in enumerate(source['BlockData']):
    x, y, z = index % 9, index // 72, index // 9 % 8
    state = palette[code]
    if state == 'minecraft:air' or ':barrel[' in state:
        continue
    if 'wall_torch' in state:
        x += 1 if x == 2 else -1  # Attach both torches to timber beside the windows.
    if ':chest[' in state:
        left = x == 1
        cells.append(dict(x=x + (1 if left else -1), y=y, z=z,
                          state=state.replace('single', 'right' if left else 'left')))
        materials['minecraft:chest'] += 1
        state = state.replace('single', 'left' if left else 'right')
    cells.append(dict(x=x, y=y, z=z, state=state))
    item = state.partition('[')[0]
    if 'half=upper' in state or 'part=head' in state:
        continue
    if item.endswith(':water_cauldron'):
        materials['minecraft:water_bucket'] += 1
        item = 'minecraft:cauldron'
    if item.endswith(':wall_torch'):
        item = 'minecraft:torch'
    materials[item] += 1
assert materials['minecraft:white_bed'] == 2 and materials['minecraft:oak_door'] == 1
data = dict(version=4, size=[9,8,8], anchor=[3,1,7], default_front='south',
            features=dict(door=[4,1,6], waiting=[4,1,4]), worksite={key: [[c['x'], c['y'], c['z']] for c in cells if marker in c['state']]
                for key, marker in [('patient_beds','part=head'), ('brewing_stands',':brewing_stand['), ('water',':water_cauldron[')]},
            materials=dict(sorted(materials.items())), blocks=cells)
target = ROOT / 'src/main/resources/data/automatons/buildings/infirmary.json'
target.write_text(json.dumps(data, indent=2) + '\n', encoding='utf8')
