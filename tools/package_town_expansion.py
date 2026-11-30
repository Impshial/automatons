"""Package the town update and its evidence; retain every prior release."""
from pathlib import Path
import hashlib,json,shutil,zipfile
root=Path(__file__).resolve().parents[1]
release=Path('F:/Minecraft/Automatons/releases')
version='0.14.0'
read=lambda p:p.read_text(encoding='utf-8-sig',errors='replace')
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest().upper()
checks=read(root/'build/town-014-checks.log')
assert 'All 18 required tests passed' in checks and 'BUILD SUCCESSFUL' in checks
movement=read(root/'build/town-014-movement.log')
assert 'All 3 required tests passed' in movement and 'BUILD SUCCESSFUL' in movement
for name in ['resources','handbook']:
    assert 'PASS:' in read(root/f'build/town-014-{name}.log')
assert 'TOWN_VISUAL_REVIEW_COMPLETE' in read(root/'build/town-014-visual.log')
assert 'HANDBOOK_CATALOG_REVIEW_COMPLETE' in read(root/'build/town-014-catalog.log')
jar=root/'build/libs'/f'automatons-{version}.jar'
with zipfile.ZipFile(jar) as archive:
    assert archive.testzip() is None
    assert f'version="{version}"' in archive.read('META-INF/mods.toml').decode()
    for cls in ['TownPaths','PathPlanner','Landscaping','LuminaCampfire','Ashwisp','GuardEmergency']:
        assert f'dev/automatons/{cls}.class' in archive.namelist()
pack=root/'resourcepacks/Automatons-Guide'
target=release/jar.name;zipped=release/f'Automatons-Guide-{version}.zip'
assert not target.exists() and not zipped.exists(),'Preserve released versions'
shutil.copy2(jar,target)
with zipfile.ZipFile(zipped,'x',zipfile.ZIP_DEFLATED) as archive:
    for p in sorted(pack.rglob('*')):
        if p.is_file():archive.write(p,p.relative_to(pack).as_posix())
shutil.copytree(pack,release/version/'resourcepacks/Automatons-Guide')
for source,destination in [('tools/install_test_instance.ps1',f'Install-Rackworks-Tester-{version}.ps1'),('tools/install_handbook_pack.py',f'install_handbook_pack-{version}.py'),('docs/0.14.0-TOWN-EXPANSION.md','0.14.0-TOWN-EXPANSION.md')]:
    shutil.copy2(root/source,release/destination)
evidence=release.parent/'verification'/version;evidence.mkdir(parents=True,exist_ok=True)
for name in ['checks','movement','resources','handbook','visual','catalog']:
    shutil.copy2(root/f'build/town-014-{name}.log',evidence/f'town-014-{name}.log')
for smoke in ['20261030-023113','20261030-023511']:
    folder=root/'build/packaged-smoke'/smoke
    if (folder/'screenshots').exists():shutil.copytree(folder/'screenshots',evidence/smoke/'screenshots')
    if (folder/'smoke-launch.json').exists():
        (evidence/smoke).mkdir(parents=True,exist_ok=True)
        shutil.copy2(folder/'smoke-launch.json',evidence/smoke/'smoke-launch.json')
manifest=dict(version=version,jar=str(target),sha256=sha(target),handbook=str(zipped),handbook_sha256=sha(zipped),installation_status='built',evidence=str(evidence),checks=['Compilation/JAR build','18 town GameTests','3 existing navigation regression GameTests','Resource/mesh/handbook validation','Isolated client: new blocks, models, Ashwisp and Guard burst rendered','GuideMe runtime catalog review: pages, materials, models and scenes'],not_tested=['Subjective audio/listening; manual infusion runes','Actual Guard traversal of a constructed bridge','Extended survival settlement/tree-help/repair cycle and multiplayer','Every terrain/work-area overlap and protection integration','Natural Nether spawn frequency','User current world playthrough'])
(release/f'{version}-manifest.json').write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8')
print(json.dumps(manifest,indent=2))
