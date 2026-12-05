"""Package 0.18.4 after regression tests and the isolated Survival replay pass."""
from pathlib import Path
import hashlib, json, shutil, subprocess, zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = '0.18.4'
RELEASE = Path('F:/Minecraft/Automatons/releases')
EVIDENCE = RELEASE.parent / 'verification' / VERSION
read = lambda p: p.read_text(encoding='utf-8-sig', errors='replace')
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest().upper()

for name, count in [('final-tests', 63), ('bedrock-final', 19)]:
    log = read(ROOT / f'build/0184-{name}.log')
    assert f'All {count} required tests passed' in log and 'BUILD SUCCESSFUL' in log
assert 'BUILD SUCCESSFUL' in read(ROOT / 'build/0184-build.log')
assert 'PASS:' in read(ROOT / 'build/0184-package.log')
assert 'PASS:' in read(ROOT / 'build/0184-handbook.log')
assert 'Ran 6 tests' in read(ROOT / 'build/0184-installer-tests.log')
jar = ROOT / f'build/libs/automatons-{VERSION}.jar'
review = next((p for p in sorted((ROOT / 'build/packaged-smoke').glob('*'), reverse=True)
    if (p / 'mods' / jar.name).exists() and sha(p / 'mods' / jar.name) == sha(jar)
    and (p / 'instance-smoke.log').exists()
    and all(marker in read(p / 'instance-smoke.log') for marker in ['SETTLEMENT_RECOVERY_COMPLETE', 'SETTLEMENT_PLACEMENT_COMPLETE'])), None)
assert review is not None, 'The exact release JAR must pass the copied-world replay'
outputs = [RELEASE / jar.name, RELEASE / f'Automatons-Guide-{VERSION}.zip', RELEASE / f'automatons-{VERSION}-source.zip']
assert not any(p.exists() for p in outputs), 'Do not overwrite an issued release'
RELEASE.mkdir(parents=True, exist_ok=True)
shutil.copy2(jar, outputs[0])
pack = ROOT / 'resourcepacks/Automatons-Guide'
shutil.copytree(pack, RELEASE / VERSION / 'resourcepacks/Automatons-Guide')
with zipfile.ZipFile(outputs[1], 'x', zipfile.ZIP_DEFLATED) as z:
    for p in sorted(pack.rglob('*')):
        if p.is_file(): z.write(p, p.relative_to(pack).as_posix())
names = set(subprocess.check_output(['git', 'ls-files', '-c', '-o', '--exclude-standard', '-z'], cwd=ROOT).decode().split('\0'))
names.update(p.relative_to(ROOT).as_posix() for p in pack.rglob('*') if p.is_file())
with zipfile.ZipFile(outputs[2], 'x', zipfile.ZIP_DEFLATED) as z:
    for name in sorted(names):
        if name and not name.startswith(('build/', '.git/', '.gradle/', 'run/')) and (ROOT / name).is_file(): z.write(ROOT / name, name)
for src, dst in [('tools/install_test_instance.ps1', f'Install-Rackworks-Tester-{VERSION}.ps1'),
                 ('tools/install_handbook_pack.py', f'install_handbook_pack-{VERSION}.py'),
                 (f'docs/{VERSION}-SETTLEMENT-FIXES.md', f'{VERSION}-SETTLEMENT-FIXES.md')]:
    shutil.copy2(ROOT / src, RELEASE / dst)
EVIDENCE.mkdir(parents=True, exist_ok=True)
for name in ['final-tests', 'bedrock-final', 'build', 'package', 'handbook', 'installer-tests']:
    shutil.copy2(ROOT / f'build/0184-{name}.log', EVIDENCE / f'0184-{name}.log')
for name in ['instance-smoke.log', 'smoke-launch.json']:
    shutil.copy2(review / name, EVIDENCE / name)
for screenshot in (review / 'screenshots').glob('automatons-0184-*.png'):
    shutil.copy2(screenshot, EVIDENCE / screenshot.name)
manifest = dict(version=VERSION, jar=str(outputs[0]), sha256=sha(outputs[0]),
    handbook=str(outputs[1]), handbook_sha256=sha(outputs[1]), source_archive=str(outputs[2]),
    source_sha256=sha(outputs[2]), required_tests_passed=63, final_quarry_regressions_passed=19, installer_tests_passed=6,
    installation_status='built', evidence=str(EVIDENCE), client_review=str(review),
    checks=['Building repair checks preserve completion; narrow legacy recovery',
            'Concurrent Runner jobs retain request, stock and capacity reservations',
            'Obsolete elevator stop recovery preserves shaft and disembark safety',
            'Guard targets require attack access or complete permitted paths',
            'Door traversal across all facings, hinges and travel directions',
            'Arbitrary bridge endpoints, dry crossings, connected rails and physical construction',
            'Bedrock buffer across pit and elevator shaft; durable completion and physical worker return',
            'Twelve usable double chests in the new warehouse; approved older blueprints retained',
            'Copied Survival: workshop check, concurrent quarry collections, Paloma disembarks',
            'Packaged client: oblique bridge ghosts and finished geometry; three-tier warehouse'],
    limitations=['Focused regression suites; full legacy suite not completed',
                 'Live save and installed JAR were not modified'])
(RELEASE / f'{VERSION}-manifest.json').write_text(json.dumps(manifest, indent=2)+'\n', encoding='utf-8')
print(json.dumps(manifest, indent=2))
