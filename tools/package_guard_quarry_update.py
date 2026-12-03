"""Package the guard and quarry corrections after their focused release checks."""
from pathlib import Path
import hashlib
import json
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = '0.17.3'
RELEASE = Path('F:/Minecraft/Automatons/releases')
EVIDENCE = RELEASE.parent / 'verification' / VERSION
read = lambda p: p.read_text(encoding='utf-8-sig', errors='replace')
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest().upper()

tests = read(ROOT / 'build/0173-regression-final.log')
assert 'All 55 required tests passed' in tests and 'BUILD SUCCESSFUL' in tests
assert 'required tests failed' not in tests and 'optional tests failed' not in tests
access = read(ROOT / 'build/0173-access-final.log')
assert 'All 20 required tests passed' in access and 'BUILD SUCCESSFUL' in access
assert 'required tests failed' not in access and 'optional tests failed' not in access
for name in ['resources', 'handbook', 'package', 'tower-assets']:
    log = read(ROOT / f'build/0173-{name}.log')
    assert 'PASS:' in log and 'Traceback' not in log, name

jar = ROOT / f'build/libs/automatons-{VERSION}.jar'
runtime = json.loads(read(ROOT / 'build/0173-tested-runtime.json'))
with zipfile.ZipFile(jar) as archive:
    for name, digest in runtime.items():
        assert hashlib.sha256(archive.read(name)).hexdigest() == digest, name
visual = Path(read(ROOT / 'build/0173-visual-directory.txt').strip())
assert 'GUARD_UPDATE_REVIEW_COMPLETE' in read(visual / 'instance-smoke.log')
assert sha(visual / 'mods' / jar.name) == sha(jar), 'Visual client used a different JAR'
assert len(list((visual / 'screenshots').glob('automatons-0173-*.png'))) == 4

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
                 (f'docs/{VERSION}-GUARD-QUARRY.md', f'{VERSION}-GUARD-QUARRY.md')]:
    shutil.copy2(ROOT / src, RELEASE / dst)
for path in (ROOT / 'build').glob('0173-*.log'):
    shutil.copy2(path, EVIDENCE / path.name)
shutil.copy2(ROOT / 'build/0173-tested-runtime.json', EVIDENCE / 'tested-runtime.json')
shutil.copy2(visual / 'instance-smoke.log', EVIDENCE / 'packaged-client.log')
shutil.copy2(visual / 'smoke-launch.json', EVIDENCE / 'smoke-launch.json')
for path in (visual / 'screenshots').glob('automatons-0173-*.png'):
    shutil.copy2(path, EVIDENCE / path.name)
manifest = dict(version=VERSION, jar=str(outputs[0]), sha256=sha(outputs[0]),
                handbook=str(outputs[1]), handbook_sha256=sha(outputs[1]),
                source_archive=str(outputs[2]), source_sha256=sha(outputs[2]),
                evidence=str(EVIDENCE), installation_status='built',
                required_tests_passed=75,
                checks=['Pickaxe/shovel preference, replacement and Runner/Crafter demand',
                        'Nearest elevator excavator, occupied-cell deferral and physical yielding',
                        'Raised obstacles at all rotations; shared elevator queues and shaft exclusion',
                        'Single-to-double paid chest joining, exact Stone-floor tower bill and door geometry',
                        'Broken sword and bow replacement across reloads',
                        'Actual arrow hit, withholding out-of-range ammo, healing event/cost/reserve/cadence',
                        'Guard tower recovery from a shallow hole, smooth diagonal travel and protected corners',
                        'All-profession quarry boundaries, direct movement, knockback and Guard navigation',
                        'Existing tower visits, construction, opposite door traffic and supply isolation',
                        'Packaged-client screenshots of open/closed door, single/joined chest and Stone floor',
                        'Compilation, reobfuscation, resources, handbook and exact packaged asset matches'],
                unchanged_tested_runtime_classes=len(runtime),
                balance=dict(healing_cost_per_hp=5, healing_reserve=20, healing_interval_ticks=20,
                             healing_hp_per_interval=1, recovery_health=60, recovery_energy=200,
                             bow_range=16, guard_step_height=1),
                limitations=['Automated Forge tests and scripted client fixtures are not a manual settlement playthrough',
                             'No new subjective audio review or multiplayer soak test',
                             'The full legacy test suite was not rerun'])
(RELEASE / f'{VERSION}-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n', encoding='utf-8')
print(json.dumps(manifest, indent=2))
