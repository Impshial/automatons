"""Package the verified range, selector and farmland discovery fixes."""
from pathlib import Path
import hashlib, json, shutil, zipfile

root = Path(__file__).resolve().parents[1]
version = '0.13.5'
release = Path('F:/Minecraft/Automatons/releases')
read_log = lambda name: (root/'build'/name).read_text(encoding='utf-8-sig', errors='replace')
assert f'mod_version={version}' in (root/'gradle.properties').read_text()
assert 'All 12 required tests passed' in read_log('range-settings-tests.log')
assert 'BUILD SUCCESSFUL' in read_log('range-settings-tests.log')
for name in ['range-settings-handbook.log', 'range-settings-resources.log']:
    assert 'PASS:' in read_log(name)
launch = read_log('range-settings-visual.log')
assert 'Instance client exit 0' in launch
visual = Path(next(line.split(': ', 1)[1] for line in launch.splitlines() if line.startswith('Isolated game directory: ')))
assert 'RANGE_SETTINGS_VISUAL_COMPLETE' in (visual/'instance-smoke.log').read_text(encoding='utf-8')
sha = lambda path: hashlib.sha256(path.read_bytes()).hexdigest().upper()
jar = root/'build/libs'/f'automatons-{version}.jar'
assert sha(jar) == json.loads((visual/'smoke-launch.json').read_text())['jar_sha256']
with zipfile.ZipFile(jar) as archive:
    assert archive.testzip() is None
    assert f'version="{version}"' in archive.read('META-INF/mods.toml').decode()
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
    ('docs/0.13.5-RANGE-AND-FARMS.md', '0.13.5-RANGE-AND-FARMS.md')]:
    shutil.copy2(root/source, release/destination)
evidence = release.parent/'verification'/version
evidence.mkdir(parents=True, exist_ok=True)
for name in ['range-settings-tests.log', 'range-settings-handbook.log', 'range-settings-resources.log', 'range-settings-visual.log']:
    shutil.copy2(root/'build'/name, evidence/name)
shutil.copy2(visual/'instance-smoke.log', evidence/'visual-client.log')
for image in (visual/'screenshots').glob('automatons-0135-*.png'): shutil.copy2(image, evidence/image.name)
manifest = dict(version=version, jar=str(target), sha256=sha(target), handbook=str(pack_zip),
    handbook_sha256=sha(pack_zip), focused_tests=12, installation_status='built', evidence=str(evidence),
    visual_review=str(visual), not_tested=['Player live save', 'Dedicated multiplayer', 'Full farming season'],
    remaining_issue='Earlier native Java crash remains unexplained.')
(release/f'{version}-manifest.json').write_text(json.dumps(manifest, indent=2)+'\n')
print(json.dumps(manifest, indent=2))
