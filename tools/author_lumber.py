"""Enclose the approved Lumber Yard using its existing palette plus one oak door."""
import json
from pathlib import Path
from import_worksites import decode, enclose_lumber, export_schem, materials

ROOT = Path(__file__).resolve().parents[1]
REF = ROOT / 'reference/worksites'
DEST = ROOT / 'src/main/resources/data/automatons/buildings'
original = decode((REF / 'source/Automatons-Lumber-Yard.schem').read_bytes())
original['materials'] = materials(original)
original['changes'] = []
legacy = DEST / 'lumber_v1.json'
if not legacy.exists(): legacy.write_text(json.dumps(original, indent=2) + '\n', encoding='utf-8')
data = json.loads(json.dumps(original))
data['changes'] = [enclose_lumber(data)]
data['materials'] = materials(data)
raw = export_schem(data)
roundtrip = decode(raw)
assert roundtrip['blocks'] == data['blocks'] and roundtrip['frames'] == data['frames']
old = {(b['x'], b['y'], b['z']): b['state'] for b in original['blocks']}
added = set()
for cell in data['blocks']:
    pos = (cell['x'], cell['y'], cell['z'])
    if cell['state'] != old[pos]:
        assert old[pos] == 'minecraft:air', f'Existing fixture overwritten: {pos}'
        added.add(cell['state'].split('[')[0])
assert added == {'minecraft:oak_planks', 'minecraft:oak_door'}
for path in (DEST / 'lumber.json', REF / 'Automatons-Lumber-Yard-Manifest.json'):
    path.write_text(json.dumps(data, indent=2) + '\n', encoding='utf-8')
(REF / 'Automatons-Lumber-Yard.schem').write_bytes(raw)
print('Enclosed Lumber Yard; only oak planks and one oak door added. Sponge schematic round-trip matches runtime JSON.')
print(data['materials'])
