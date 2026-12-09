"""Versioned courtyard source; preserve the supplied tower and all other layouts."""
from collections import Counter
from pathlib import Path
import gzip
import json
import struct
from import_worksites import compound, export_schem, integer, string, tag
from import_mine_arch import read_nbt

ROOT = Path(__file__).resolve().parents[1]
NAME = 'luminariton_tower_courtyard'
SOURCE = ROOT / 'reference/schematics-2026-10-27/Automatons-Schematics'
OUT = ROOT / 'reference/courtyard-0.11.0'


def masks():
    area = {(x, z) for x in range(25) for z in range(25)}
    fountain = {(x, z) for x in range(10, 15) for z in range(10, 15)
                if (x, z) not in {(10, 10), (14, 10), (10, 14), (14, 14)}}
    path = {(x, z) for x, z in area if 11 <= x <= 13 or 11 <= z <= 13
            or 6 <= x <= 18 and 6 <= z <= 18 or z == 0 and 10 <= x <= 14} - fountain
    walls = {(x, z) for x, z in area if x in (0, 24) or z in (0, 24)} - path
    collectors = {(3, 3), (8, 3), (3, 8), (16, 3), (21, 3), (21, 8),
                  (3, 16), (3, 21), (8, 21), (21, 16), (16, 21), (21, 21)}
    grass = area - path - walls - collectors - fountain
    assert [len(s) for s in (path, grass, collectors, walls, fountain)] == [222, 288, 12, 82, 21]
    # Collector scan offsets stay fixed in world coordinates, even when the site rotates.
    for rotation in range(4):
        def turn(p):
            x, z = p
            for _ in range(rotation): x, z = -z, x
            return x, z
        rotated = {turn(p) for p in grass}
        covered = [{(x+dx, z+dz) for dx in range(-1, 3) for dz in range(-1, 3)} & rotated
                   for x, z in map(turn, collectors)]
        assert sum(map(len, covered)) == len(set().union(*covered)) == 180
    return dict(path=path, grass=grass, collector=collectors, wall=walls, fountain=fountain)


def native_nbt(manifest):
    states = list(dict.fromkeys(b['state'] for b in manifest['blocks']))
    palette = []
    for state in states:
        name, _, props = state.partition('[')
        fields = [(8, 'Name', string(name))]
        if props:
            fields.append((10, 'Properties', compound([(8, k, string(v))
                           for k, v in (p.split('=') for p in props.rstrip(']').split(','))])))
        palette.append(compound(fields))
    blocks = [compound([(9, 'pos', b'\3'+integer(3)+b''.join(integer(n) for n in b['pos'])),
                        (3, 'state', integer(states.index(b['state'])))]) for b in manifest['blocks']]
    entities = []
    for f in manifest.get('frames', []):
        x, y, z = f['tile']
        face = f['facing']
        dx, dz = {2:(0,-1), 3:(0,1), 4:(-1,0), 5:(1,0)}[face]
        pos = struct.pack('>ddd', x+.5-dx*.46875, y+.5, z+.5-dz*.46875)
        tile = b''.join(integer(n) for n in f['tile'])
        item = compound([(8, 'id', string(f['item'])), (1, 'Count', bytes([1]))])
        fields = [(8, 'id', string('minecraft:item_frame')), (1, 'Facing', bytes([face])),
                  (3, 'TileX', integer(x)), (3, 'TileY', integer(y)), (3, 'TileZ', integer(z)), (10, 'Item', item)]
        if 'Rotation' in f:
            fields.extend([(1, 'ItemRotation', bytes([f['ItemRotation']])),
                           (9, 'Rotation', bytes([5])+integer(2)+struct.pack('>ff', *f['Rotation']))])
        nbt = compound(fields)
        entities.append(compound([(9, 'pos', bytes([6])+integer(3)+pos),
                                  (9, 'blockPos', bytes([3])+integer(3)+tile), (10, 'nbt', nbt)]))
    data = compound([(3, 'DataVersion', integer(3465)),
                     (9, 'size', b'\3'+integer(3)+b''.join(integer(n) for n in manifest['dimensions'])),
                     (9, 'palette', b'\12'+integer(len(palette))+b''.join(palette)),
                     (9, 'blocks', b'\12'+integer(len(blocks))+b''.join(blocks)),
                     (9, 'entities', b'\12'+integer(len(entities))+b''.join(entities))])
    raw = gzip.compress(tag(10, '', data), mtime=0)
    decoded = read_nbt(gzip.decompress(raw))
    assert len(decoded['blocks']) == len(manifest['blocks'])
    return raw


