"""Package quarry work-floor recovery after actual mining and return-trip checks."""
from pathlib import Path
import hashlib
import json
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = '0.17.5'
RELEASE = Path('F:/Minecraft/Automatons/releases')
EVIDENCE = RELEASE.parent / 'verification' / VERSION
read = lambda p: p.read_text(encoding='utf-8-sig', errors='replace')
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest().upper()

tests = read(ROOT / 'build/0175-regression-verified.log')
assert 'All 43 required tests passed' in tests and 'BUILD SUCCESSFUL' in tests
assert 'required tests failed' not in tests and 'optional tests failed' not in tests
for name in ['resources', 'handbook', 'package']:
    log = read(ROOT / f'build/0175-{name}.log')
    assert 'PASS:' in log and 'Traceback' not in log, name

jar = ROOT / f'build/libs/automatons-{VERSION}.jar'
with zipfile.ZipFile(jar) as current, zipfile.ZipFile(RELEASE / 'automatons-0.17.4.jar') as previous:
    client_classes = [name for name in previous.namelist()
                      if name.startswith('dev/automatons/client/') and name.endswith('.class')]
    assert all(current.read(name) == previous.read(name) for name in client_classes)

outputs = [RELEASE / jar.name, RELEASE / f'Automatons-Guide-{VERSION}.zip',
           RELEASE / f'automatons-{VERSION}-source.zip']
assert not any(p.exists() for p in outputs), 'Do not overwrite an issued release'
RELEASE.mkdir(parents=True, exist_ok=True)
EVIDENCE.mkdir(parents=True, exist_ok=True)
shutil.copy2(jar, outputs[0])
pack = ROOT / 'resourcepacks/Automatons-Guide'
with zipfile.ZipFile(outputs[1], 'x', zipfile.ZIP_DEFLATED) as archive:
    for path in sorted(pack.rglob('*')):
        if path.is_file():
            archive.write(path, path.relative_to(pack).as_posix())
shutil.copytree(pack, RELEASE / VERSION / 'resourcepacks/Automatons-Guide')
paths = set(subprocess.check_output(
    ['git', 'ls-files', '-c', '-o', '--exclude-standard', '-z'], cwd=ROOT).decode().split('\0'))
paths.update(p.relative_to(ROOT).as_posix() for p in pack.rglob('*') if p.is_file())
with zipfile.ZipFile(outputs[2], 'x', zipfile.ZIP_DEFLATED) as archive:
    for name in sorted(paths):
        if not name or name.startswith(('build/', '.git/', '.gradle/', '.tools/', 'run/', '.codex-remote-attachments/')):
            continue
        path = ROOT / name
        if path.is_file():
            archive.write(path, name)
with zipfile.ZipFile(outputs[2]) as archive:
    assert archive.testzip() is None
for src, dst in [('tools/install_test_instance.ps1', f'Install-Rackworks-Tester-{VERSION}.ps1'),
                 ('tools/install_handbook_pack.py', f'install_handbook_pack-{VERSION}.py'),
                 (f'docs/{VERSION}-QUARRY-FLOOR.md', f'{VERSION}-QUARRY-FLOOR.md')]:
    shutil.copy2(ROOT / src, RELEASE / dst)
for path in (ROOT / 'build').glob('0175-*.log'):
    shutil.copy2(path, EVIDENCE / path.name)
manifest = dict(version=VERSION, jar=str(outputs[0]), sha256=sha(outputs[0]),
                handbook=str(outputs[1]), handbook_sha256=sha(outputs[1]),
                source_archive=str(outputs[2]), source_sha256=sha(outputs[2]),
                evidence=str(EVIDENCE), installation_status='built',
                required_tests_passed=43, client_classes_unchanged=len(client_classes),
                checks=['All four rotations: actual descent below saved layer, cleared-cell checks, three real stone drops and return',
                        'Worker and shared plan reload, unchanged progress and shaft exclusion',
                        'Correct cleared-layer activity and exact tool/drop accounting',
                        'Recall finishes existing access excavation: six real shaft drops without resetting mining progress',
                        'All shack chest supply locations and partially excavated landing approaches',
                        'Saved void revalidation, manual pause/resume, bounded checks and unloaded records',
                        'Shared elevator traffic, capacity, opposite calls, reload and complete construction',
                        'Two complete mining layers with 462 drops',
                        'Compilation, reobfuscation, resource and handbook validation'],
                limitations=['Automated Forge GameTests are not a manual playthrough of the player settlement',
                             'No new visual/audio playthrough; packaged client classes match 0.17.4 (unchanged since the verified 0.17.3 client)',
                             'The full legacy test suite was not rerun'])
(RELEASE / f'{VERSION}-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n', encoding='utf-8')
print(json.dumps(manifest, indent=2))
