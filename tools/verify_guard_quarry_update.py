"""Audit the tower's final bill and coplanar model faces, including neighboring sections."""
from pathlib import Path
import itertools
import json

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / 'src/main/resources'
tower = json.loads((RES / 'data/automatons/buildings/guard_tower.json').read_text())
assert tower['materials'] == {'minecraft:stone_bricks': 157, 'minecraft:stone_brick_slab': 52,
    'minecraft:light_blue_stained_glass_pane': 16, 'minecraft:chest': 2,
    'automatons:guard_door': 1, 'minecraft:stone': 64}
assert sum(b['state'] == 'minecraft:stone' and b['y'] == 0 for b in tower['blocks']) == 64
assert tower['anchor'] == [5, 1, 7] and tower['logical_min'] == [0, -1, 0]
axes = {'west': (0, 0), 'east': (0, 1), 'down': (1, 0), 'up': (1, 1),
        'north': (2, 0), 'south': (2, 1)}
for opened in (0, 1):
    faces = []
    boxes = []
    for part in range(6):
        model = json.loads((RES / f'assets/automatons/models/block/guard_door_{part}_{opened}.json').read_text())
        offset = [16 * (part % 2), 16 * (part // 2), 0]
        for element in model['elements']:
            lo = [a+b for a,b in zip(element['from'], offset)]
            hi = [a+b for a,b in zip(element['to'], offset)]
            boxes.append((lo, hi))
            for direction in element['faces']:
                axis, side = axes[direction]
                other = [i for i in range(3) if i != axis]
                faces.append((axis, (lo, hi)[side][axis], [lo[i] for i in other], [hi[i] for i in other]))
    for (alo, ahi), (blo, bhi) in itertools.combinations(boxes, 2):
        assert not all(min(a,b) > max(c,d) for a,b,c,d in zip(ahi,bhi,alo,blo)), 'Overlapping door solids'
    for a,b in itertools.combinations(faces,2):
        if a[:2] == b[:2]:
            assert not all(min(x,y) > max(z,w) for x,y,z,w in zip(a[3],b[3],a[2],b[2])), 'Coplanar overlapping door faces'
print('PASS: 64-block Stone floor, exact tower bill, all six door sections open/closed without overlapping solids or faces.')
