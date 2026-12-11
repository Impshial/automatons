"""Refresh handbook building costs/previews and profession models from current game assets.

Generated sections are bounded by markers; hand-edited instructions remain intact.
The client review independently checks these item counts against BuildingTemplate.materials.
"""
from collections import Counter
from pathlib import Path
import hashlib, json, re, zipfile

ROOT = Path(__file__).resolve().parents[1]
BOOK = ROOT/'resourcepacks/Automatons-Guide/assets/automatons/guides/automatons/handbook'
BUILDINGS = [
    ('minehead', 'mine', 'Mine', 'minington', 'minecraft:stone_pickaxe'),
    ('lumber', 'lumber-yard', 'Lumber Yard', 'lumberton', 'minecraft:stone_axe'),
    ('farm', 'farm', "Farmer's Shed", 'farmington', 'minecraft:stone_hoe'),
    ('warehouse', 'warehouse', 'Warehouse', 'runnerton', 'minecraft:chest'),
    ('builder', 'builders-shed', "Builder's Workshop", 'buildington', 'automatons:hammer'),
    ('hunterton_shed', 'hunting-shed', 'Hunting Shed', 'hunterton', 'minecraft:bow'),
    ('crafterton_workshop', 'crafting-workshop', 'Crafting Workshop', 'crafterton', 'automatons:wrench'),
    ('fisherton_hut_dock', 'fishing-dock', 'Fishing Dock', 'fisherton', 'minecraft:fishing_rod'),
    ('rancherton_ranch', 'ranch', 'Ranch', 'rancherton', 'minecraft:lead'),
    ('quarryton_surface', 'quarry', 'Quarry', 'quarryton', 'minecraft:diamond_pickaxe'),
    ('luminariton_tower_courtyard', 'luminariton-tower', "Wizard's Tower", 'luminariton', 'automatons:luminall_bottle'),
    ('guard_tower', 'guard-tower', 'Guard Tower', 'guardington', 'automatons:guard_door'),
    ('pedestal_hall', 'pedestal-hall', 'Pedestal Hall', 'buildington', 'automatons:pedestal'),
    ('infirmary', 'infirmary', 'Infirmary', 'healerton', 'minecraft:brewing_stand'),
    ('landscaper_shack', 'landscapers-shack', "Landscaper's Shack", 'landscaper', 'minecraft:iron_shovel'),
]
JOBS = ['lumberton','minington','runnerton','buildington','farmington','operatorton',
        'hunterton','crafterton','fisherton','rancherton','quarryton','luminariton','guardington','landscaper','healerton']
INTRO = {
    'pedestal-hall': 'Place a Pedestal and approve the hall preview. Assemble a worker at the Pedestal and complete the Builder’s Workshop. A Builder can then build the hall around the working Pedestal.',
    'infirmary': 'Two double chests hold medical supplies. Two brewing stands, a water cauldron and two patient beds are inside. Assign a Healer after construction.',
    'guard-tower': 'Choose **Guard Tower** at a new Totem. This shared recovery building serves Guardians on the same Pedestal Network without assigning them to it.',
    'landscapers-shack': 'Choose **Landscaper\'s Shack** at a Totem. Supply tools, dirt, oak planks and fences for paths. Landscapers gather wildflowers for the path edges and can also use flowers from the shack chest.',
    'hunting-shed': 'Choose **Hunting Shed** at a Totem. The shed is a supply base; Hunters hunt within six chunks of the home Pedestal.',
    'crafting-workshop': 'Choose **Crafting Workshop** at a Totem. The workshop provides crafting and smelting stations, storage and a Wrench display above the door.',
    'fishing-dock': 'Choose **Fishing Dock** at a Totem. Keep the dock and its water clear, then supply fishing rods and assign Fishers.',
    'ranch': 'Choose **Ranch** at a Totem. The plan includes the shed and fenced pasture. Bring livestock and working supplies after construction; keep the gate and handling area clear.',
    'quarry': 'Choose **Quarry** at a Totem. The plan includes the surface building and wooden safety fence around the excavation area. Quarry Miners excavate the pit after construction.',
    'luminariton-tower': "Choose **Wizard's Tower** at a Totem. The plan includes the tower, workshop, fountain, paths, healing area and collector gardens. Keep the tower ladder and courtyard approaches clear.",
}

PROFESSION_TITLES = {'lumberton': 'Lumberjack', 'minington': 'Tunnel Miner', 'runnerton': 'Runner', 'buildington': 'Builder', 'farmington': 'Farmer', 'operatorton': 'Operator', 'hunterton': 'Hunter', 'crafterton': 'Crafter', 'fisherton': 'Fisher', 'rancherton': 'Rancher', 'quarryton': 'Quarry Miner', 'luminariton': 'Wizard', 'guardington': 'Guardian', 'healerton': 'Healer'}

