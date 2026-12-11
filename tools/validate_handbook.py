"""Validate guide-root navigation, relative links, IDs, scenes and authoritative artwork."""
from pathlib import Path
import argparse, gzip, hashlib, json, re
from import_mine_arch import read_nbt

root=Path(__file__).resolve().parents[1]
res=root/'src/main/resources'
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument('--pack', type=Path, default=root/'resourcepacks/Automatons-Guide')
parser.add_argument('--baseline', action='store_true', help='Check the original release content counts too')
args=parser.parse_args()
pack=args.pack.resolve()
assert json.loads((pack/'pack.mcmeta').read_text(encoding='utf-8'))['pack']['pack_format']==15
book=pack/'assets/automatons/guides/automatons/handbook'
pages={p.relative_to(book).as_posix():p for p in book.rglob('*.md')}
assert 'index.md' in pages, 'Missing handbook start page'
parents={};indexed={};recipes=set();structures=set()
for name,p in pages.items():
    text=p.read_text(encoding='utf-8')
    assert text.startswith('---\n'),name
    front=text.split('---',2)[1]
    parent=re.search(r'parent: "([^"]+)"',front)
    if parent:
        parents[name]=parent[1];assert parent[1] in pages,(name,parent[1])
    assert re.search(r'position: \d+',front),name
    for item in re.findall(r'^  - "(automatons:[^"]+)"',front,re.M):
        assert item not in indexed,(item,name,indexed.get(item));indexed[item]=name
        assert (res/f'assets/automatons/models/item/{item.split(":")[1]}.json').exists(),item
    for target in re.findall(r'\]\(([^)]+)\)',text):
        assert not target.startswith(('http:','https:')),(name,'offline guide external link',target)
        path,_,anchor=target.partition('#');dest=(p.parent/path).resolve() if path else p
        assert dest.is_file(),(name,target)
        if anchor: assert f'<a name="{anchor}" />' in dest.read_text(encoding='utf-8'),(name,target)
    for item in re.findall(r'<(?:ItemImage|ItemLink|RecipeFor|RecipesFor)\s+id="automatons:([^"]+)"',text):
        assert (res/f'assets/automatons/models/item/{item}.json').exists(),(name,item)
    for recipe in re.findall(r'<Recipe\s+id="automatons:([^"]+)"',text):
        assert (res/f'data/automatons/recipes/{recipe}.json').exists(),(name,recipe);recipes.add(recipe)
    for source in re.findall(r'<ImportStructure\s+src="([^"]+)"',text):
        asset=(p.parent/source).resolve();assert asset.is_file(),(name,source)
        structure=read_nbt(gzip.decompress(asset.read_bytes()))
        assert structure['DataVersion']==3465 and structure['blocks'] and not structure['entities'],source
        structures.add(asset)
# GuideME ItemLink needs an associated page, not just a registered model.
for name,p in pages.items():
    for item in re.findall(r'<ItemLink\s+id="(automatons:[^"]+)"',p.read_text(encoding='utf-8')):
        assert item in indexed,(name,'ItemLink has no associated handbook page',item)
for name in parents:
    seen=set();at=name
    while at in parents:
        assert at not in seen,('navigation cycle',at);seen.add(at);at=parents[at]
ore_art=json.loads((root/'reference/current-run/ore-emissive-pixels.json').read_text())
for name in ['lumite_ore_stone_texture','lumite_ore_deepslate_texture']:
    entry=ore_art[name]
    source=root/entry.get('source',f'reference/current-run/{name}.png')
    target=res/f'assets/automatons/textures/block/{name}.png'
    assert source.read_bytes()==target.read_bytes(),('Ore differs from authoritative artwork',name)
    assert hashlib.sha256(target.read_bytes()).hexdigest()==entry['sha256'],name
manifest=json.loads((book/'assets/structures/source-manifest.json').read_text())
for name,entry in manifest.items():
    source=root/entry['source']
    if name=='lumber' and hashlib.sha256(source.read_bytes()).hexdigest()!=entry['sha256']:
        # The supplied handoff deliberately retains, but no longer embeds, the old open yard.
        # Verify its exact versioned source instead of pretending it describes the new enclosure.
        source=source.with_name('lumber_v1.json')
        assert (book/'assets/structures/lumber.nbt').resolve() not in structures, 'Outdated Lumber Yard preview is embedded'
    assert hashlib.sha256(source.read_bytes()).hexdigest()==entry['sha256'],(name,source)
    blueprint=json.loads(source.read_text(encoding='utf-8'))
    scene=read_nbt(gzip.decompress((book/f'assets/structures/{name}.nbt').read_bytes()))
    def state_key(state):
        name,_,props=state.partition('[')
        return name, tuple(sorted(p.split('=',1) for p in props.rstrip(']').split(','))) if props else ()
    expected={tuple(b[k] for k in ('x','y','z')):state_key(b['state']) for b in blueprint['blocks']}
    expected[tuple(blueprint['anchor'])]=('automatons:pedestal' if name=='pedestal_hall' else 'automatons:totem',())
    actual={tuple(b['pos']):(scene['palette'][b['state']]['Name'],tuple(sorted([k,v] for k,v in scene['palette'][b['state']].get('Properties',{}).items()))) for b in scene['blocks']}
    assert expected==actual,(name,'Preview differs from current schematic')
    assert entry['framesRenderedByPage']==blueprint.get('frames',[])
    assert entry['armorStandsRenderedByPage']==blueprint.get('armor_stands',[])
catalog=json.loads((book/'assets/building-materials.json').read_text())
assert set(catalog)==set(manifest) and len(catalog)==15
for name,entry in catalog.items():
    text=pages[entry['page']].read_text(encoding='utf-8')
    rows=dict((item,int(amount.replace(',',''))) for item,amount in re.findall(r'\| <ItemLink id="([^"]+)" /> \| ([\d,]+) \|',text))
    assert rows==entry['materials'],(name,'Material table mismatch')
    assert entry['sha256']==manifest[name]['sha256']
    assert text.count(f'<ImportStructure src="../assets/structures/{name}.nbt"')==1
    assert text.count('<Entity id="minecraft:item_frame"')==len(manifest[name]['framesRenderedByPage'])
    assert text.count('<Entity id="minecraft:armor_stand"')==len(manifest[name]['armorStandsRenderedByPage'])
jobs=['lumberton','minington','runnerton','buildington','farmington','operatorton','hunterton','crafterton','fisherton','rancherton','quarryton','luminariton','guardington','landscaper','healerton']
for job_id,job in enumerate(jobs,1):
    text=pages[f'professions/{job}.md'].read_text(encoding='utf-8')
    assert f'Job:{job_id},' in text and text.count('<a name="generated-automaton-model-start" />')==1,job
    assert f'<Entity id="automatons:{"guardington" if job_id==13 else "lumberton"}"' in text,job
if args.baseline:
    assert len(pages)==30 and len(recipes)==19 and len(indexed)==24 and len(structures)==7,(len(pages),len(recipes),len(indexed),len(structures))
else:
    for name in ['armored_head', 'armored_torso', 'armored_arm', 'armored_leg', 'dead_plant', 'dead_crop', 'gravestone']:
        assert f'automatons:{name}' in indexed, ('Missing expansion item association', name)
    assert 'guardington' in recipes, 'Missing live armored assembly recipe'
print(f'PASS: {len(pages)} pages; {len(recipes)} live recipes; {len(indexed)} unique item associations; {len(structures)} valid vanilla structures; all links/anchors/navigation and authoritative PNG bytes.')
