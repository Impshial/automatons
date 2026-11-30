"""Floor-level quarry access, fence returns and a second door; keep older build journals stable."""
from pathlib import Path
from collections import Counter
import json, shutil
from asset_pixels import RES, write
from author_courtyard import native_nbt
from import_worksites import export_schem
ROOT=Path(__file__).resolve().parents[1]
folder=RES/'data/automatons/buildings'
path=folder/'quarryton_surface.json'; legacy=folder/'quarryton_surface_v2.json'
if not legacy.exists(): shutil.copy2(path,legacy)
d=json.loads(legacy.read_text())
# Drop the entire underground starter section. No air operation pre-digs a ladder hole.
d['size'][1]-=3; d['anchor'][1]-=3; d['logical_min'][1]=-1
a={}
for old in d['blocks']:
 if old['y']<3 or old['state'].startswith('minecraft:ladder'):continue
 b=dict(old);b['y']-=3;a[b['x'],b['y'],b['z']]=b
def put(x,y,z,state):
 a[x+1,y+1,z]=dict(x=x+1,y=y+1,z=z,state=state,role='clear' if state=='minecraft:air' else 'structure',operation='clear' if state=='minecraft:air' else 'place')
# Two unobstructed columns to either side of the center ladder. Returns meet corner logs.
for x in (5,6,8,9):put(x,0,9,'minecraft:air')
for x in (4,10):
 for z in (7,8,9):put(x,0,z,'minecraft:oak_fence')
# Compute every fence connection, including the two building corner logs.
fences={(b['x'],b['z']) for b in a.values() if b['state'].startswith('minecraft:oak_fence')}
for x,z in fences:
 props={}
 for face,dx,dz in [('north',0,-1),('east',1,0),('south',0,1),('west',-1,0)]:
  neighbor=a.get((x+dx,1,z+dz),{}).get('state','')
  props[face]=str((x+dx,z+dz) in fences or neighbor.startswith('minecraft:oak_log')).lower()
 props['waterlogged']='false'
 a[x,1,z]['state']='minecraft:oak_fence['+','.join(f'{k}={v}' for k,v in sorted(props.items()))+']'
for y,half in [(0,'lower'),(1,'upper')]:
 put(6,y,0,f'minecraft:oak_door[facing=north,half={half},hinge=left,open=false,powered=false]')
d['features']['pit_door']=d['features']['door']
d['features']['door']=[6,0,0]
d['worksite']['entrances']=[dict(feature='door',outward='north',role='settlement'),dict(feature='pit_door',outward='south',role='quarry')]
d['worksite']['quarry']['restricted_approach_xz']=[[5,7],[9,9]]
d['worksite']['shaft']['starter_rungs']=0
d['layout_revision']=4
d['blocks']=sorted(a.values(),key=lambda b:(b['y'],b['z'],b['x']))
costs=Counter()
for b in d['blocks']:
 state=b['state'];block=state.split('[')[0]
 if block in ('minecraft:air','automatons:totem','minecraft:water') or b.get('operation')=='prepare_terrain' or 'half=upper' in state or 'part=head' in state:continue
 costs['minecraft:torch' if block=='minecraft:wall_torch' else block]+=2 if 'type=double' in state else 1
for f in d['frames']:costs['minecraft:item_frame']+=1;costs[f['item']]+=1
d['materials']=dict(sorted(costs.items()));d['material_bill']['construction_items']=d['materials']
write(path,d)
manifest=dict(dimensions=d['size'],blocks=[dict(pos=[b['x'],b['y'],b['z']],state=b['state']) for b in d['blocks']])
(RES/'data/automatons/structures/expansion/quarryton_surface.nbt').write_bytes(native_nbt(manifest))
out=ROOT/'build/town-schematics';out.mkdir(exist_ok=True,parents=True)
e=dict(d);e['blocks']=[a.get((x,y,z),dict(x=x,y=y,z=z,state='minecraft:structure_void')) for y in range(d['size'][1]) for z in range(d['size'][2]) for x in range(d['size'][0])]
(out/'quarryton_surface.schem').write_bytes(export_schem(e));write(out/'quarryton_surface.json',d)
print(d['materials'])
