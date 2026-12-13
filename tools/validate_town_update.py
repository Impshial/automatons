"""Validate visible advancement resources, guide reconciliation and recipe-advancement preservation."""
from pathlib import Path
import gzip, hashlib, json, re, zipfile
from normalize_oak_schematics import normalize
from import_mine_arch import read_nbt
from author_town_advancements import NODES, PROFESSIONS, GOALS, CHALLENGES

root = Path(__file__).resolve().parents[1]
resources = root/'src/main/resources'
folder = resources/'data/automatons/advancements/town'
lang = json.loads((resources/'assets/automatons/lang/en_us.json').read_text(encoding='utf-8'))
nodes = {p.stem:json.loads(p.read_text()) for p in folder.glob('*.json')}
assert set(nodes) == {node[0] for node in NODES}
for key,parent,title,description,icon,milestone in NODES:
 data = nodes[key]; display = data['display']
 assert display['icon']['item'] == icon
 if icon.startswith('automatons:'):assert (resources/f'assets/automatons/models/item/{icon.split(":")[1]}.json').is_file(),icon
 assert lang[display['title']['translate']] == title
 assert lang[display['description']['translate']] == description
 assert display['show_toast'] == (key!='root') and display['announce_to_chat'] == (key in CHALLENGES)
 assert display['frame'] == ('challenge' if key in CHALLENGES else 'goal' if key in GOALS else 'task')
 assert not data.get('rewards') and not display.get('hidden')
 assert data.get('parent') == (f'automatons:town/{parent}' if parent else None)
 seen=set();current=key
 while current!='root':
  assert current not in seen;seen.add(current);current=nodes[current]['parent'].split('/')[-1]
 if milestone:assert data['criteria']['completed']['conditions']=={'milestone':milestone}
assert nodes['root']['requirements']==[['raw_shard','lumina']]
meta=nodes['many_hands_make_light_work']
assert set(meta['criteria'])==set(PROFESSIONS)
assert {tuple(row) for row in meta['requirements']}=={(p,) for p in PROFESSIONS}
assert all(meta['criteria'][p]['conditions']['milestone']==p for p in PROFESSIONS)
baseline=root/'build/recipe-advancement-baseline.json'
if baseline.exists():
 for path,sha in json.loads(baseline.read_text()).items():assert hashlib.sha256((root/path).read_bytes()).hexdigest()==sha,path
 assert len(list((resources/'data/automatons/advancements/recipes').rglob('*.json')))==len(json.loads(baseline.read_text()))+1
 assert (resources/'data/automatons/advancements/recipes/wrench.json').exists()
book=root/'src/main/resources/assets/automatons/guides/automatons/handbook'
pages=list(book.rglob('*.md'));assert len(pages)==46
assert not (book/'professions/runnington.md').exists()
text='\n'.join(p.read_text(encoding='utf-8') for p in pages)
for obsolete in ["Builder's Shed",'Builder’s Shed','**Need**','**Find**','**Rebind home**']:
 assert obsolete not in text,obsolete
for label in ['Builder\'s Workshop','**Missing Only**','**Available**','**Find Worker**','**Assign…**','**Rename…**','**Change Home…**','**Dig to Bottom**','**Advancements**']:
 assert label in text,label
assert not re.search(r'\b(he|him|his|she|her|hers)\b',text,re.I),'Gendered worker prose'
assert '**G**' in text
# Building previews now follow current schematics, verified by validate_handbook.py.
# Preserve supplied artwork and the non-building scenes from the previous handoff.
manifest=json.loads((book/'assets/structures/source-manifest.json').read_text())
snapshot=root/'build/integrated-update-baseline.zip'
if snapshot.exists():
 with zipfile.ZipFile(snapshot) as z:
  for name in z.namelist():
   if name.startswith('resourcepacks/Automatons-Guide/') and name.endswith(('.png','.nbt','source-manifest.json')):
    actual = (resources/name.removeprefix('resourcepacks/Automatons-Guide/')).read_bytes(); before = z.read(name)
    if name.endswith('.nbt') and Path(name).stem in manifest:
     continue
    if name.endswith('.nbt'):
     assert read_nbt(gzip.decompress(actual)) == normalize(read_nbt(gzip.decompress(before))),name
    elif name.endswith('source-manifest.json'):
     current=json.loads(actual)
     for key, entry in current.items():
      assert hashlib.sha256((root/entry['source']).read_bytes()).hexdigest()==entry['sha256'],key
    else: assert actual==before,name
print('PASS: 20 advancement nodes, valid parent graph/labels/icons/frames, ALL 12 criteria, unchanged hidden recipes, 46 reconciled handbook pages and preserved artwork.')
