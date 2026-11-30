"""Package 0.14.12 from verified build, resource checks, and actual client review evidence."""
import argparse
import hashlib
import json
import shutil
import zipfile
from pathlib import Path

parser=argparse.ArgumentParser()
for name in ['host','observer','reload']:parser.add_argument('--'+name,required=True,type=Path)
args=parser.parse_args()
root=Path(__file__).resolve().parents[1]; version='0.14.12'
release=Path('F:/Minecraft/Automatons/releases'); evidence=release.parent/'verification'/version
read=lambda p:p.read_text(encoding='utf-8-sig',errors='replace')
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest().upper()
checks=read(root/'build/01412-checks-final.log')
assert 'All 62 required tests passed' in checks and 'BUILD SUCCESSFUL' in checks
assert 'BUILD SUCCESSFUL' in read(root/'build/01412-final-package-build.log')
for name in ['resources','outfit-assets','handbook','package']:assert 'PASS:' in read(root/f'build/01412-{name}.log')
for name in ['host','observer','reload']:
    directory=getattr(args,name).resolve()
    assert directory.is_relative_to(root/'build/packaged-smoke')
    log=read(directory/'instance-smoke.log');assert 'OUTFIT_REVIEW_COMPLETE' in log,(name,'Incomplete review')
    assert 'OUTFIT_REVIEW_FAILED' not in log and 'OUTFIT_OBSERVER_FAILED' not in log
    if name=='host':assert 'OUTFIT_TWO_CLIENTS_LATE_JOIN_AND_JOB_CHANGE_PASS' in log
    if name=='observer':assert all('OUTFIT_OBSERVER_PASS '+phase in log for phase in ['initial','changed','restored'])
    if name=='reload':assert all(marker in log for marker in ['OUTFIT_WORLD_RESTART_PASS','OUTFIT_ACTUAL_CHUNK_UNLOAD_PASS','OUTFIT_ACTUAL_CHUNK_RELOAD_PASS'])
jar=root/f'build/libs/automatons-{version}.jar'
assert all(sha(getattr(args,name)/'mods'/jar.name)==sha(jar) for name in ['host','observer','reload']), 'Reviewed JAR differs'
tested=root/'build/packaged-smoke/20261129-024925/mods'/jar.name
with zipfile.ZipFile(tested) as a,zipfile.ZipFile(jar) as b:
    changed=[n for n in a.namelist() if not n.endswith('/') and a.read(n)!=b.read(n)]
    assert set(changed)<={'META-INF/MANIFEST.MF','dev/automatons/client/OutfitReview.class','dev/automatons/client/OutfitReview$Sheet.class'},changed
    assert b.testzip() is None
target=release/jar.name; guide=release/f'Automatons-Guide-{version}.zip'
assert not target.exists() and not guide.exists(),'Use a new release version'
pack=root/'resourcepacks/Automatons-Guide'
shutil.copy2(jar,target)
with zipfile.ZipFile(guide,'x',zipfile.ZIP_DEFLATED) as archive:
    for file in sorted(pack.rglob('*')):
        if file.is_file():archive.write(file,file.relative_to(pack).as_posix())
shutil.copytree(pack,release/version/'resourcepacks/Automatons-Guide')
for source,destination in [('tools/install_test_instance.ps1',f'Install-Rackworks-Tester-{version}.ps1'),('tools/install_handbook_pack.py',f'install_handbook_pack-{version}.py'),('docs/0.14.12-OUTFITS.md','0.14.12-OUTFITS.md')]:shutil.copy2(root/source,release/destination)
evidence.mkdir(parents=True,exist_ok=True)
for suffix in ['checks-final','checks-b','final-package-build','resources','outfit-assets','handbook','package']:
    shutil.copy2(root/f'build/01412-{suffix}.log',evidence/f'01412-{suffix}.log')
for name in ['host','observer','reload']:
    directory=getattr(args,name); dest=evidence/name;dest.mkdir()
    for file in directory.iterdir():
        if file.name in ['instance-smoke.log','smoke-launch.json','outfit-expectations.json'] or file.name.endswith('.pass'):shutil.copy2(file,dest/file.name)
    if (directory/'screenshots').exists():shutil.copytree(directory/'screenshots',dest/'screenshots')
manifest=dict(version=version,jar=str(target),sha256=sha(target),handbook=str(guide),handbook_sha256=sha(guide),evidence=str(evidence),installation_status='built',
    checks=['62 focused GameTests passed','297 JSON assets, 67 textures, 53 garment groups, 54 handbook pages','Actual two-client LAN late join and job changes','Existing lab save load, legacy-format migration, full restart and actual chunk unload/reload'],
    limitations=['17 failures remain in the older worksite suite (59 tests), detailed in the release report','No extended public/dedicated-server playthrough'],
    unchanged_since_tests_except=changed)
(release/f'{version}-manifest.json').write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8')
print(json.dumps(manifest,indent=2))
