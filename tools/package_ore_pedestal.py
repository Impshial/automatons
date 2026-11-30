"""Package verified ore glow and one-part pedestal slots, preserving earlier releases."""
from pathlib import Path
import hashlib,json,re,shutil,zipfile
root=Path(__file__).resolve().parents[1]
version='0.13.9'
release=Path('F:/Minecraft/Automatons/releases')
logs=['ore-pedestal-final-checks.log','ore-glow-resources.log','ore-pedestal-handbook.log','ore-pedestal-resources.log','ore-glow-visual.log']
read=lambda p:p.read_text(encoding='utf-8-sig',errors='replace')
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest().upper()
assert f'mod_version={version}' in read(root/'gradle.properties')
checks=read(root/'build'/logs[0]); assert 'BUILD SUCCESSFUL' in checks and 'All 34 required tests passed' in checks
for name in logs[1:4]: assert 'PASS:' in read(root/'build'/name)
review=Path(re.search(r'Isolated game directory: (.+)',read(root/'build'/logs[4]))[1].strip())
runtime=read(review/'instance-smoke.log')
assert all(x in runtime for x in ['ORE_GLOW_VISUAL_COMPLETE','ORE_GLOW_MODELS_VALID','ORE_GLOW_DARKNESS_VALID','TANK_BOTTLE_VISUAL_COMPLETE'])
assert 'ORE_GLOW_VISUAL_FAILED' not in runtime
jar=root/'build/libs'/f'automatons-{version}.jar'
assert sha(jar)==json.loads(read(review/'smoke-launch.json'))['jar_sha256']
with zipfile.ZipFile(jar) as archive:
    assert archive.testzip() is None
    tank_model=json.loads(archive.read('assets/automatons/models/block/tank.json'))
    assert len(tank_model['elements'])==12 and 'glass' not in tank_model['textures']
    assert f'version="{version}"' in archive.read('META-INF/mods.toml').decode()
    for kind in ['stone','deepslate']:
        name=f'lumite_ore_{kind}_texture'
        assert archive.read(f'assets/automatons/textures/block/{name}.png')==(root/f'art/lumite-0.9.0/{name}.png').read_bytes()
    for name in ['lumite_ore','deepslate_lumite_ore']:
        assert len(json.loads(archive.read(f'assets/automatons/models/block/{name}.json'))['elements'])==355
pack=root/'resourcepacks/Automatons-Guide'
for p in pack.rglob('*'):
    if p.is_file(): assert p.read_bytes()==(review/'resourcepacks/Automatons-Guide'/p.relative_to(pack)).read_bytes()
target=release/jar.name; zipped=release/f'Automatons-Guide-{version}.zip'
assert not target.exists() and not zipped.exists(),'Do not overwrite released versions'
shutil.copy2(jar,target)
with zipfile.ZipFile(zipped,'x',zipfile.ZIP_DEFLATED) as archive:
    for p in sorted(pack.rglob('*')):
        if p.is_file():archive.write(p,p.relative_to(pack).as_posix())
shutil.copytree(pack,release/version/'resourcepacks/Automatons-Guide')
for source,destination in [('tools/install_test_instance.ps1',f'Install-Rackworks-Tester-{version}.ps1'),('tools/install_handbook_pack.py',f'install_handbook_pack-{version}.py'),('docs/0.13.9-ORE-AND-PEDESTAL.md','0.13.9-ORE-AND-PEDESTAL.md')]:
    shutil.copy2(root/source,release/destination)
evidence=release.parent/'verification'/version;evidence.mkdir(parents=True,exist_ok=True)
for name in logs:shutil.copy2(root/'build'/name,evidence/name)
shutil.copy2(review/'instance-smoke.log',evidence/'client-runtime.log')
shots=list((review/'screenshots').glob('automatons-ore-glow-*.png'));assert len(shots)==2
tank_shots=list((review/'screenshots').glob('automatons-tank-*.png'));assert len(tank_shots)==2
for p in shots+tank_shots:shutil.copy2(p,evidence/p.name)
manifest=dict(version=version,jar=str(target),sha256=sha(target),handbook=str(zipped),handbook_sha256=sha(zipped),installation_status='built',evidence=str(evidence),checks=['Compilation and JAR build','34 focused pedestal, timber, navigation, storage, runner, collector and bottle/tank tests','59 emissive pixels on all faces of both ores','Original PNGs unchanged','Resource and handbook validation','Packaged client: baked light data and zero-light dark room','Dark and lit ore screenshots; cycling tank frame and empty/full floating bottles visually reviewed'],not_tested=['Third-party shaders and other resource-pack combinations','Extended multiplayer sessions','Upper-cut animation visuals and every modded tree species','Reported Lumberton in the user existing world','Exact one-third trip reduction during extended town operation'])
(release/f'{version}-manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')
print(json.dumps(manifest,indent=2))
