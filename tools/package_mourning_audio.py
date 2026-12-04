"""Package 0.18.3 only after the exact JAR passes both multiplayer audio clients."""
from pathlib import Path
import hashlib, json, re, shutil, subprocess, zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = '0.18.3'
RELEASE = Path('F:/Minecraft/Automatons/releases')
EVIDENCE = RELEASE.parent / 'verification' / VERSION
read = lambda p: p.read_text(encoding='utf-8-sig', errors='replace')
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest().upper()

tests = read(ROOT / 'build/0183-queue.log')
assert 'All 63 required tests passed' in tests and 'BUILD SUCCESSFUL' in tests
assert 'BUILD SUCCESSFUL' in read(ROOT / 'build/0183-build.log')
assert 'PASS:' in read(ROOT / 'build/0183-package.log')
assert 'PASS:' in read(ROOT / 'build/0183-handbook.log')
assert 'Ran 6 tests' in read(ROOT / 'build/0183-installer-tests.log')
jar = ROOT / f'build/libs/automatons-{VERSION}.jar'
reviews = {}
for candidate in sorted((ROOT / 'build/packaged-smoke').glob('*'), reverse=True):
    log, tested = candidate / 'instance-smoke.log', candidate / 'mods' / jar.name
    if not log.exists() or not tested.exists() or sha(tested) != sha(jar):
        continue
    match = re.search(r'MOURNING_AUDIO_REVIEW_COMPLETE observer=(true|false)', read(log))
    if match:
        reviews.setdefault('observer' if match[1] == 'true' else 'host', candidate)
assert len(reviews) == 2, 'Both exact-JAR clients must complete the audio regression'
with zipfile.ZipFile(jar) as z:
    assert z.read('assets/automatons/sounds/mourning/bagpipes.ogg') == (ROOT / 'src/main/resources/assets/automatons/sounds/mourning/bagpipes.ogg').read_bytes()
    assert z.read('META-INF/MOURNING_AUDIO_CREDITS.md') == (ROOT / 'src/main/resources/META-INF/MOURNING_AUDIO_CREDITS.md').read_bytes()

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
                 (f'docs/{VERSION}-GRAVES-AND-MOURNING.md', f'{VERSION}-GRAVES-AND-MOURNING.md')]:
    shutil.copy2(ROOT / src, RELEASE / dst)
EVIDENCE.mkdir(parents=True, exist_ok=True)
for name in ['queue', 'build', 'package', 'handbook', 'installer-tests', 'audio', 'audio-verify']:
    shutil.copy2(ROOT / f'build/0183-{name}.log', EVIDENCE / f'0183-{name}.log')
for role, review in reviews.items():
    (EVIDENCE / role).mkdir(exist_ok=True)
    for name in ['instance-smoke.log', 'smoke-launch.json']:
        shutil.copy2(review / name, EVIDENCE / role / name)
manifest = dict(version=VERSION, jar=str(outputs[0]), sha256=sha(outputs[0]),
                handbook=str(outputs[1]), handbook_sha256=sha(outputs[1]),
                source_archive=str(outputs[2]), source_sha256=sha(outputs[2]),
                required_tests_passed=63, installer_tests_passed=6, installation_status='built',
                evidence=str(EVIDENCE), client_reviews={role: str(path) for role, path in reviews.items()},
                checks=['Per-town funeral queue waits for all appointments and recording',
                        'Independent 500-tick visits; cancellation and save/reload',
                        'Two real clients: one recording per grave, original pitch, positional attenuation',
                        'Audio continues after visitors; independent cancellation after last visitor and during fade',
                        '40-second natural playback; supplied Ogg and credit unchanged'],
                limitations=['Disposable controlled worlds; full legacy suite not rerun',
                             'Reload preserves queue window without replaying an already-started recording'])
(RELEASE / f'{VERSION}-manifest.json').write_text(json.dumps(manifest, indent=2)+'\n', encoding='utf-8')
print(json.dumps(manifest, indent=2))
