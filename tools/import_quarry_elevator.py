"""Import the supplied complete Sponge v2 quarry, preserving air/void semantics."""
from pathlib import Path
import gzip, json, shutil
from import_mine_arch import read_nbt
from import_buildings import decode
from author_courtyard import native_nbt
from author_handbook_catalog import costs

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT/'reference/update-0.17.0/schematics/Quarry_Elevator_Gates.schem'
target = ROOT/'src/main/resources/data/automatons/buildings/quarryton_surface.json'
data = json.loads(target.read_text(encoding='utf-8'))
decoded = decode(SOURCE)
assert decoded['size'] == [17, 8, 26]
data['size'] = decoded['size']
data['anchor'] = [8, 1, 0]
data['logical_min'] = [-1, -1, 0]
data['layout_revision'] = 6
data['blocks'] = [dict(b, role='clear' if b['state']=='minecraft:air' else 'structure',
                      operation='clear' if b['state']=='minecraft:air' else 'place')
                  for b in decoded['blocks'] if b['state'] != 'minecraft:structure_void']
assert sum(b['state'].startswith('minecraft:chest') for b in data['blocks']) == 16
assert sum(b['state'].startswith('automatons:totem') for b in data['blocks']) == 1
assert not any('ladder' in b['state'] for b in data['blocks'])
cells = {(b['x'],b['y'],b['z']): b['state'] for b in data['blocks']}
assert cells[8,0,9] == 'minecraft:cobblestone'
assert all((x,0,z) not in cells for x in range(1,16) for z in range(10,25))
data['features'].pop('shaft_mouth', None)
data['features']['quarry_origin'] = [7,0,9]
data['features']['elevator_upper'] = [11,0,7]
data['features']['elevator_lower'] = [12,0,10]
data['worksite'].pop('shaft',None)
data['worksite']['elevator'] = dict(
    platform=[[x-1,-1,z] for z in range(7,10) for x in range(13,15)],
    seats=[[x-1,0,z] for z in range(7,9) for x in range(13,15)],
    upper_wait=[[11,0,7],[11,0,8],[10,0,7],[10,0,8],[9,0,7],[9,0,8]],
    lower_wait=[[12,0,10],[13,0,10],[12,0,11],[13,0,11],[12,0,12],[13,0,12]],
    upper_outward='west',lower_outward='south')
data['worksite']['quarry']['restricted_approach_xz'] = [[10,7],[14,9]]
data['worksite']['elevator']['gates'] = [[12,0,9],[13,0,9]]
assert sum(b['state'].startswith('minecraft:oak_fence_gate') for b in data['blocks']) == 2
entities = read_nbt(gzip.decompress(SOURCE.read_bytes()))['Entities']
data['frames'] = [dict(tile=[e['TileX'], e['TileY'], e['TileZ']], item=e['Item']['id'], facing=e['Facing'])
                  for e in entities if e['Id'] == 'minecraft:item_frame']
assert data['frames'] == [dict(tile=[8,3,7], item='minecraft:stone_pickaxe', facing=3)]
assert cells[8,3,6].startswith('minecraft:oak_planks') and cells[8,1,6].startswith('minecraft:oak_door')
data['materials'] = costs(data)
data['material_bill']['construction_items'] = data['materials']
target.write_text(json.dumps(data,indent=2)+'\n',encoding='utf-8')
nbt = native_nbt(dict(dimensions=data['size'], frames=data['frames'], blocks=[dict(pos=[b['x'],b['y'],b['z']],state=b['state']) for b in data['blocks']]))
(ROOT/'src/main/resources/data/automatons/structures/expansion/quarryton_surface.nbt').write_bytes(nbt)
out=ROOT/'build/town-schematics';out.mkdir(parents=True,exist_ok=True)
shutil.copy2(SOURCE,out/'quarryton_surface.schem')
shutil.copy2(target,out/'quarryton_surface.json')
print(json.dumps(data['materials'],indent=2))
print('PASS: complete quarry imported; 16 empty chest blocks; six paid platform planks; no starter excavation.')
