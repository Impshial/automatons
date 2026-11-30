"""Package the verified infuser, GUI and chest-side building update."""
from pathlib import Path
import hashlib, json, shutil, zipfile

root = Path(__file__).resolve().parents[1]
version = '0.13.3'
release = Path('F:/Minecraft/Automatons/releases')
assert f'mod_version={version}' in (root/'gradle.properties').read_text()
read_log = lambda name: (root/name).read_text(encoding='utf-8-sig', errors='replace')
assert 'All 6 required tests passed' in read_log('build/infusion-tests.log')
assert 'BUILD SUCCESSFUL' in read_log('build/infusion-final-build.log')
for name in ['infusion-handbook.log', 'infusion-resources.log']:
    assert 'PASS:' in read_log('build/'+name)
launch = read_log('build/infusion-final-visual-launch.log')
assert 'Instance client exit 0' in launch
visual_dir = Path(next(line.split(': ', 1)[1] for line in launch.splitlines() if line.startswith('Isolated game directory: ')))
assert 'INFUSION_UPDATE_VISUAL_COMPLETE' in (visual_dir/'instance-smoke.log').read_text(encoding='utf-8')
sha = lambda path: hashlib.sha256(path.read_bytes()).hexdigest().upper()
jar = root/'build/libs'/f'automatons-{version}.jar'
assert sha(jar) == json.loads((visual_dir/'smoke-launch.json').read_text())['jar_sha256']
with zipfile.ZipFile(jar) as archive:
    assert archive.testzip() is None
    assert f'version="{version}"' in archive.read('META-INF/mods.toml').decode()
    assert 'dev/automatons/client/InfusionFill.class' in archive.namelist()
target = release/jar.name
assert not target.exists(), 'Do not overwrite a published release'
shutil.copy2(jar, target)
pack = root/'resourcepacks/Automatons-Guide'
pack_zip = release/f'Automatons-Guide-{version}.zip'
with zipfile.ZipFile(pack_zip, 'x', zipfile.ZIP_DEFLATED) as archive:
    for file in sorted(pack.rglob('*')):
        if file.is_file(): archive.write(file, file.relative_to(pack).as_posix())
with zipfile.ZipFile(pack_zip) as archive: assert archive.testzip() is None
shutil.copytree(pack, release/version/'resourcepacks/Automatons-Guide')
for source, destination in [
    ('tools/install_test_instance.ps1', f'Install-Rackworks-Tester-{version}.ps1'),
    ('tools/install_handbook_pack.py', f'install_handbook_pack-{version}.py'),
    ('docs/0.13.3-INFUSION-AND-BUILDING.md', '0.13.3-INFUSION-AND-BUILDING.md')]:
    shutil.copy2(root/source, release/destination)
evidence = release.parent/'verification'/version
evidence.mkdir(parents=True, exist_ok=True)
for name in ['infusion-tests.log', 'infusion-final-build.log', 'infusion-handbook.log',
             'infusion-resources.log', 'infusion-final-visual-launch.log', 'oak-normalization.json']:
    shutil.copy2(root/'build'/name, evidence/name)
shutil.copy2(visual_dir/'instance-smoke.log', evidence/'visual-client.log')
for image in (visual_dir/'screenshots').glob('automatons-0133-*.png'):
    shutil.copy2(image, evidence/image.name)
manifest = dict(version=version, jar=str(target), sha256=sha(target), handbook=str(pack_zip),
    handbook_sha256=sha(pack_zip), focused_tests=6, installation_status='built', evidence=str(evidence),
    visual_review=str(visual_dir),
    not_tested=['Subjective audio loudness/timbre', 'Every complete building', 'Player live-world migration',
                'Dedicated multiplayer and third-party protection plugins'],
    remaining_issue='Earlier native Java crash remains unexplained.')
(release/f'{version}-manifest.json').write_text(json.dumps(manifest, indent=2)+'\n')
print(json.dumps(manifest, indent=2))