def section(text, marker, content):
    start, end = f'<a name="generated-{marker}-start" />', f'<a name="generated-{marker}-end" />'
    block = start+'\n\n'+content.strip()+'\n\n'+end
    if start in text:
        return re.sub(re.escape(start)+r'.*?'+re.escape(end), lambda m:block, text, flags=re.S)
    return text.rstrip()+'\n\n'+block+'\n'

def costs(data):
    result = Counter()
    for block in data['blocks']:
        name, _, props = block['state'].partition('[')
        if name in ('minecraft:air','automatons:totem','automatons:pedestal') or name.endswith('_door') and 'half=upper' in props: continue
        if name == 'automatons:guard_door' and 'part=0]' not in props: continue
        if name in ('minecraft:grass_block','minecraft:farmland','minecraft:dirt_path'): name = 'minecraft:dirt'
        elif name == 'minecraft:water':
            if props and 'level=0' not in props: continue
            name = 'minecraft:water_bucket'
        elif name.endswith('_bed') and 'part=head' in props: continue
        elif name == 'minecraft:water_cauldron':
            result['minecraft:water_bucket'] += 1
            name = 'minecraft:cauldron'
        elif name.startswith('minecraft:potted_'):
            result['minecraft:' + name.split('potted_',1)[1]] += 1
            name = 'minecraft:flower_pot'
        elif name == 'minecraft:wall_torch': name = 'minecraft:torch'
        elif name.endswith('_wall_banner'): name = name.replace('_wall_banner','_banner')
        result[name] += 2 if name.endswith('_slab') and 'type=double' in props else 1
    for frame in data.get('frames',[]):
        result['minecraft:item_frame'] += 1; result[frame['item']] += 1
    if data.get('armor_stands'): result['minecraft:armor_stand'] += len(data['armor_stands'])
    return dict(sorted(result.items()))

def scene(name, data):
    zoom = '1.3' if max(data['size']) <= 11 else '.8' if max(data['size']) <= 26 else '.6'
    lines = [f'<GameScene zoom="{zoom}" interactive={{true}}>', f'  <ImportStructure src="../assets/structures/{name}.nbt" />']
    directions = {2:(0,0,-1),3:(0,0,1),4:(-1,0,0),5:(1,0,0)}
    for frame in data.get('frames',[]):
        x,y,z = frame['tile']; facing = frame.get('facing',2); dx,dy,dz = directions[facing]
        nbt = f'{{Fixed:1b,Invulnerable:1b,TileX:{x},TileY:{y},TileZ:{z},Facing:{facing}b,Item:{{id:"{frame["item"]}",Count:1b}}}}'
        lines.append(f'  <Entity id="minecraft:item_frame" rotationY="{ {2:180,3:0,4:90,5:270}[facing] }" x="{x+.5-dx*.46875}" y="{y+.5}" z="{z+.5-dz*.46875}" data=\'{nbt}\' />')
    for x,y,z in data.get('armor_stands',[]):
        lines.append(f'  <Entity id="minecraft:armor_stand" x="{x+.5}" y="{y}" z="{z+.5}" data="{{NoGravity:1b,Invulnerable:1b}}" />')
    yaw = -45 if name == 'infirmary' else 135
    lines += [f'  <IsometricCamera yaw="{yaw}" pitch="30" />','</GameScene>', '', 'Drag the preview to rotate it and inspect the building.']
    return '\n'.join(lines)

