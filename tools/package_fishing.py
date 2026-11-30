"""Package the focused Fisherton update without overwriting earlier releases."""
from pathlib import Path
import hashlib, json, shutil, zipfile

root = Path(__file__).resolve().parents[1]
version = '0.13.8'
release = Path('F:/Minecraft/Automatons/releases')
logs = ['fishing-checks.log', 'fishing-handbook.log', 'fishing-resources.log', 'fishing-handbook-syntax.log']
read_log = lambda name: (root/'build'/name).read_text(encoding='utf-8-sig', errors='replace')
assert f'mod_version={version}' in (root/'gradle.properties').read_text()
assert 'BUILD SUCCESSFUL' in read_log(logs[0]) and 'All 5 required tests passed' in read_log(logs[0])
for name in logs[1:]: assert 'PASS:' in read_log(name), name
sha = lambda path: hashlib.sha256(path.read_bytes()).hexdigest().upper()
jar = root/'build/libs'/f'automatons-{version}.jar'
with zipfile.ZipFile(jar) as archive:
    assert archive.testzip() is None
    assert f'version="{version}"' in archive.read('META-INF/mods.toml').decode()
    for name in ['automaton_arm', 'automaton_leg']:
        recipe = json.loads(archive.read(f'data/automatons/recipes/{name}.json'))
        assert recipe['result']['count'] == 2 and all(row[1] == ' ' for row in recipe['pattern'])

target = release/jar.name
pack_zip = release/f'Automatons-Guide-{version}.zip'
assert not target.exists() and not pack_zip.exists(), 'Do not overwrite a released version'
shutil.copy2(jar, target)
pack = root/'resourcepacks/Automatons-Guide'
with zipfile.ZipFile(pack_zip, 'x', zipfile.ZIP_DEFLATED) as archive:
    for file in sorted(pack.rglob('*')):
        if file.is_file(): archive.write(file, file.relative_to(pack).as_posix())
with zipfile.ZipFile(pack_zip) as archive: assert archive.testzip() is None
shutil.copytree(pack, release/version/'resourcepacks/Automatons-Guide')
for source, destination in [
    ('tools/install_test_instance.ps1', f'Install-Rackworks-Tester-{version}.ps1'),
    ('tools/install_handbook_pack.py', f'install_handbook_pack-{version}.py'),
    ('docs/0.13.8-FISHERTON.md', '0.13.8-FISHERTON.md')]:
    shutil.copy2(root/source, release/destination)

evidence = release.parent/'verification'/version
evidence.mkdir(parents=True, exist_ok=True)
for name in logs: shutil.copy2(root/'build'/name, evidence/name)
manifest = dict(version=version, jar=str(target), sha256=sha(target), handbook=str(pack_zip),
    handbook_sha256=sha(pack_zip), installation_status='built', evidence=str(evidence),
    includes_previous_release='0.13.7',
    checks=['Compilation and JAR build', '5 focused fishing GameTests', 'Resource validation',
            'Handbook validation', 'GuideME parsed all 46 pages'],
    not_tested=['Visual observation of head tracking in the live client',
                'Extended multiplayer fishing sessions',
                'Previously reported tree recovery in the live player world'])
(release/f'{version}-manifest.json').write_text(json.dumps(manifest, indent=2)+'\n')
print(json.dumps(manifest, indent=2))
