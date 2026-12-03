"""Package 0.17.1 only after regression, resource and exact-JAR client checks."""
from pathlib import Path
import hashlib
import json
import re
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = '0.17.1'
RELEASE = Path('F:/Minecraft/Automatons/releases')
EVIDENCE = RELEASE.parent / 'verification' / VERSION
read = lambda p: p.read_text(encoding='utf-8-sig', errors='replace')
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest().upper()

regression = read(ROOT / 'build/0171-regression-final.log')
assert 'All 62 required tests passed' in regression and 'BUILD SUCCESSFUL' in regression
assert '1 optional tests failed' in regression
rides = read(ROOT / 'build/0171-ride-final.log')
assert 'All 15 required tests passed' in rides and 'BUILD SUCCESSFUL' in rides
for name in ['resources', 'handbook', 'package']:
    log = read(ROOT / f'build/0171-{name}.log')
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
    if 'ELEVATOR_RENDER_FAILED' in log or 'QUARRY_ELEVATOR_REVIEW_FAILED' in log or 'ELEVATOR_MULTIPLAYER_FAILED' in log or 'ELEVATOR_OBSERVER_FAILED' in log:
        continue
    if ('ELEVATOR_RENDER_COMPLETE' in log and 'ELEVATOR_MULTIPLAYER_COMPLETE' in log and 'QUARRY_ELEVATOR_REVIEW_COMPLETE' in log
            and re.search(r'QUARRY_ELEVATOR_CLIENT_CONTACT samples=\d+ maxError=0\.0 reverseSteps=0', log)):
        reviews['host'] = path
    if 'ELEVATOR_OBSERVER_COMPLETE' in log and 'ELEVATOR_RENDER_COMPLETE' in log:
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
                 (f'docs/{VERSION}-ELEVATOR-SAFETY.md', f'{VERSION}-ELEVATOR-SAFETY.md')]:
    shutil.copy2(ROOT / src, RELEASE / dst)
for pattern in ['0171-*.log', '0171-*-threads.txt']:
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
                required_tests_passed=61, optional_tests_failed=1, final_ride_recheck=15,
                client_runs={key: str(path) for key, path in reviews.items()},
                client_results={key: [line for line in read(path / 'instance-smoke.log').splitlines()
                                      if line.startswith(('ELEVATOR_RENDER_COMPLETE', 'ELEVATOR_MULTIPLAYER_COMPLETE',
                                                          'ELEVATOR_OBSERVER_COMPLETE', 'QUARRY_ELEVATOR_CLIENT_CONTACT',
                                                          'QUARRY_PLAYER_CONTACT'))]
                                for key, path in reviews.items()},
                checks=['Four shaft-safety regressions: rotations, trapped pair, stale commands/pushes and unmounted occupant',
                        'Shared elevator rides, reload, material accounting, two complete mining layers and return',
                        'Builder and Runner coordination; Lumina migration, Loader and one-time upgrade regressions',
                        '440 packaged resources and 56 handbook pages',
                        'Exact-JAR two-client Survival rides: two players plus two Quarrytons',
                        'Per-frame rider camera/deck alignment in both directions; centered Loader GUI'],
                limitations=['Scripted clients and GameTests are not a manual playthrough of the player settlement',
                             'Known optional Minington missing-top-rung repair fixture still fails; retained ladder code unchanged',
                             'No subjective audio check or public dedicated-server soak test'])
(RELEASE / f'{VERSION}-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n', encoding='utf-8')
print(json.dumps(manifest, indent=2))
