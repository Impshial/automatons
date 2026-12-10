"""Original pixel-grid town assets; geometry and handbook scenes share the final runtime plans."""
from pathlib import Path
import json, zipfile
from asset_pixels import png, canvas, rgb, rect, write, RES, ROOT
from author_courtyard import native_nbt
from author_handbook_catalog import costs

def emit(path, value): write(RES/path,value)
PAUSED_RES=ROOT/'reference/disabled-town-content/src/main/resources'
def emit_paused(path,value):write(PAUSED_RES/path,value)
def model(name,data):emit_paused(f'assets/automatons/models/block/{name}.json',data)
def cube(a,b,texture):return dict(from_=a,to=b,faces={d:{'texture':texture} for d in ['north','south','east','west','up','down']})
def element(a,b,texture):
    c=cube(a,b,texture);c['from']=c.pop('from_');return c

stone=canvas();crystal=canvas();flame=canvas();metal=canvas()
for y in range(16):
    for x in range(16):
        stone[y][x]=rgb(['494352','63586e','776a80'][(x*13+y*7)%3])
        crystal[y][x]=rgb(['6d309e','9346cf','c88af3','efccff'][(x+y//3)%4])
        metal[y][x]=rgb(['353344','52516a','85839a'][(x//2+y)%3])
        width=2+(15-y)//4
        if 3<=y<=14 and abs(x-8+(y%4==0))<=min(5,(y-1)//2):
            flame[y][x]=rgb('f8dfff' if y>10 and abs(x-8)<2 else 'c38afa' if abs(x-8)<3 else '773cc4')
for name,data in [('lumina_stone',stone),('lumina_crystal',crystal),('lumina_flame',flame),('lumina_metal',metal)]:
    png(PAUSED_RES/f'assets/automatons/textures/block/{name}.png',data)
png(PAUSED_RES/'assets/automatons/textures/item/lumina_ember.png',flame)
png(RES/'assets/automatons/textures/misc/lumina_light.png',[[rgb('ffffff')]])
model('lumina_lamp',dict(textures={'stone':'automatons:block/lumina_stone','crystal':'automatons:block/lumina_crystal','particle':'automatons:block/lumina_stone'},elements=[element([1,0,1],[15,3,15],'#stone'),element([3,3,3],[13,5,13],'#stone'),element([5,5,5],[11,13,11],'#crystal'),element([3,13,3],[13,16,13],'#stone')]+[element([x,3,z],[x+2,14,z+2],'#stone') for x,z in [(2,2),(12,2),(2,12),(12,12)]]))
emit_paused('assets/automatons/blockstates/lumina_lamp.json',{'variants':{'':{'model':'automatons:block/lumina_lamp'}}})
for hanging in [False,True]:
    suffix='_hanging' if hanging else ''
    # Frame has actual corner posts; crossed flame planes stay readable from every side.
    es=[element([4,1,4],[12,3,12],'#metal'),element([4,12,4],[12,14,12],'#metal')]
    es += [element([x,3,z],[x+1,12,z+1],'#metal') for x,z in [(4,4),(11,4),(4,11),(11,11)]]
    es += [element([7,14,7],[9,16,9],'#metal'),element([5,3,7.99],[11,12,8.01],'#flame'),element([7.99,3,5],[8.01,12,11],'#flame')]
    model('lumina_lantern'+suffix,dict(render_type='minecraft:cutout',textures={'metal':'automatons:block/lumina_metal','flame':'automatons:block/lumina_flame','particle':'automatons:block/lumina_metal'},elements=es))
emit_paused('assets/automatons/blockstates/lumina_lantern.json',{'variants':{f'hanging={str(h).lower()}':{'model':'automatons:block/lumina_lantern'+('_hanging' if h else '')} for h in [False,True]}})
game=Path('C:/Users/impsh/curseforge/minecraft/Install/versions/1.20.1/1.20.1.jar')
with zipfile.ZipFile(game) as z:
    from author_campfire import generate
    generate(z)
    for name in ['campfire','campfire_off']:
        d=json.loads(z.read(f'assets/minecraft/models/block/{name}.json'))
        d['render_type']='minecraft:cutout'
        if name=='campfire':d['textures']['fire']='automatons:block/lumina_campfire_fire'
        model('lumina_'+name,d)
    states=json.loads(z.read('assets/minecraft/blockstates/campfire.json'))
    for variant in states['variants'].values():variant['model']=variant['model'].replace('minecraft:block/campfire','automatons:block/lumina_campfire')
    emit_paused('assets/automatons/blockstates/lumina_campfire.json',states)
for name in ['lumina_lamp','lumina_lantern','lumina_campfire']:
    emit_paused(f'assets/automatons/models/item/{name}.json',{'parent':f'automatons:block/{name}'})
    functions=[]
    if name=='lumina_campfire':functions=[{'function':'minecraft:copy_nbt','source':'block_entity','ops':[{'source':'Charge','target':'BlockEntityTag.Charge','op':'replace'}]}]
    emit_paused(f'data/automatons/loot_tables/blocks/{name}.json',{'type':'minecraft:block','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':'automatons:'+name,'functions':functions}],'conditions':[{'condition':'minecraft:survives_explosion'}]}]})
emit_paused('assets/automatons/models/item/lumina_ember.json',{'parent':'minecraft:item/generated','textures':{'layer0':'automatons:item/lumina_ember'}})
emit_paused('assets/automatons/models/item/ashwisp_spawn_egg.json',{'parent':'minecraft:item/template_spawn_egg'})
recipes={
 'lumina_lamp':([' S ','SIS',' S '],{'S':{'item':'minecraft:stone_bricks'},'I':{'item':'automatons:infused_lumite_shard'}}),
 'lumina_lantern':(['NNN','NIN','NNN'],{'N':{'item':'minecraft:iron_nugget'},'I':{'item':'automatons:infused_lumite_shard'}}),
 'lumina_campfire':(['SIS',' E ','LLL'],{'S':{'item':'minecraft:stick'},'I':{'item':'automatons:infused_lumite_shard'},'E':{'item':'automatons:lumina_ember'},'L':{'tag':'minecraft:logs'}})}
for name,(pattern,key) in recipes.items():
    emit_paused(f'data/automatons/recipes/{name}.json',dict(type='minecraft:crafting_shaped',pattern=pattern,key=key,result={'item':'automatons:'+name,'count':1}))
    emit_paused(f'data/automatons/advancements/recipes/{name}.json',{'parent':'minecraft:recipes/root','criteria':{'has_shard':{'trigger':'minecraft:inventory_changed','conditions':{'items':[{'items':['automatons:infused_lumite_shard']}]}}},'rewards':{'recipes':['automatons:'+name]}})
emit_paused('data/automatons/loot_tables/entities/ashwisp.json',{'type':'minecraft:entity','pools':[{'rolls':1,'entries':[{'type':'minecraft:item','name':'automatons:lumina_ember'}]}]})
emit_paused('data/automatons/forge/biome_modifier/ashwisp.json',{'type':'forge:add_spawns','biomes':'#minecraft:is_nether','spawners':[{'type':'automatons:ashwisp','weight':3,'minCount':1,'maxCount':1}]})
for tag,values in [('campfires',['lumina_campfire']),('mineable/axe',['lumina_campfire']),('mineable/pickaxe',['lumina_lamp','lumina_lantern'])]:
    path=PAUSED_RES/f'data/minecraft/tags/blocks/{tag}.json';old=json.loads(path.read_text()) if path.exists() else {'replace':False,'values':[]}
    old['values']=sorted(set(old['values']+[f'automatons:{x}' for x in values]));write(path,old)
# Native 5x5 shack with a rear-wall Totem and a north entrance.
blocks={}
def put(x,y,z,state):blocks[(x,y,z)]=state
for x in range(5):
 for z in range(5):
  put(x,0,z,'minecraft:cobblestone')
  for y in range(1,4):put(x,y,z,'minecraft:oak_planks' if x in (0,4) or z in (0,4) else 'minecraft:air')
  put(x,4,z,'minecraft:oak_slab[type=bottom,waterlogged=false]')
put(3,1,4,'automatons:totem')
for y,half in [(1,'lower'),(2,'upper')]:put(2,y,0,f'minecraft:oak_door[facing=north,half={half},hinge=left,open=false,powered=false]')
put(1,1,3,'minecraft:chest[facing=north,type=left,waterlogged=false]');put(2,1,3,'minecraft:chest[facing=north,type=right,waterlogged=false]')
shack={'version':4,'size':[5,5,5],'anchor':[3,1,4],'kind':'worksite','blocks':[dict(x=x,y=y,z=z,state=s) for (x,y,z),s in sorted(blocks.items())],
 'features':{'door':[2,1,0],'totem':[3,1,4]},'frames':[{'tile':[2,3,-1],'item':'minecraft:iron_shovel','facing':2}],
 'worksite':{'entrances':[{'feature':'door','outward':'north','role':'settlement'}],'storage_groups':[{'name':'landscaping supplies','blocks':[[1,1,3],[2,1,3]],'double_chests':1,'empty':True}]}}
shack['materials']=costs(shack)
emit('data/automatons/buildings/landscaper_shack.json',shack)
for name in ['landscaper_shack','fisherton_hut_dock']:
    d=json.loads((RES/f'data/automatons/buildings/{name}.json').read_text());d['materials']=costs(d)
    if 'material_bill' in d:d['material_bill']['construction_items']=costs(d)
    emit(f'data/automatons/buildings/{name}.json',d)
    raw=native_nbt({'dimensions':d['size'],'blocks':[{'pos':[b['x'],b['y'],b['z']],'state':b['state']} for b in d['blocks']]})
    (RES/f'data/automatons/structures/expansion/{name}.nbt').write_bytes(raw)
    (ROOT/f'resourcepacks/Automatons-Guide/assets/automatons/guides/automatons/handbook/assets/structures/{name}.nbt').write_bytes(raw)
lang=RES/'assets/automatons/lang/en_us.json';d=json.loads(lang.read_text(encoding='utf-8'))
for key,value in list(d.items()):d[key]=value.replace('Luminariton Tower',"Wizard's Tower").replace('Luminariton','Wizard')
d['subtitles.automatons.guard_burst']='Guardington releases Lumina'
write(lang,d)
lang=PAUSED_RES/'assets/automatons/lang/en_us.json';d={}
for name,title in [('lumina_lamp','Lumina Lamp'),('lumina_lantern','Lumina Lantern'),('lumina_campfire','Lumina Campfire')]:d['block.automatons.'+name]=title
d.update({'item.automatons.lumina_ember':'Lumina Ember','entity.automatons.ashwisp':'Ashwisp','item.automatons.ashwisp_spawn_egg':'Ashwisp Spawn Egg','subtitles.automatons.ashwisp':'Ashwisp resonates'})
write(lang,d)
sounds=RES/'assets/automatons/sounds.json';d=json.loads(sounds.read_text()) if sounds.exists() else {}
d.setdefault('guard_burst', {'subtitle':'subtitles.automatons.guard_burst','sounds':[{'name':'automatons:guard_burst','attenuation_distance':16,'preload':True}]})
write(sounds,d)
sounds=PAUSED_RES/'assets/automatons/sounds.json';d={}
d['ashwisp']={'subtitle':'subtitles.automatons.ashwisp','sounds':[{'name':'minecraft:block.amethyst_block.resonate','type':'event','pitch':.7}]}
write(sounds,d)
print('PASS: town blocks, recipes, entity loot/spawn modifier, pixel assets, shack and fishing-door structures generated.')
