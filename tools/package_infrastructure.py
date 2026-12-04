"""Package town infrastructure only after game, inventory and exact-JAR client checks."""
from pathlib import Path
import hashlib
import json
import re
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = '0.18.0'
RELEASE = Path('F:/Minecraft/Automatons/releases')
EVIDENCE = RELEASE.parent / 'verification' / VERSION
read = lambda p: p.read_text(encoding='utf-8-sig', errors='replace')
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest().upper()

counts = {}
for name, minimum in [('features-verified', 34), ('regression', 102)]:
    tests = read(ROOT / f'build/0180-{name}.log')
    passed = re.search(r'All (\d+) required tests passed', tests)
    assert passed and int(passed[1]) >= minimum and 'BUILD SUCCESSFUL' in tests, name
    assert 'required tests failed' not in tests and 'optional tests failed' not in tests, name
    counts[name] = int(passed[1])
assert 'BUILD SUCCESSFUL' in read(ROOT / 'build/0180-build.log')
installer = read(ROOT / 'build/0180-installer-tests.log')
assert 'Ran 6 tests' in installer and '\nOK' in installer, 'Handbook installer tests'
for name in ['resources', 'handbook', 'package']:
    log = read(ROOT / f'build/0180-{name}.log')
    assert 'PASS:' in log and 'Traceback' not in log, name
jar = ROOT / f'build/libs/automatons-{VERSION}.jar'
review = None
for candidate in sorted((ROOT / 'build/packaged-smoke').glob('*'), reverse=True):
    log = candidate / 'instance-smoke.log'
    tested = candidate / 'mods' / jar.name
    if log.exists() and tested.exists() and sha(tested) == sha(jar) and 'INFRASTRUCTURE_REVIEW_COMPLETE' in read(log):
        review = candidate
        break
assert review is not None, 'Exact release JAR client check has not passed'
images = list((review / 'screenshots').glob('automatons-0180-*.png'))
assert len(images) == 17, 'Missing infrastructure client review images'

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
                 (f'docs/{VERSION}-TOWN-INFRASTRUCTURE.md', f'{VERSION}-TOWN-INFRASTRUCTURE.md')]:
    shutil.copy2(ROOT / src, RELEASE / dst)
for path in (ROOT / 'build').glob('0180-*.log'):
    shutil.copy2(path, EVIDENCE / path.name)
client_evidence = EVIDENCE / 'client'
client_evidence.mkdir(exist_ok=True)
for name in ['instance-smoke.log', 'smoke-launch.json']:
    shutil.copy2(review / name, client_evidence / name)
for path in images:
    shutil.copy2(path, client_evidence / path.name)
manifest = dict(version=VERSION, jar=str(outputs[0]), sha256=sha(outputs[0]),
                handbook=str(outputs[1]), handbook_sha256=sha(outputs[1]),
                source_archive=str(outputs[2]), source_sha256=sha(outputs[2]),
                evidence=str(EVIDENCE), installation_status='built',
                required_tests_passed=sum(counts.values()), test_suites=counts,
                client_review=str(review), client_images=len(images),
                checks=['Gravel refuge, two-worker full layer, saved corner geometry and terrace mining',
                        'Runner rescue claims, bottle conservation, cancellation and zero-charge immobility',
                        'Conditional monster hostility, native Witch potion and Slime attacks, Piglin Brain targeting',
                        'Two-slot module swaps, persistence, capacity rollback and measured walking/mining at 1x, 1.5x and 2x',
                        'Bridge geometry, frozen preview confirmation, real equal/unequal-bank construction and exact materials',
                        'Persistent repair requests, shared claims, actual stock and supplied multi-lane stairs',
                        'Scooter fuel/paint/identity persistence, fixed speed, coasting, collision, worker parking/retrieval',
                        'Table/Crafter recipes and empty-Tank preservation',
                        'Quarry, elevator, storage, movement and Minington regression tests',
                        'Exact packaged client: dashboard, rider poses, module clicks, expanded cargo and bridge preview',
                        'Compilation, reobfuscation, resources, handbook, installer and packaged asset validation'],
                limitations=['Scripted client and Forge GameTests are not a manual playthrough of the player settlement',
                             'The full legacy suite was not rerun; earlier baseline failures remain documented in 0.17.8-LEGACY-TESTS.md',
                             'No new dedicated-server multiplayer soak or subjective audio check',
                             'Custom monster AI and custom third-party rider renderers may need separate integration',
                             'The exact reported gravel stall was not reproduced in the saved-geometry fixture'])
(RELEASE / f'{VERSION}-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n', encoding='utf-8')
print(json.dumps(manifest, indent=2))
