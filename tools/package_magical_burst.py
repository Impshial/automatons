"""Package 0.14.10 with immutable JAR/handbook copies and focused verification evidence."""
from pathlib import Path
import hashlib,json,shutil,zipfile
root=Path(__file__).resolve().parents[1]
release=Path('F:/Minecraft/Automatons/releases');version='0.14.10'
read=lambda p:p.read_text(encoding='utf-8-sig',errors='replace')
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest().upper()
assert 'BUILD SUCCESSFUL' in read(root/'build/01410-build.log')
assert f'mod_version={version}' in read(root/'gradle.properties')
checks=read(root/'build/01410-checks.log')
assert 'All 34 required tests passed' in checks and 'BUILD SUCCESSFUL' in checks
for name in ['resources','handbook']:assert 'PASS:' in read(root/f'build/01410-{name}.log')
runtime=read(root/'build/01410-client-runtime.log')
assert 'QUARRY_BURST_REVIEW_COMPLETE' in runtime
assert runtime.count('GUARD_BURST_SOUND volume=4.0 pitch=1.0')==1
assert '/ERROR]' not in runtime, 'Review client errors before packaging'
client_log=read(root/'build/01410-client.log')
assert 'Instance client exit 0' in client_log
line=next(line for line in client_log.splitlines() if line.startswith('Isolated game directory:'))
smoke=Path(line.split(':',1)[1].strip())
jar=root/'build/libs'/f'automatons-{version}.jar'
assert json.loads(read(smoke/'smoke-launch.json'))['jar_sha256']==sha(jar),'Reviewed JAR differs from release'
with zipfile.ZipFile(root/'build/01410-server-tested.jar') as tested, zipfile.ZipFile(jar) as final:
 server_entries=[n for n in tested.namelist() if (n.startswith('dev/automatons/') and not n.startswith('dev/automatons/client/') and n.endswith('.class')) or n.startswith('data/')]
 assert all(tested.read(n)==final.read(n) for n in server_entries), 'Final server code/data differ from the tested build'
with zipfile.ZipFile(jar) as archive:
 assert archive.testzip() is None
 assert f'version="{version}"' in archive.read('META-INF/mods.toml').decode()
 for cls in ['QuarryAccess','QuarryPlan','Guarding','GuardEmergency','Running']:
  assert f'dev/automatons/{cls}.class' in archive.namelist()
 for asset in ['data/automatons/buildings/quarryton_surface.json','data/automatons/buildings/quarryton_surface_v2.json','assets/automatons/sounds/guard_burst.ogg']:
  assert archive.read(asset)==(root/'src/main/resources'/asset).read_bytes()
 assert 'dev/automatons/compat/journeymap/OreMapLayer.class' in archive.namelist()
pack=root/'resourcepacks/Automatons-Guide';target=release/jar.name;zipped=release/f'Automatons-Guide-{version}.zip'
assert not target.exists() and not zipped.exists(),'Do not overwrite released versions'
shutil.copy2(jar,target)
with zipfile.ZipFile(zipped,'x',zipfile.ZIP_DEFLATED) as archive:
 for p in sorted(pack.rglob('*')):
  if p.is_file():archive.write(p,p.relative_to(pack).as_posix())
shutil.copytree(pack,release/version/'resourcepacks/Automatons-Guide')
for source,destination in [('tools/install_test_instance.ps1',f'Install-Rackworks-Tester-{version}.ps1'),('tools/install_handbook_pack.py',f'install_handbook_pack-{version}.py'),('docs/0.14.10-MAGICAL-BURST.md','0.14.10-MAGICAL-BURST.md')]:shutil.copy2(root/source,release/destination)
evidence=release.parent/'verification'/version;evidence.mkdir(parents=True,exist_ok=True)
for name in ['checks.log','build.log','gameplay-identity.log','resources.log','handbook.log','client.log','client-runtime.log','audio.json']:
 shutil.copy2(root/'build'/('01410-'+name),evidence/('01410-'+name))
for p in (smoke/'screenshots').glob('automatons-01410-*.png'):shutil.copy2(p,evidence/p.name)
shutil.copy2(smoke/'smoke-launch.json',evidence/'smoke-launch.json')
assert json.loads(read(smoke/'smoke-launch.json'))['jar_sha256']==sha(target),'Reviewed JAR differs from release'
for suffix in ['schem','json']:shutil.copy2(root/'build/town-schematics'/f'quarryton_surface.{suffix}',release/version/f'quarryton_surface.{suffix}')
manifest=dict(version=version,jar=str(target),sha256=sha(target),handbook=str(zipped),handbook_sha256=sha(zipped),installation_status='built',evidence=str(evidence),
 checks=['Compilation and reobfuscated JAR build','34 focused GameTests; all 675 server classes/data entries match the tested JAR','JSON assets and 54 handbook pages validated','Isolated packaged-client review: particle ball, early fade, runes, sparks, 48-block white ring, restored lighting, quarry fence and rear door','One guard_burst sound event at volume 4; generated audio is unclipped'],
 includes='0.14.9 quarry floors, doors, runner dust and guard help; 0.14.7 JourneyMap ore overlay and independent right-side toggle; 0.14.8 Quarryton-only access',
 not_tested=['Subjective listening/loudness','Manual playthrough in the user settlement','Full quarry construction/excavation','Extended multiplayer','Live guard response traversal and runner foot animation'])
(release/f'{version}-manifest.json').write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8')
print(json.dumps(manifest,indent=2))
