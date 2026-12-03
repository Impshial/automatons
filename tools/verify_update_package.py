"""Check the authored update assets against the actual distributable JAR."""
from pathlib import Path
import json
import runpy
import re
import zipfile

ROOT = Path(__file__).resolve().parents[1]
runpy.run_path(str(ROOT / 'tools/verify_machine_package.py'))
version = re.search(r'(?m)^mod_version=(.+)$', (ROOT / 'gradle.properties').read_text()).group(1).strip()
with zipfile.ZipFile(ROOT / f'build/libs/automatons-{version}.jar') as jar:
    assert jar.read('assets/automatons/textures/item/loader.png') == (
        ROOT / 'reference/update-0.17.0/assets/loader.png').read_bytes()
    recipe = json.loads(jar.read('data/automatons/recipes/loader.json'))
    assert recipe['pattern'] == ['EIE', 'ICI', 'EIE']
    assert recipe['key'] == {'E': {'item': 'minecraft:ender_pearl'},
                             'I': {'item': 'minecraft:iron_ingot'},
                             'C': {'item': 'automatons:magica_core'}}
    assert recipe['result'] == {'item': 'automatons:loader', 'count': 1}
    quarry = json.loads(jar.read('data/automatons/buildings/quarryton_surface.json'))
    gates = [b for b in quarry['blocks'] if b['state'].startswith('minecraft:oak_fence_gate')]
    assert len(gates) == 2 and all('facing=south' in b['state'] for b in gates)
    language = json.loads(jar.read('assets/automatons/lang/en_us.json'))
    assert language['message.automatons.elevator.activate'] == 'Press [%s] to activate elevator'
    assert not any('message.automatons.elevator.' + str(n) in language for n in range(1, 4))
print('PASS: approved Loader bytes and recipe, two authored gates, one elevator action prompt.')
