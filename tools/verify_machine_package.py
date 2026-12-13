from pathlib import Path
import zipfile,json,re
root=Path(__file__).resolve().parents[1]
version=re.search(r'(?m)^mod_version=(.+)$',(root/'gradle.properties').read_text()).group(1).strip()
jar=root/f'build/libs/automatons-{version}.jar'
with zipfile.ZipFile(jar) as z:
    names=set(z.namelist())
    assert 'dev/automatons/Machine.class' in names and 'dev/automatons/client/ProgramEditor.class' in names
    resources=root/'src/main/resources'
    guide='assets/automatons/guides/automatons/handbook/'
    expected={p.relative_to(resources).as_posix() for p in (resources/guide).rglob('*') if p.is_file()}
    assert guide+'index.md' in expected and {n for n in names if n.startswith(guide) and not n.endswith('/')} == expected
    for name in expected:
        assert z.read(name)==(resources/name).read_bytes(),name
    assert not any(name.startswith('guideme/') for name in names), 'GuideME must remain a separate dependency'
    for item in ['recharger','lumina_lantern']+['polished_deepslate_'+kind for kind in ('axe','pickaxe','shovel','hoe','sword')]:
        assert 'data/automatons/recipes/'+item+'.json' in names
        assert 'assets/automatons/models/item/'+item+'.json' in names
    assert 'assets/automatons/textures/item/recharger.png' in names
    assert json.loads(z.read('assets/minecraft/atlases/blocks.json'))['sources']==[{'type':'automatons:village_materials'}]
    count=0
    for p in resources.rglob('*'):
        if p.is_file() and p.suffix in ['.png','.json','.nbt','.ogg']:
            rel=p.relative_to(resources).as_posix()
            if rel.startswith('assets/automatons/guides/'):continue
            assert z.read(rel)==p.read_bytes(),rel
            count+=1
    assert f'version="{version}"' in z.read('META-INF/mods.toml').decode().replace(' ','')
    for name in ['lumina_collector']:
        loot=json.loads(z.read(f'data/automatons/loot_tables/blocks/{name}.json'))
        assert any(op['source']=='MachineFuelThirds' for op in loot['pools'][0]['entries'][0]['functions'][0]['ops'])
    tank=json.loads(z.read('data/automatons/loot_tables/blocks/tank.json'))
    assert not tank['pools'][0]['entries'][0].get('functions'),'Ordinary Tank drops must be empty'
    for name in ['MachineItem','LuminaDrain','FluidSpill','Scooter','ScooterItem','WorkerModules','BridgePlan','RepairRequests','WorkerShutdown']:
        assert f'dev/automatons/{name}.class' in names
print(f'PASS: {version} JAR matches {count} authored assets/data/structures; portable/fluid classes present; complete embedded handbook verified; ordinary Tank loot empty.')