def main():
    game = Path('C:/Users/impsh/curseforge/minecraft/Install/versions/1.20.1/1.20.1.jar')
    with zipfile.ZipFile(game) as archive: lang = json.loads(archive.read('assets/minecraft/lang/en_us.json'))
    lang.update(json.loads((ROOT/'src/main/resources/assets/automatons/lang/en_us.json').read_text(encoding='utf-8')))
    def label(item):
        namespace, name = item.split(':')
        value = lang.get(f'item.{namespace}.{name}', lang.get(f'block.{namespace}.{name}'))
        assert value, f'No item label for {item}'
        return value
    catalog = {}
    for number,(name,slug,title,job,icon) in enumerate(BUILDINGS,1):
        source = ROOT/f'src/main/resources/data/automatons/buildings/{name}.json'
        data = json.loads(source.read_text()); materials = costs(data)
        page = BOOK/f'worksites/{slug}.md'
        if page.exists(): text = page.read_text(encoding='utf-8')
        else:
            text = f'---\nnavigation:\n  title: "{title}"\n  parent: "worksites/index.md"\n  position: {number+5}\n  icon: "{icon}"\ncategories:\n  - "worksites"\n---\n\n# {title}\n\n{INTRO[slug]}\n\n[{PROFESSION_TITLES.get(job, job.title())}](../professions/{job}.md) · [Construction and repairs](index.md)\n'
        # Refresh the existing preview, or insert it directly below the opening paragraph.
        marker = 'building-preview'
        if f'<a name="generated-{marker}-start" />' not in text:
            text = re.sub(r'<GameScene\b.*?</GameScene>\s*', '', text, flags=re.S)
            heading = text.index('\n# '); after = text.index('\n\n',text.index('\n\n',heading)+2)
            text = text[:after]+'\n\n'+section('',marker,scene(name,data)).strip()+text[after:]
        else: text = section(text,marker,scene(name,data))
        text = text.replace('## Materials\n','## Supplying the worksite\n')
        rows = ['<a name="building-materials" />','## Building materials','',
            'Full cost for the current building, including its furnishings and displayed items. Correctly placed existing blocks reduce the amount needed; **Build List → Missing** shows your site’s remaining shortage.', '',
            'Bring **one Totem** to place the site and **one extra Chest** for the temporary construction chest, which the Builder collects afterward. These are separate from the permanent materials below.', '',
            '| Material | Quantity |','| --- | ---: |']
        if name == 'pedestal_hall':
            rows[5] = 'The placed Pedestal supplies the anchor. Bring one extra Chest for construction.'
        for item,count in sorted(materials.items(),key=lambda pair:label(pair[0]).lower()):
            rows.append(f'| <ItemLink id="{item}" /> | {count:,} |')
        if 'minecraft:dirt' in materials:
            rows += ['', 'Dirt is the maximum fill requirement. Existing suitable ground is reused; the Builder makes grass and paths without requiring Grass Block or Dirt Path items.']
        if 'minecraft:water_bucket' in materials:
            rows += ['', 'Water Bucket quantities count water placements. Empty buckets are returned and can be refilled.']
        if slug in ('mine','quarry'):
            rows += ['', ('This table includes the surface building, fence and complete elevator. Supply tools, torches and fluid-plugging blocks separately; no ladders are needed.' if slug=='quarry' else 'This table covers the surface building. Underground ladders, torches, supports and mining supplies depend on excavation progress and are additional.')]
        if slug == 'farm': rows += ['', 'The field is prepared separately by Farmers. Supply a hoe, planting stock, one water bucket and one glass block for irrigation.']
        if slug == 'luminariton-tower': rows += ['', 'Garden planting stock, recharge bottles and infusion shards are working supplies and are additional.']
        text = section(text,'building-materials','\n'.join(rows))
        page.write_text(text,encoding='utf-8')
        catalog[name] = dict(page=f'worksites/{slug}.md', profession=job, title=title,
            source=str(source.relative_to(ROOT)).replace('\\','/'), sha256=hashlib.sha256(source.read_bytes()).hexdigest(),
            materials=materials, temporary_chest=1, placement_totem=int(name!='pedestal_hall'))
        if name=='pedestal_hall': catalog[name]['placement_pedestal']=1
    for job_id,job in enumerate(JOBS,1):
        page = BOOK/f'professions/{job}.md'; text = page.read_text(encoding='utf-8')
        entity = 'guardington' if job_id==13 else 'lumberton'
        zoom = '2.7' if job_id==13 else '4'
        outfits = json.loads((ROOT/'src/main/resources/data/automatons/worker_outfits.json').read_text(encoding='utf-8'))
        outfit = next(p for p in outfits['professions'] if p['job']==job_id)
        colors = ','.join(g['id']+":'"+g['default']+"'" for g in outfit['garments'])
        outfit_nbt = '{'+outfit['id']+':{'+colors+'}}'
        model = f'<GameScene zoom="{zoom}" interactive={{true}}>\n  <Entity id="automatons:{entity}" rotationY="180" data="{{Job:{job_id},NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{{LuminaUnits:2,Operating:400000}},Outfits:{outfit_nbt}}}" />\n  <IsometricCamera yaw="135" pitch="15" />\n</GameScene>'
        if '<a name="generated-automaton-model-start" />' not in text:
            heading = text.index('\n# '); after = text.index('\n\n',text.index('\n\n',heading)+2)
            text = text[:after]+'\n\n'+section('','automaton-model',model).strip()+text[after:]
        else: text = section(text,'automaton-model',model)
        entry = next((v for v in catalog.values() if v['profession']==job),None)
        if entry:
            text = section(text,'building-link',f'[Building preview and material costs: {entry["title"]}](../{entry["page"]}#building-materials)')
        page.write_text(text,encoding='utf-8')
    page = BOOK/'network/automatons.md'; text = page.read_text(encoding='utf-8')
    text = text.replace('<ItemImage id="automatons:automaton" scale="3" />',
        '<GameScene zoom="4" interactive={true}>\n  <Entity id="automatons:lumberton" rotationY="180" data="{Job:0,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000}}" />\n  <IsometricCamera yaw="135" pitch="15" />\n</GameScene>')
    page.write_text(text,encoding='utf-8')
    (BOOK/'assets/building-materials.json').write_text(json.dumps(catalog,indent=2)+'\n')
    print(f'Refreshed {len(catalog)} building previews and cost tables, {len(JOBS)} profession models and the unassigned model.')

if __name__ == '__main__': main()
