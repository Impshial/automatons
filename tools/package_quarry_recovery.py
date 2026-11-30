"""Package the bounded quarry recovery patch and its matching handbook."""
from pathlib import Path
import hashlib, json, shutil, zipfile

root = Path(__file__).resolve().parents[1]
version = '0.13.2'
release = Path('F:/Minecraft/Automatons/releases')
assert f'mod_version={version}' in (root/'gradle.properties').read_text()
log = (root/'build/quarry-recovery-tests.log').read_text(encoding='utf-8-sig', errors='replace')
assert 'All 9 required tests passed' in log and 'BUILD SUCCESSFUL' in log
for name in ['quarry-recovery-handbook.log', 'quarry-recovery-resources.log']:
    assert 'PASS:' in (root/'build'/name).read_text(encoding='utf-8-sig')
jar = root/'build/libs'/f'automatons-{version}.jar'
target = release/jar.name
assert not target.exists(), 'Do not replace a published release'
shutil.copy2(jar, target)
pack = root/'resourcepacks/Automatons-Guide'
pack_zip = release/f'Automatons-Guide-{version}.zip'
with zipfile.ZipFile(pack_zip, 'x', zipfile.ZIP_DEFLATED) as archive:
    for file in sorted(pack.rglob('*')):
        if file.is_file(): archive.write(file, file.relative_to(pack).as_posix())
with zipfile.ZipFile(pack_zip) as archive:
    assert archive.testzip() is None
shutil.copytree(pack, release/version/'resourcepacks/Automatons-Guide')
for source, destination in [
    ('tools/install_test_instance.ps1', f'Install-Rackworks-Tester-{version}.ps1'),
    ('tools/install_handbook_pack.py', f'install_handbook_pack-{version}.py'),
    ('docs/0.13.2-QUARRY-RECOVERY.md', '0.13.2-QUARRY-RECOVERY.md')]:
    shutil.copy2(root/source, release/destination)
evidence = release.parent/'verification'/version
evidence.mkdir(parents=True, exist_ok=True)
for name in ['quarry-recovery-tests.log', 'quarry-recovery-handbook.log', 'quarry-recovery-resources.log']:
    shutil.copy2(root/'build'/name, evidence/name)
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest().upper()
manifest = {'version': version, 'jar': str(target), 'sha256': sha(target),
    'handbook': str(pack_zip), 'handbook_sha256': sha(pack_zip), 'focused_tests': 9,
    'installation_status': 'built', 'evidence': str(evidence),
    'not_tested': ['Player live world recovery', 'Every profession startup', 'Full quarry excavation',
                   'Dedicated multiplayer and third-party protection plugins'],
    'remaining_issue': 'Earlier native Java crash remains unexplained.'}
(release/f'{version}-manifest.json').write_text(json.dumps(manifest, indent=2)+'\n')
print(json.dumps(manifest, indent=2))
