"""Versioned quarry fence, crafter display, and wrench; original buildings remain repairable."""
from pathlib import Path
from collections import Counter
import json, shutil
from asset_pixels import RES, canvas, png, rgb, write
from author_courtyard import native_nbt
from import_worksites import export_schem

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'build/town-schematics'
OUT.mkdir(parents=True, exist_ok=True)
buildings = RES / 'data/automatons/buildings'
for name in ['quarryton_surface', 'crafterton_workshop']:
    if name == 'quarryton_surface' and (buildings/'quarryton_surface_v2.json').exists():
        continue  # Superseded by author_quarry_floor.py; keep the versioned layout.
    path = buildings / (name + '.json')
    original = buildings / (name + '_v1.json')
    if not original.exists(): shutil.copyfile(path, original)
    data = json.loads(original.read_text())
    if name == 'quarryton_surface':
        # Expand outward. Logical work coordinates and the 15x15 excavation never change.
        data['size'] = [17, 8, 26]
        data['anchor'][0] += 1
        data['logical_min'][0] = -1
        for b in data['blocks']: b['x'] += 1
        blocks = {(b['x'], b['y'], b['z']):b for b in data['blocks']}
        fence = {(x,z) for x in range(17) for z in range(9,26) if x in (0,16) or z in (9,25)}
        # Leave the existing ladder approach unobstructed; fence both sides of that entrance.
        fence.remove((8,9))
        for x,z in fence:
            props = {direction:str((x+dx,z+dz) in fence).lower()
                     for direction,dx,dz in [('north',0,-1),('east',1,0),('south',0,1),('west',-1,0)]}
            props['waterlogged']='false'
            state='minecraft:oak_fence['+','.join(f'{k}={v}' for k,v in sorted(props.items()))+']'
            blocks[x,4,z]=dict(x=x,y=4,z=z,state=state,role='structure',operation='place')
            blocks[x,3,z]=dict(x=x,y=3,z=z,state='minecraft:cobblestone',role='structure',operation='place')
        data['blocks']=sorted(blocks.values(),key=lambda b:(b['y'],b['z'],b['x']))
    else:
        # South-facing wall above the two-high door; ItemFrame tile is outside the wall.
        data['size'][2] = 8
        data['frames']=[dict(tile=[3,3,7],item='automatons:wrench',facing=3)]
    data['layout_revision']=3
    costs=Counter()
    for b in data['blocks']:
        state=b['state']; block=state.split('[')[0]
        if block in ('minecraft:air','automatons:totem','minecraft:water') or b.get('operation')=='prepare_terrain':continue
        if 'half=upper' in state or 'part=head' in state:continue
        costs['minecraft:torch' if block=='minecraft:wall_torch' else block] += 2 if 'type=double' in state else 1
    for frame in data['frames']: costs['minecraft:item_frame']+=1; costs[frame['item']]+=1
    costs['minecraft:armor_stand'] += len(data.get('armor_stands',[]))
    data['materials']=dict(sorted((k,v) for k,v in costs.items() if v))
    data['material_bill']['construction_items']=data['materials']
    write(path,data)
    manifest=dict(dimensions=data['size'],blocks=[dict(pos=[b['x'],b['y'],b['z']],state=b['state']) for b in data['blocks']])
    # Native block preview has no live entities; runtime/schematic frame metadata supplies display.
    (RES/'data/automatons/structures/expansion'/f'{name}.nbt').write_bytes(native_nbt(manifest))
    existing={(b['x'],b['y'],b['z']):b for b in data['blocks']}
    export=dict(data)
    export['blocks']=[existing.get((x,y,z),dict(x=x,y=y,z=z,state='minecraft:structure_void'))
                     for y in range(data['size'][1]) for z in range(data['size'][2]) for x in range(data['size'][0])]
    (OUT/f'{name}.schem').write_bytes(export_schem(export))
    write(OUT/f'{name}.json',data)

# Use the same native 16px authoring approach as the existing hammer and component icons.
pixels = canvas()
palette = ['1d303c', '425b6d', '66849b', '98b7ca', 'cde5f4']
shape = [
    "................",
    "...........000..",
    "..........0432..",
    ".........030....",
    ".........030....",
    ".........023000.",
    "........020232..",
    ".......020......",
    "......0400......",
    ".....020........",
    "....0300........",
    "..4020..........",
    ".02400..........",
    "..1242..........",
    "..0110..........",
    "................",
]
for y, row in enumerate(shape):
    for x, color in enumerate(row):
        if color != '.':
            pixels[y][x] = rgb(palette[int(color)])
png(RES/'assets/automatons/textures/item/wrench.png',pixels)
write(RES/'assets/automatons/models/item/wrench.json',{'parent':'minecraft:item/handheld','textures':{'layer0':'automatons:item/wrench'}})
write(RES/'data/automatons/recipes/wrench.json',{'type':'minecraft:crafting_shaped','pattern':['I I',' I ',' S '],
    'key':{'I':{'item':'minecraft:iron_ingot'},'S':{'item':'minecraft:stick'}},'result':{'item':'automatons:wrench'}})
write(RES/'data/automatons/advancements/recipes/wrench.json',{'parent':'minecraft:recipes/root',
    'criteria':{'has_iron':{'trigger':'minecraft:inventory_changed','conditions':{'items':[{'items':['minecraft:iron_ingot']} ]}}},
    'rewards':{'recipes':['automatons:wrench']}})
lang_path=RES/'assets/automatons/lang/en_us.json'
lang=json.loads(lang_path.read_text(encoding='utf-8'));lang['item.automatons.wrench']='Wrench';write(lang_path,lang)
table_path=RES/'data/automatons/construction_materials.json'
table=json.loads(table_path.read_text())
table['blueprints']=sorted(p.stem for p in buildings.glob('*.json'))
table['items']=sorted(set(table['items'])|{'automatons:wrench','minecraft:oak_fence'})
write(table_path,table)
print('Authored fenced quarry and wrench workshop, preserved legacy layouts, and created wrench assets/recipe.')
