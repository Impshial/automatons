"""Package the shared quarry access restriction without replacing earlier releases."""
from pathlib import Path
import hashlib, json, shutil, zipfile

root = Path(__file__).resolve().parents[1]
release = Path('F:/Minecraft/Automatons/releases')
version = '0.14.8'
read = lambda path: path.read_text(encoding='utf-8-sig', errors='replace')
sha = lambda path: hashlib.sha256(path.read_bytes()).hexdigest().upper()
assert f'mod_version={version}' in read(root/'gradle.properties')
checks = read(root/'build/0148-checks.log')
assert 'All 25 required tests passed' in checks and 'BUILD SUCCESSFUL' in checks
for name in ['resources', 'handbook']:
    assert 'PASS:' in read(root/f'build/0148-{name}.log')
jar = root/'build/libs'/f'automatons-{version}.jar'
with zipfile.ZipFile(jar) as archive:
    assert archive.testzip() is None
    assert f'version="{version}"' in archive.read('META-INF/mods.toml').decode()
    for cls in ['QuarryAccess', 'LumbertonNavigation', 'QuarryPlan', 'TownPaths', 'OreRegenMap']:
        assert f'dev/automatons/{cls}.class' in archive.namelist()
    assert 'dev/automatons/compat/journeymap/OreMapLayer.class' in archive.namelist()
    assert not any(n.startswith('journeymap/') for n in archive.namelist())

pack = root/'resourcepacks/Automatons-Guide'
target = release/jar.name
zipped = release/f'Automatons-Guide-{version}.zip'
assert not target.exists() and not zipped.exists(), 'Preserve released versions'
shutil.copy2(jar, target)
with zipfile.ZipFile(zipped, 'x', zipfile.ZIP_DEFLATED) as archive:
    for path in sorted(pack.rglob('*')):
        if path.is_file(): archive.write(path, path.relative_to(pack).as_posix())
with zipfile.ZipFile(zipped) as archive:
    assert archive.testzip() is None
    assert b'Only Quarrytons' in archive.read('assets/automatons/guides/automatons/handbook/professions/quarryton.md')
shutil.copytree(pack, release/version/'resourcepacks/Automatons-Guide')
for source, destination in [
    ('tools/install_test_instance.ps1', f'Install-Rackworks-Tester-{version}.ps1'),
    ('tools/install_handbook_pack.py', f'install_handbook_pack-{version}.py'),
    ('docs/0.14.8-QUARRY-ACCESS.md', '0.14.8-QUARRY-ACCESS.md')]:
    shutil.copy2(root/source, release/destination)
evidence = release.parent/'verification'/version
evidence.mkdir(parents=True, exist_ok=True)
for name in ['checks', 'resources', 'handbook']:
    shutil.copy2(root/f'build/0148-{name}.log', evidence/f'0148-{name}.log')
manifest = dict(version=version, jar=str(target), sha256=sha(target), handbook=str(zipped),
    handbook_sha256=sha(zipped), installation_status='built', evidence=str(evidence),
    checks=['Compilation and reobfuscated JAR build', '25 focused quarry access, recovery, void and movement GameTests',
            '291 JSON resources and 54 handbook pages validated'],
    includes='0.14.7 JourneyMap Ore Regen coverage and independent right-side toggle',
    not_tested=['Manual playthrough in the user settlement', 'Visual movement in the packaged client',
                'Full quarry construction/excavation', 'Extended multiplayer'])
(release/f'{version}-manifest.json').write_text(json.dumps(manifest, indent=2)+'\n', encoding='utf-8')
print(json.dumps(manifest, indent=2))
