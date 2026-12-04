"""Package worker testing commands and quarry climbing after regression checks."""
from pathlib import Path
import hashlib
import json
import re
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = '0.17.8'
RELEASE = Path('F:/Minecraft/Automatons/releases')
EVIDENCE = RELEASE.parent / 'verification' / VERSION
read = lambda p: p.read_text(encoding='utf-8-sig', errors='replace')
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest().upper()

tests = read(ROOT / 'build/0178-release-tests.log')
passed = re.search(r'All (\d+) required tests passed', tests)
assert passed and int(passed[1]) >= 81 and 'BUILD SUCCESSFUL' in tests
count = int(passed[1])
assert 'required tests failed' not in tests and 'optional tests failed' not in tests
assert 'BUILD SUCCESSFUL' in read(ROOT / 'build/0178-build.log')
broader = read(ROOT / 'build/0178-regression.log')
failures = lambda log: set(re.findall(r'LogTestReporter\]: (\w+) failed!', log))
baseline = read(ROOT / 'build/0178-baseline.log') + read(ROOT / 'build/0178-baseline2.log')
assert len(failures(broader)) == 21 and failures(broader) == failures(baseline)
for name in ['resources', 'handbook', 'package']:
    log = read(ROOT / f'build/0178-{name}.log')
    assert 'PASS:' in log and 'Traceback' not in log, name

jar = ROOT / f'build/libs/automatons-{VERSION}.jar'
with zipfile.ZipFile(jar) as current, zipfile.ZipFile(RELEASE / 'automatons-0.17.7.jar') as previous:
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
                 (f'docs/{VERSION}-WORKER-COMMANDS.md', f'{VERSION}-WORKER-COMMANDS.md')]:
    shutil.copy2(ROOT / src, RELEASE / dst)
for path in (ROOT / 'build').glob('0178-*.log'):
    shutil.copy2(path, EVIDENCE / path.name)
shutil.copy2(ROOT / 'build/0178-baseline-comparison.json', EVIDENCE / 'baseline-comparison.json')
shutil.copy2(ROOT / 'docs/0.17.8-LEGACY-TESTS.md', EVIDENCE / 'legacy-tests.md')
manifest = dict(version=VERSION, jar=str(outputs[0]), sha256=sha(outputs[0]),
                handbook=str(outputs[1]), handbook_sha256=sha(outputs[1]),
                source_archive=str(outputs[2]), source_sha256=sha(outputs[2]),
                evidence=str(EVIDENCE), installation_status='built',
                required_tests_passed=count, client_classes_unchanged=len(client_classes),
                broader_tests_passed=153, broader_tests_total=174,
                preexisting_legacy_failures=sorted(failures(broader)),
                checks=['Collective quarry/lumber/mining commands execute without a player, aim, range or line-of-sight selection',
                        'Named speed: all professions, quotes, accents, duplicate-name disambiguation, invalid values and permissions',
                        'Collective defaults, named override order, new and unloaded workers, entity/portable/world persistence',
                        'All professions teleport to supported indoor totem space; missing/blocked destinations rejected',
                        'Actual cobblestone climbing, high refill mining, saved supports and exact support/drop recovery',
                        'Ordinary, Soul and Redstone Torches ignored in refill and current-layer cleanup',
                        'Accelerated real fishing loot and rod wear, Wizard infusion charge accounting and operator cutting with settle wait',
                        'Isolated quarry/elevator regression suite; broad worksite/forestry/network/fishing/infusion comparison',
                        'Compilation, reobfuscation, resources, handbook and packaged asset validation'],
                limitations=['Automated Forge GameTests are not a manual playthrough of the player settlement',
                             '21 legacy failures in the broader suite also reproduce against released 0.17.7 source',
                             'No new visual/audio playthrough; packaged client classes match 0.17.7 (unchanged since the verified 0.17.3 client)',
                             'The full legacy test suite was not rerun'])
(RELEASE / f'{VERSION}-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n', encoding='utf-8')
print(json.dumps(manifest, indent=2))
