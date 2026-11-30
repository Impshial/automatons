"""Package the verified 0.13.4 shard pickup update without overwriting releases."""
from pathlib import Path
import hashlib
import json
import shutil
import zipfile

root = Path(__file__).resolve().parents[1]
version = '0.13.4'
release = Path('F:/Minecraft/Automatons/releases')
assert f'mod_version={version}' in (root / 'gradle.properties').read_text()
read_log = lambda name: (root / 'build' / name).read_text(encoding='utf-8-sig', errors='replace')
tests = read_log('shard-pickup-tests.log')
assert 'All 10 required tests passed' in tests and 'BUILD SUCCESSFUL' in tests
for name in ['shard-pickup-handbook.log', 'shard-pickup-resources.log']:
    assert 'PASS:' in read_log(name)
sha = lambda path: hashlib.sha256(path.read_bytes()).hexdigest().upper()
jar = root / 'build/libs' / f'automatons-{version}.jar'
with zipfile.ZipFile(jar) as archive:
    assert archive.testzip() is None
    assert f'version="{version}"' in archive.read('META-INF/mods.toml').decode()
target = release / jar.name
pack_zip = release / f'Automatons-Guide-{version}.zip'
assert not target.exists() and not pack_zip.exists(), 'Do not overwrite a published release'
shutil.copy2(jar, target)
pack = root / 'resourcepacks/Automatons-Guide'
with zipfile.ZipFile(pack_zip, 'x', zipfile.ZIP_DEFLATED) as archive:
    for file in sorted(pack.rglob('*')):
        if file.is_file():
            archive.write(file, file.relative_to(pack).as_posix())
with zipfile.ZipFile(pack_zip) as archive:
    assert archive.testzip() is None
shutil.copytree(pack, release / version / 'resourcepacks/Automatons-Guide')
for source, destination in [
    ('tools/install_test_instance.ps1', f'Install-Rackworks-Tester-{version}.ps1'),
    ('tools/install_handbook_pack.py', f'install_handbook_pack-{version}.py'),
    ('docs/0.13.4-SHARD-PICKUP.md', '0.13.4-SHARD-PICKUP.md')]:
    shutil.copy2(root / source, release / destination)
evidence = release.parent / 'verification' / version
evidence.mkdir(parents=True, exist_ok=True)
for name in ['shard-pickup-tests.log', 'shard-pickup-handbook.log', 'shard-pickup-resources.log']:
    shutil.copy2(root / 'build' / name, evidence / name)
manifest = dict(version=version, jar=str(target), sha256=sha(target), handbook=str(pack_zip),
    handbook_sha256=sha(pack_zip), focused_tests=10, installation_status='built', evidence=str(evidence),
    not_tested=['Manual pickup in live client', 'Dedicated multiplayer', 'Full construction playthrough'],
    remaining_issue='Earlier native Java crash remains unexplained.')
(release / f'{version}-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
print(json.dumps(manifest, indent=2))