def main():
    data = json.loads((SOURCE/'manifests'/f'{NAME}.json').read_text())
    roles = masks()
    # Preserve every authored tower/support/roof cell, replacing only the courtyard.
    blocks = {tuple(b['logical_pos']): b for b in data['blocks']
              if b['logical_pos'][2] < 7 or b['logical_pos'][1] > 0}

    def put(x, y, z, state, role='structure', operation='place'):
        logical = [x, y, z]
        blocks[tuple(logical)] = dict(pos=[x, y+1, z+1], logical_pos=logical,
                                     state=state, role=role, operation=operation)

    terrain = []
    for role, cells in roles.items():
        for x, z in sorted(cells):
            if role == 'fountain': continue
            ground = 'minecraft:dirt_path' if role == 'path' else 'minecraft:grass_block[snowy=false]' if role == 'grass' else 'minecraft:dirt'
            put(x, -1, z+7, ground, 'terrain_'+role, 'prepare_terrain')
            terrain.append(dict(pos=[x, -1, z+7], role='grass' if role == 'grass' else 'path' if role == 'path' else 'support'))
            if role == 'collector': put(x, 0, z+7, 'automatons:lumina_collector')
            elif role == 'wall': put(x, 0, z+7, 'minecraft:cobblestone_wall')
    for x in range(10, 15):
        for z in (5, 6):
            put(x, -1, z, 'minecraft:dirt_path', 'terrain_path', 'prepare_terrain')
            terrain.append(dict(pos=[x, -1, z], role='path'))
    for x in (9, 15):
        for z in (4, 5, 6): put(x, 0, z, 'minecraft:cobblestone_wall')
    for x, z in roles['fountain']:
        put(x, -1, z+7, 'minecraft:stone_bricks', 'fountain')
    rim = {(x, z) for x, z in roles['fountain'] if x in (10, 14) or z in (10, 14)}
    assert len(rim) == 12
    for x, z in rim: put(x, 0, z+7, 'minecraft:stone_bricks', 'fountain')
    for y in range(3): put(12, y, 19, 'minecraft:stone_bricks', 'fountain')
    put(12, 3, 19, 'minecraft:water[level=0]', 'fountain_source', 'supply_water')
    # Author connected wall states; runtime also accepts vanilla neighbor updates.
    walls = {p for p, b in blocks.items() if b['state'] == 'minecraft:cobblestone_wall'}
    for x, y, z in walls:
        props = {direction: 'low' if (x+dx, y, z+dz) in walls else 'none'
                 for direction, dx, dz in [('north',0,-1),('east',1,0),('south',0,1),('west',-1,0)]}
        # Posts are part of each wall block, never extra blocks in an opening.
        props.update(up='true',waterlogged='false')
        blocks[x,y,z]['state'] += '['+','.join(f'{k}={v}' for k,v in sorted(props.items()))+']'
    data['blocks'] = sorted(blocks.values(), key=lambda b:(b['pos'][1], b['pos'][2], b['pos'][0]))
    data['layout_revision'] = 2
    data['features']['healing_position'] = [12, 0, 23]  # courtyard M17
    work = data['worksite']
    work.pop('collector_beds',None)
    work['collector_rotation_rule'] = 'Rotate drawn Collector positions unchanged; intersect actual world -1..+2 scan with rotated grass mask.'
    work['collectors'] = [[x,0,z+7] for x,z in sorted(roles['collector'])]
    work['garden_cells'] = [[x,0,z+7] for x,z in sorted(roles['grass'])]
    work['terrain_operations'] = terrain
    work['surface_counts'] = {role:len(cells) for role,cells in roles.items()}
    work['healing_clearing_xz'] = [[10,22],[14,25]]
    work['fountain'] = dict(floor=[[x,-1,z+7] for x,z in sorted(roles['fountain'])],
                            source=[12,3,19], basin=[[x,0,z+7] for x in range(11,14) for z in range(11,14) if (x,z)!=(12,12)],
                            masonry=36, water_buckets=1, returned_buckets=1)
    costs = Counter()
    for b in data['blocks']:
        block=b['state'].split('[')[0]
        if block in ('minecraft:air','automatons:totem','minecraft:water') or b['operation']=='prepare_terrain': continue
        item='minecraft:torch' if block=='minecraft:wall_torch' else block.replace('_wall_banner','_banner')
        costs[item] += 2 if 'type=double' in b['state'] else 1
    assert costs['minecraft:cobblestone_wall']==88
    assert sum(b['role']=='fountain' for b in data['blocks'])==36
    data['material_bill'] = dict(construction_items=dict(sorted(costs.items())),
        terrain_fill_if_not_reused={'minecraft:dirt':len(terrain)},
        terrain_work={'hammer_path_conversions':232,'hammer_grass_conversions':288},
        fluid_operations={'minecraft:water_bucket':1,'returned_minecraft:bucket':1},
        already_placed_anchor_items={'automatons:totem':1})
    data['provenance'] = 'Courtyard follow-up REQUEST.txt; original raised tower retained. Generated by tools/author_courtyard.py.'
    for folder in ('manifests','structures','schematics','previews'): (OUT/folder).mkdir(parents=True,exist_ok=True)
    (OUT/'manifests'/f'{NAME}.json').write_text(json.dumps(data,indent=2)+'\n')
    (OUT/'structures'/f'{NAME}.nbt').write_bytes(native_nbt(data))
    full=[]
    for y in range(data['dimensions'][1]):
        for z in range(data['dimensions'][2]):
            for x in range(data['dimensions'][0]):
                b=blocks.get((x,y-1,z-1))
                full.append(dict(x=x,y=y,z=z,state=b['state'] if b else 'minecraft:structure_void'))
    schematic=dict(size=data['dimensions'],anchor=data['origin_local'],blocks=full,frames=[])
    (OUT/'schematics'/f'{NAME}.schem').write_bytes(export_schem(schematic))
    (OUT/'materials.json').write_text(json.dumps(data['material_bill'],indent=2)+'\n')
    print(json.dumps(dict(surface=work['surface_counts'],bill=data['material_bill']),indent=2))


if __name__=='__main__': main()
