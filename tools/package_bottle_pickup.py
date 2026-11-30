"""Package the right-click bottle update without overwriting earlier releases."""
from pathlib import Path
import hashlib,json,shutil,zipfile
root=Path(__file__).resolve().parents[1]
release=Path('F:/Minecraft/Automatons/releases')
version='0.13.10'
read=lambda p:p.read_text(encoding='utf-8-sig',errors='replace')
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest().upper()
checks=read(root/'build/bottle-pickup-checks.log')
assert 'All 12 required tests passed' in checks and 'BUILD SUCCESSFUL' in checks
for name in ['resources','handbook']:
    assert 'PASS:' in read(root/f'build/bottle-pickup-{name}.log')
jar=root/'build/libs'/f'automatons-{version}.jar'
with zipfile.ZipFile(jar) as archive:
    assert archive.testzip() is None
    assert f'version="{version}"' in archive.read('META-INF/mods.toml').decode()
    assert 'dev/automatons/client/CollectorBottleInteraction.class' in archive.namelist()
pack=root/'resourcepacks/Automatons-Guide'
target=release/jar.name; zipped=release/f'Automatons-Guide-{version}.zip'
assert not target.exists() and not zipped.exists(), 'Preserve released versions'
shutil.copy2(jar,target)
with zipfile.ZipFile(zipped,'x',zipfile.ZIP_DEFLATED) as archive:
    for p in sorted(pack.rglob('*')):
        if p.is_file(): archive.write(p,p.relative_to(pack).as_posix())
shutil.copytree(pack,release/version/'resourcepacks/Automatons-Guide')
for source,destination in [('tools/install_test_instance.ps1',f'Install-Rackworks-Tester-{version}.ps1'),('tools/install_handbook_pack.py',f'install_handbook_pack-{version}.py'),('docs/0.13.10-BOTTLE-PICKUP.md','0.13.10-BOTTLE-PICKUP.md')]:
    shutil.copy2(root/source,release/destination)
evidence=release.parent/'verification'/version;evidence.mkdir(parents=True,exist_ok=True)
for name in ['checks','resources','handbook']:
    shutil.copy2(root/f'build/bottle-pickup-{name}.log',evidence/f'bottle-pickup-{name}.log')
manifest=dict(version=version,jar=str(target),sha256=sha(target),handbook=str(zipped),handbook_sha256=sha(zipped),installation_status='built',evidence=str(evidence),checks=['Compilation/JAR build','12 bottle/tank GameTests, including right-click retrieval, occupied hand, full inventory, repeat pickup and tank-on-Collector wrench packing','Resource and handbook validation'],not_tested=['Manual mouse-input playthrough of new floating-bottle click handling','Extended multiplayer and all third-party input/protection mods'])
(release/f'{version}-manifest.json').write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8')
print(json.dumps(manifest,indent=2))
