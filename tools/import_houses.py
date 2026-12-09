"""Convert the supplied Sponge v2 houses without mirroring their block states."""
from collections import deque
import gzip
import json
from pathlib import Path
from import_buildings import decode
from import_mine_arch import read_nbt

ROOT = Path(__file__).resolve().parents[1]
for index in range(1, 9):
    source = ROOT / f'reference/houses/house{index}.schem'
    schematic = read_nbt(gzip.decompress(source.read_bytes()))
    raw = decode(source)
    cells = [b for b in raw['blocks'] if b['state'] != 'minecraft:air']
    def pos(b):
        return (b['x'], b['y'], b['z'])
    blocks = {pos(b): b['state'] for b in cells}
    door, = [p for p, state in blocks.items() if '_door[' in state and 'half=lower' in state]
    dx, dy, dz = door
    pivot = tuple(-schematic['Metadata']['WEOffset' + axis] for axis in 'XYZ')
    assert pivot == (dx, dy, dz-2) and pivot not in blocks
    # Flood walkable interior floor from the threshold. Keep the door and porch free.
    queue = deque([(dx, dy, dz+1)])
    inside = set()
    while queue:
        x,y,z = queue.popleft()
        if (x,y,z) in inside or z <= dz or (x,y,z) in blocks or (x,y+1,z) in blocks:
            continue
        if not blocks.get((x,y-1,z), '').endswith('_planks'):
            continue
        inside.add((x,y,z))
        queue.extend([(x-1,y,z),(x+1,y,z),(x,y,z-1),(x,y,z+1)])
    far = sorted(inside, key=lambda p: (-p[2],p[0]))
    rest1 = far[0]
    rest2 = next(p for p in far if p[2] == rest1[2] and abs(p[0]-rest1[0]) >= 2)
    # Replace one rear-wall plank at doorway height. The original WorldEdit pivot is on the porch.
    planks = [p for p, state in blocks.items() if p[1] == dy and state.endswith('_planks')]
    rear = max(p[2] for p in planks)
    wall = sorted((p for p in planks if p[2] == rear))
    pivot = wall[(len(wall)-1)//2]
    marker = next(b for b in cells if pos(b) == pivot)
    raw['materials'][marker['state']] -= 1
    marker['state'] = 'automatons:totem'
    coords = blocks.keys()
    lower = tuple(map(min, zip(*coords)))
    upper = tuple(map(max, zip(*coords)))
    def local(point):
        return [v - base for v, base in zip(point, lower)]
    for b in cells:
        b['x'], b['y'], b['z'] = local(pos(b))
    features = dict(door=local(door), totem=local(pivot), waiting=local(rest1), rest1=local(rest1), rest2=local(rest2))
    data = dict(version=4, size=[hi-lo+1 for lo,hi in zip(lower,upper)], anchor=local(pivot),
                features=features, worksite=dict(entrances=[dict(feature='door',outward='north',role='settlement')]),
                materials=raw['materials'], blocks=cells)
    out = ROOT / f'src/main/resources/data/automatons/buildings/house{index}.json'
    out.write_text(json.dumps(data, separators=(',', ':')) + '\n', encoding='utf8')
