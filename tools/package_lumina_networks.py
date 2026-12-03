"""Package 0.17.0 only after regression, resource and exact-JAR client checks."""
from pathlib import Path
import hashlib
import json
import re
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = '0.17.0'
RELEASE = Path('F:/Minecraft/Automatons/releases')
EVIDENCE = RELEASE.parent / 'verification' / VERSION
read = lambda p: p.read_text(encoding='utf-8-sig', errors='replace')
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest().upper()

regression = read(ROOT / 'build/0170-tests-h.log')
final = read(ROOT / 'build/0170-final-tests.log')
assert 'All 75 required tests passed' in regression and 'BUILD SUCCESSFUL' in regression
assert '1 optional tests failed' in regression
assert 'All 14 required tests passed' in final and 'BUILD SUCCESSFUL' in final
for name in ['resources', 'handbook', 'package']:
    log = read(ROOT / f'build/0170-{name}.log')
    assert 'PASS:' in log and 'Traceback' not in log, name

jar = ROOT / f'build/libs/automatons-{VERSION}.jar'
reviews = {}
for path in (ROOT / 'build/packaged-smoke').iterdir():
    if not (path / 'smoke-launch.json').exists() or not (path / 'instance-smoke.log').exists():
        continue
    reviewed = path / 'mods' / jar.name
    if not reviewed.exists() or sha(reviewed) != sha(jar):
        continue
    log = read(path / 'instance-smoke.log')
    if 'QUARRY_ELEVATOR_REVIEW_FAILED' in log or 'ELEVATOR_MULTIPLAYER_FAILED' in log or 'ELEVATOR_OBSERVER_FAILED' in log:
        continue
    if ('ELEVATOR_MULTIPLAYER_COMPLETE' in log and 'QUARRY_ELEVATOR_REVIEW_COMPLETE' in log
            and re.search(r'QUARRY_ELEVATOR_CLIENT_CONTACT samples=\d+ maxError=0\.0 reverseSteps=0', log)):
        reviews['host'] = path
    if 'ELEVATOR_OBSERVER_COMPLETE' in log:
        reviews['observer'] = path
assert set(reviews) == {'host', 'observer'}, 'Exact final JAR multiplayer client check has not passed'

outputs = [RELEASE / jar.name, RELEASE / f'Automatons-Guide-{VERSION}.zip',
           RELEASE / f'automatons-{VERSION}-source.zip']
assert not any(p.exists() for p in outputs), 'Do not overwrite an issued release'
RELEASE.mkdir(parents=True, exist_ok=True)
EVIDENCE.mkdir(parents=True, exist_ok=True)
shutil.copy2(jar, outputs[0])
pack = ROOT / 'resourcepacks/Automatons-Guide'
with zipfile.ZipFile(outputs[1], 'x', zipfile.ZIP_DEFLATED) as archive:
    for p in sorted(pack.rglob('*')):
        if p.is_file():
            archive.write(p, p.relative_to(pack).as_posix())
shutil.copytree(pack, RELEASE / VERSION / 'resourcepacks/Automatons-Guide')

paths = set(subprocess.check_output(
    ['git', 'ls-files', '-c', '-o', '--exclude-standard', '-z'], cwd=ROOT).decode().split('\0'))
paths.update(p.relative_to(ROOT).as_posix() for p in pack.rglob('*') if p.is_file())
with zipfile.ZipFile(outputs[2], 'x', zipfile.ZIP_DEFLATED) as archive:
    for name in sorted(paths):
        if not name or name.startswith(('build/', '.git/', '.gradle/', '.tools/', 'run/', '.codex-remote-attachments/')):
            continue
        p = ROOT / name
        if p.is_file():
            archive.write(p, name)
with zipfile.ZipFile(outputs[2]) as archive:
    assert archive.testzip() is None
    assert 'reference/update-0.17.0/schematics/Quarry_Elevator_Gates.schem' in archive.namelist()

for src, dst in [('tools/install_test_instance.ps1', f'Install-Rackworks-Tester-{VERSION}.ps1'),
                 ('tools/install_handbook_pack.py', f'install_handbook_pack-{VERSION}.py'),
                 (f'docs/{VERSION}-LUMINA-NETWORKS.md', f'{VERSION}-LUMINA-NETWORKS.md')]:
    shutil.copy2(ROOT / src, RELEASE / dst)
for pattern in ['0170-*.log', '0170-*-threads.txt']:
    for p in (ROOT / 'build').glob(pattern):
        shutil.copy2(p, EVIDENCE / p.name)
for label, path in reviews.items():
    destination = EVIDENCE / f'{label}-{path.name}'
    destination.mkdir()
    for name in ['instance-smoke.log', 'smoke-launch.json']:
        shutil.copy2(path / name, destination / name)
    shutil.copytree(path / 'screenshots', destination / 'screenshots')
schematics = RELEASE / VERSION / 'schematics'
schematics.mkdir(parents=True, exist_ok=True)
shutil.copy2(ROOT / 'reference/update-0.17.0/schematics/Quarry_Elevator_Gates.schem', schematics)
shutil.copy2(ROOT / 'src/main/resources/data/automatons/buildings/quarryton_surface.json', schematics)
manifest = dict(version=VERSION, jar=str(outputs[0]), sha256=sha(outputs[0]),
                handbook=str(outputs[1]), handbook_sha256=sha(outputs[1]),
                source_archive=str(outputs[2]), source_sha256=sha(outputs[2]),
                evidence=str(EVIDENCE), installation_status='built',
                required_tests_passed=74, optional_tests_failed=1, final_update_recheck=14,
                checks=['Unit/config/fraction migration and exact donor accounting',
                        'Pedestal placement, carried identity and Loader tickets',
                        'One-time quarry upgrade, paid gates and flush excavation',
                        'Construction, placement, courier and elevator regressions',
                        '439 packaged resources and 56 handbook pages',
                        'Exact-JAR two-client Survival rides: two players plus two Quarrytons',
                        'Remapped activation key, Loader GUI, moving gates and client gate-sound counts'],
                limitations=['Scripted client scenarios are not a manual playthrough',
                             'Known optional Minington missing-top-rung repair fixture fails; retained code unchanged',
                             'Earlier broad legacy suite had unrelated failures; this is not a full-suite green claim',
                             'No subjective sound listening or public dedicated-server soak test',
                             'No manual migration of the player settlement; migration/reload covered by fixtures',
                             'Loader restart reconciliation was inspected and saved-data checked, not a separate two-launch acceptance run'])
(RELEASE / f'{VERSION}-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n', encoding='utf-8')
print(json.dumps(manifest, indent=2))
