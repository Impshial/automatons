"""Package the verified building catalog, paired recipes and timber recovery release."""
from pathlib import Path
import hashlib, json, re, shutil, zipfile

root = Path(__file__).resolve().parents[1]
version = '0.13.7'
release = Path('F:/Minecraft/Automatons/releases')
logs = ['catalog-timber-build.log', 'catalog-timber-tests.log', 'handbook-catalog-validation.log',
        'handbook-catalog-resources.log', 'handbook-catalog-syntax.log', 'handbook-catalog-visual.log',
        'catalog-handbook-installer.log']
read_log = lambda name: (root/'build'/name).read_text(encoding='utf-8-sig', errors='replace')
sha = lambda path: hashlib.sha256(path.read_bytes()).hexdigest().upper()
assert f'mod_version={version}' in (root/'gradle.properties').read_text()
assert 'BUILD SUCCESSFUL' in read_log(logs[0])
assert 'All 7 required tests passed' in read_log(logs[1]) and 'BUILD SUCCESSFUL' in read_log(logs[1])
for name in logs[2:5]: assert 'PASS:' in read_log(name), name
assert 'Ran 6 tests' in read_log(logs[6]) and 'OK' in read_log(logs[6])
review = Path(re.search(r'Isolated game directory: (.+)', read_log(logs[5]))[1].strip())
runtime = (review/'instance-smoke.log').read_text(encoding='utf-8', errors='replace')
assert 'HANDBOOK_CATALOG_REVIEW_COMPLETE' in runtime
assert 'HANDBOOK_CATALOG_VALID pages=46 buildings=11 workerModels=14 scenes=27 runtimeCosts=11' in runtime
assert 'HANDBOOK_CATALOG_REVIEW_FAILED' not in runtime and 'Failed to parse GuideME page automatons:' not in runtime
jar = root/'build/libs'/f'automatons-{version}.jar'
assert sha(jar) == json.loads((review/'smoke-launch.json').read_text())['jar_sha256']
pack = root/'resourcepacks/Automatons-Guide'
for file in pack.rglob('*'):
    if file.is_file(): assert file.read_bytes() == (review/'resourcepacks/Automatons-Guide'/file.relative_to(pack)).read_bytes()
with zipfile.ZipFile(jar) as archive:
    assert archive.testzip() is None
    for name in ['automaton_arm', 'automaton_leg']:
        recipe = json.loads(archive.read(f'data/automatons/recipes/{name}.json'))
        assert recipe['result']['count'] == 2 and all(row[1] == ' ' for row in recipe['pattern'])
target = release/jar.name
pack_zip = release/f'Automatons-Guide-{version}.zip'
assert not target.exists() and not pack_zip.exists(), 'Do not overwrite a released version'
shutil.copy2(jar, target)
with zipfile.ZipFile(pack_zip, 'x', zipfile.ZIP_DEFLATED) as archive:
    for file in sorted(pack.rglob('*')):
        if file.is_file(): archive.write(file, file.relative_to(pack).as_posix())
with zipfile.ZipFile(pack_zip) as archive: assert archive.testzip() is None
shutil.copytree(pack, release/version/'resourcepacks/Automatons-Guide')
for source, destination in [
    ('tools/install_test_instance.ps1', f'Install-Rackworks-Tester-{version}.ps1'),
    ('tools/install_handbook_pack.py', f'install_handbook_pack-{version}.py'),
    ('docs/0.13.7-CATALOG-AND-TIMBER.md', '0.13.7-CATALOG-AND-TIMBER.md')]:
    shutil.copy2(root/source, release/destination)
evidence = release.parent/'verification'/version
evidence.mkdir(parents=True, exist_ok=True)
for name in logs: shutil.copy2(root/'build'/name, evidence/name)
shutil.copy2(review/'instance-smoke.log', evidence/'client-runtime.log')
shutil.copy2(review/'smoke-launch.json', evidence/'client-launch.json')
(evidence/'screenshots').mkdir(exist_ok=True)
shots = list((review/'screenshots').glob('automatons-catalog-*.png'))
assert len(shots) == 39, len(shots)
for file in shots: shutil.copy2(file, evidence/'screenshots'/file.name)
manifest = dict(version=version, jar=str(target), sha256=sha(target), handbook=str(pack_zip),
    handbook_sha256=sha(pack_zip), installation_status='built', evidence=str(evidence),
    checks=['Compilation and JAR build', '7 focused GameTests', 'Resource and handbook validation',
            'GuideME parser: 46 pages', 'Client runtime: all 11 material tables match BuildingTemplate',
            'Client runtime: 27 interactive scenes and 14 correct worker models',
            '39 captured handbook views at GUI scales 2 and 3', '6 handbook installer regression tests',
            'Manual inspection of building previews, representative worker models and material tables'],
    not_tested=['Recovery of the specific tree in the live player world after installation',
                'Original down-up-down animation sequence reproduced end-to-end',
                'Manual dragging of every 3D scene and every possible window size',
                'Full gameplay or multiplayer regression suite'])
(release/f'{version}-manifest.json').write_text(json.dumps(manifest, indent=2)+'\n')
print(json.dumps(manifest, indent=2))
