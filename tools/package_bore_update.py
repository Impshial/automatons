"""Package the verified 0.14.11 Bore update without overwriting previous releases."""
from pathlib import Path
import hashlib
import json
import shutil
import zipfile

root = Path(__file__).resolve().parents[1]
version = '0.14.11'
release = Path('F:/Minecraft/Automatons/releases')
evidence = release.parent / 'verification' / version
read = lambda p: p.read_text(encoding='utf-8-sig', errors='replace')
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest().upper()
checks = read(root / 'build/01411-checks.log')
assert 'BUILD SUCCESSFUL' in checks
assert 'All 53 required tests passed' in checks
assert f'mod_version={version}' in read(root / 'gradle.properties')
for name in ['resources', 'handbook', 'package']:
    assert 'PASS:' in read(root / f'build/01411-{name}.log'), name
jar = root / f'build/libs/automatons-{version}.jar'
with zipfile.ZipFile(jar) as archive:
    assert archive.testzip() is None
    assert f'version="{version}"' in archive.read('META-INF/mods.toml').decode().replace(' ', '')
    for cls in ['Machine', 'MachineTerrain', 'MachineRules', 'MachineBoreGameTests', 'CreativeLuminallTank']:
        assert f'dev/automatons/{cls}.class' in archive.namelist()
    assert not any(n.startswith('assets/automatons/guides/') for n in archive.namelist())

target = release / jar.name
handbook_zip = release / f'Automatons-Guide-{version}.zip'
assert not target.exists() and not handbook_zip.exists(), 'Use a new release version'
pack = root / 'resourcepacks/Automatons-Guide'
shutil.copy2(jar, target)
with zipfile.ZipFile(handbook_zip, 'x', zipfile.ZIP_DEFLATED) as archive:
    for p in sorted(pack.rglob('*')):
        if p.is_file():
            archive.write(p, p.relative_to(pack).as_posix())
shutil.copytree(pack, release / version / 'resourcepacks/Automatons-Guide')
for source, destination in [
    ('tools/install_test_instance.ps1', f'Install-Rackworks-Tester-{version}.ps1'),
    ('tools/install_handbook_pack.py', f'install_handbook_pack-{version}.py'),
    ('docs/0.14.11-BORE.md', '0.14.11-BORE.md'),
]:
    shutil.copy2(root / source, release / destination)
evidence.mkdir(parents=True, exist_ok=True)
for name in ['checks.log', 'checks-first.log', 'resources.log', 'handbook.log', 'package.log']:
    shutil.copy2(root / f'build/01411-{name}', evidence / f'01411-{name}')
manifest = dict(
    version=version, jar=str(target), sha256=sha(target),
    handbook=str(handbook_zip), handbook_sha256=sha(handbook_zip),
    installation_status='built', evidence=str(evidence),
    checks=['53 Machine and bottle/tank GameTests passed', 'Compilation and reobfuscated JAR build',
            'Resource validation and 54 handbook pages', 'Packaged assets match source'],
    changes=['Bore accepts all breakable materials with normal diamond-tier drops',
             'Container removal preserves normal loose contents and packed Shulker contents',
             '20-tick settling pause after cutting; waits for overhead falling entities',
             'Same-face clearing and pause/reload continuation; no repeated paid cuts',
             'Infinite Creative Luminall Tank, portable extraction, pickup, reload and spill prevention',
             'Updated Machine and Luminall handbook pages'],
    not_tested=['Manual playthrough and new-tank visual check in the user world', 'Third-party custom block removal hooks',
                'Extended multiplayer'],
)
(release / f'{version}-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n', encoding='utf-8')
print(json.dumps(manifest, indent=2))
