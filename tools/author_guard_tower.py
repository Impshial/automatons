"""Convert the supplied legacy MCEdit tower once at authoring time; no runtime importer."""
import gzip
import json
from collections import Counter
from pathlib import Path
from import_mine_arch import read_nbt

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / 'src/main/resources'

def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + '\n', encoding='utf-8')

def main():
    source = ROOT/'reference/guard-tower-0.15.0/Guard-Tower.schematic'
    n = read_nbt(gzip.decompress(source.read_bytes()))
    assert [n[k] for k in ('Width','Height','Length')] == [8,7,8]
    blocks = []
    for i, (bid, data) in enumerate(zip(n['Blocks'], n['Data'])):
        x,y,z = i%8,i//64,i//8%8
        if bid == 0: state = 'minecraft:air'
        elif bid == 98: state = 'minecraft:stone_bricks'
        elif bid == 44:
            assert data in (5,13)
            state = f'minecraft:stone_brick_slab[type={"top" if data==13 else "bottom"},waterlogged=false]'
        elif bid == 160:
            assert data == 3
            sides = ('east','west') if z in (0,7) else ('north','south')
            state = 'minecraft:light_blue_stained_glass_pane[' + ','.join(f'{d}={str(d in sides).lower()}' for d in ('north','east','south','west')) + ',waterlogged=false]'
        elif bid == 5:
            assert (x,y,z) in [(a,b,0) for a in (3,4) for b in range(3)] and data == 1
            state = f'automatons:guard_door[facing=north,open=false,part={y*2+x-3}]'
        elif bid == 168:
            assert (x,y,z,data) == (5,0,7,2)
            state = 'automatons:totem'
        elif bid == 54:
            assert (x,y,z) in [(1,0,6),(2,0,6)] and data == 2
            state = f'minecraft:chest[facing=north,type={"left" if x==1 else "right"},waterlogged=false]'
        else: raise AssertionError((bid,data))
        blocks.append(dict(x=x,y=y,z=z,state=state))
    # Full stone foundation at y=-1; the supplied wall/door/totem coordinates stay unchanged.
    blocks.extend(dict(x=x,y=-1,z=z,state='minecraft:stone') for x in range(8) for z in range(8))
    costs=Counter(b['state'].split('[')[0] for b in blocks if b['state'] not in ('minecraft:air','automatons:totem') and not (b['state'].startswith('automatons:guard_door') and 'part=0]' not in b['state']))
    assert costs == {'minecraft:stone_bricks':157,'minecraft:stone_brick_slab':52,'minecraft:light_blue_stained_glass_pane':16,'minecraft:chest':2,'automatons:guard_door':1,'minecraft:stone':64}, costs
    write(RES/'data/automatons/buildings/guard_tower.json', dict(version=4,kind='worksite',size=[8,8,8],anchor=[5,1,7],logical_min=[0,-1,0],blocks=[dict(b,y=b['y']+1) for b in blocks],materials=dict(sorted(costs.items())),features=dict(door=[3,0,0],totem=[5,0,7]),worksite=dict(entrances=[dict(feature='door',outward='north',role='settlement',width=2,height=3)],storage_groups=[dict(name='recovery supplies',blocks=[[1,0,6],[2,0,6]],double_chests=1,empty=True)])))
    from author_courtyard import native_nbt
    scene=[dict(pos=[b['x'],b['y']+1,b['z']],state=b['state']) for b in blocks]
    preview=ROOT/'resourcepacks/Automatons-Guide/assets/automatons/guides/automatons/handbook/assets/structures/guard_tower.nbt'
    preview.parent.mkdir(parents=True,exist_ok=True)
    preview.write_bytes(native_nbt(dict(dimensions=[8,8,8],blocks=scene)))
    variants={}
    for facing,rot in [('north',0),('east',90),('south',180),('west',270)]:
        for opened in (False,True):
            for part in range(6):
                variants[f'facing={facing},open={str(opened).lower()},part={part}']={'model':f'automatons:block/guard_door_{part}_{int(opened)}','y':rot}
    write(RES/'assets/automatons/blockstates/guard_door.json',dict(variants=variants))
    for part in range(6):
        for opened in (False,True):
            # Two inset leaves leave a 1.75-block clear opening; ordinary 0.7-wide workers also clear block-centered paths.
            left=part%2==0
            lo,hi=([0,0,0],[2,16,16]) if opened and left else ([14,0,0],[16,16,16]) if opened else ([0,0,0],[16,16,2])
            # Split the wood around the straps instead of intersecting solids.
            # Omit internal faces and seams between the six neighboring panels.
            elements=[]
            def element(low, high, texture, omit=()):
                faces={d:dict(texture=texture) for d in ('north','east','south','west','up','down') if d not in omit}
                if high[1]==16 and part//2<2: faces.pop('up',None)
                if low[1]==0 and part//2>0: faces.pop('down',None)
                if not opened: faces.pop('east' if left else 'west',None)
                elements.append({'from':low,'to':high,'faces':faces})
            if part//2 == 1:
                element(lo,hi,'#wood')
            else:
                y=11 if part//2==0 else 3
                element(lo,[hi[0],y,hi[2]],'#wood',('up',))
                element([lo[0],y+2,lo[2]],hi,'#wood',('down',))
                slo,shi=([-1,y,0],[3,y+2,16]) if opened and left else ([13,y,0],[17,y+2,16]) if opened else ([0,y,-1],[16,y+2,3])
                element(slo,shi,'#iron')
            write(RES/f'assets/automatons/models/block/guard_door_{part}_{int(opened)}.json',dict(parent='minecraft:block/block',textures=dict(wood='minecraft:block/spruce_planks',iron='minecraft:block/iron_block',particle='minecraft:block/spruce_planks'),elements=elements))
    write(RES/'assets/automatons/models/item/guard_door.json',dict(parent='automatons:block/guard_door_0_0'))
    write(RES/'data/automatons/loot_tables/blocks/guard_door.json',dict(type='minecraft:block',pools=[dict(rolls=1,conditions=[dict(condition='minecraft:block_state_property',block='automatons:guard_door',properties=dict(part='0')),dict(condition='minecraft:survives_explosion')],entries=[dict(type='minecraft:item',name='automatons:guard_door')])]))
    write(RES/'data/automatons/recipes/guard_door.json',dict(type='minecraft:crafting_shaped',pattern=['PIP','PIP','PIP'],key={'P':dict(item='minecraft:spruce_planks'),'I':dict(item='minecraft:iron_ingot')},result=dict(item='automatons:guard_door')))
    write(RES/'data/minecraft/tags/blocks/doors.json', {'replace':False,'values':['automatons:guard_door']})
    langpath=RES/'assets/automatons/lang/en_us.json'
    lang=json.loads(langpath.read_text(encoding='utf-8'));lang['block.automatons.guard_door']='Guard Door'
    write(langpath,lang)
    print('Guard Tower: exact source layout; 157 bricks, 52 slabs, 16 panes, 2 chests, 1 door, 64 stone foundation blocks.')

if __name__=='__main__': main()
