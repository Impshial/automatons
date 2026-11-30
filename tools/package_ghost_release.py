"""Package the verified ghost-placement JAR, editable handbook and focused review evidence."""
from pathlib import Path
import hashlib
import json
import re
import shutil
import zipfile

root = Path(__file__).resolve().parents[1]
release = Path('F:/Minecraft/Automatons/releases')
version = re.search(r'(?m)^mod_version=(.+)$', (root/'gradle.properties').read_text()).group(1).strip()
jar = root/'build/libs'/f'automatons-{version}.jar'
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest().upper()
launch = (root/'build/ghost-client-launch.log').read_text(encoding='utf-8-sig')
client = Path(re.search(r'Isolated game directory: (.+)', launch).group(1).strip())
assert client.resolve().is_relative_to((root/'build/packaged-smoke').resolve())
assert 'Instance client exit 0' in launch and 'did not complete' not in launch
client_log = (client/'instance-smoke.log').read_text(encoding='utf-8-sig', errors='replace')
assert 'AUTOMATONS_GHOST_VISUAL_COMPLETE' in client_log
assert 'AUTOMATONS_GHOST_VISUAL_FAILED' not in client_log
assert json.loads((client/'smoke-launch.json').read_text())['jar_sha256'] == sha(jar)
test_log = (root/'build/ghost-placement-tests.log').read_text(encoding='utf-8-sig')
assert 'All 13 required tests passed' in test_log and 'BUILD SUCCESSFUL' in test_log
for name in ['ghost-handbook-validation.log', 'ghost-resources-validation.log']:
    assert 'PASS:' in (root/'build'/name).read_text(encoding='utf-8-sig')
target = release/jar.name
assert not target.exists(), 'Do not overwrite a published release'
release.mkdir(parents=True, exist_ok=True)
shutil.copy2(jar, target)
pack = root/'resourcepacks/Automatons-Guide'
pack_zip = release/f'Automatons-Guide-{version}.zip'
with zipfile.ZipFile(pack_zip, 'x', zipfile.ZIP_DEFLATED) as archive:
    for file in sorted(pack.rglob('*')):
        if file.is_file(): archive.write(file, file.relative_to(pack).as_posix())
with zipfile.ZipFile(pack_zip) as archive:
    assert archive.testzip() is None
shutil.copytree(pack, release/version/'resourcepacks/Automatons-Guide', dirs_exist_ok=True)
evidence = Path('F:/Minecraft/Automatons/verification')/version
evidence.mkdir(parents=True, exist_ok=True)
for name in ['ghost-placement-tests.log', 'ghost-handbook-validation.log', 'ghost-resources-validation.log', 'ghost-visual-build.log']:
    shutil.copy2(root/'build'/name, evidence/name)
shutil.copy2(client/'instance-smoke.log', evidence/'instance-smoke.log')
shutil.copy2(client/'smoke-launch.json', evidence/'smoke-launch.json')
shots = sorted((client/'screenshots').glob('automatons-ghost-*.png'))
(evidence/'screenshots').mkdir(exist_ok=True)
for shot in shots: shutil.copy2(shot, evidence/'screenshots'/shot.name)
shutil.copy2(root/'tools/install_test_instance.ps1', release/f'Install-Rackworks-Tester-{version}.ps1')
shutil.copy2(root/'tools/install_handbook_pack.py', release/f'install_handbook_pack-{version}.py')
manifest = {'version': version, 'jar': str(target), 'sha256': sha(target), 'handbook': str(pack_zip),
            'handbook_sha256': sha(pack_zip), 'focused_tests': 13, 'preview_images': len(shots),
            'evidence': str(evidence), 'installation_status': 'built',
            'not_tested': ['Dedicated multiplayer session and real network latency',
                           'Third-party shader rendering and arbitrary external protection plugins',
                           'Long-running construction; existing-user-world gameplay']}
(release/f'{version}-manifest.json').write_text(json.dumps(manifest, indent=2)+'\n')
print(json.dumps(manifest, indent=2))
