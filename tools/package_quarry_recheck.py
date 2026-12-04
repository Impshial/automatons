"""Package the quarry refill and elevator entrance correction after regression checks."""
from pathlib import Path
import hashlib
import json
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = '0.17.7'
RELEASE = Path('F:/Minecraft/Automatons/releases')
EVIDENCE = RELEASE.parent / 'verification' / VERSION
read = lambda p: p.read_text(encoding='utf-8-sig', errors='replace')
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest().upper()

tests = read(ROOT / 'build/0177-regression.log')
assert 'All 75 required tests passed' in tests and 'BUILD SUCCESSFUL' in tests
assert 'required tests failed' not in tests and 'optional tests failed' not in tests
for name in ['resources', 'handbook', 'package']:
    log = read(ROOT / f'build/0177-{name}.log')
    assert 'PASS:' in log and 'Traceback' not in log, name

jar = ROOT / f'build/libs/automatons-{VERSION}.jar'
with zipfile.ZipFile(jar) as current, zipfile.ZipFile(RELEASE / 'automatons-0.17.6.jar') as previous:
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
                 (f'docs/{VERSION}-QUARRY-RECHECK.md', f'{VERSION}-QUARRY-RECHECK.md')]:
    shutil.copy2(ROOT / src, RELEASE / dst)
for path in (ROOT / 'build').glob('0177-*.log'):
    shutil.copy2(path, EVIDENCE / path.name)
manifest = dict(version=VERSION, jar=str(outputs[0]), sha256=sha(outputs[0]),
                handbook=str(outputs[1]), handbook_sha256=sha(outputs[1]),
                source_archive=str(outputs[2]), source_sha256=sha(outputs[2]),
                evidence=str(EVIDENCE), installation_status='built',
                required_tests_passed=75, client_classes_unchanged=len(client_classes),
                checks=['Quarry-speed command: targeted worker, five rates, reset, save/load, invalid values, operator permission and line of sight',
                        'Added blocks in cleared/current-completed quarry layers are rediscovered, prioritized top-down, and mined with normal drops/durability',
                        'Shared refill claims, external setBlock detection, completed plans and reload preserve progress',
                        'All four rotations: two workers repair an uneven entrance, dig the well, approach from both stone corners, board and return to the surface',
                        'Prior row footing, tools, void detection, floor recovery, storage, coordination and elevator safety regressions',
                        'Compilation, reobfuscation, resources, handbook and packaged asset validation'],
                limitations=['Automated Forge GameTests are not a manual playthrough of the player settlement',
                             'No new visual/audio playthrough; packaged client classes match 0.17.6 (unchanged since the verified 0.17.3 client)',
                             'The full legacy test suite was not rerun'])
(RELEASE / f'{VERSION}-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n', encoding='utf-8')
print(json.dumps(manifest, indent=2))
