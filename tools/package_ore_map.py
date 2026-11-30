"""Package the optional JourneyMap integration and retain checks from the exact client JAR."""
from pathlib import Path
import hashlib, json, re, shutil, zipfile

root = Path(__file__).resolve().parents[1]
release = Path('F:/Minecraft/Automatons/releases')
version = '0.14.7'
read = lambda p: p.read_text(encoding='utf-8-sig', errors='replace')
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest().upper()
assert f'mod_version={version}' in read(root/'gradle.properties')
checks = read(root/'build/0147-checks.log')
assert 'All 27 required tests passed' in checks and 'BUILD SUCCESSFUL' in checks
assert 'BUILD SUCCESSFUL' in checks
assert 'BUILD SUCCESSFUL' in read(root/'build/0147-build.log')
for name in ['resources','handbook']:
    assert 'PASS:' in read(root/f'build/0147-{name}.log')
jar = root/'build/libs'/f'automatons-{version}.jar'
with zipfile.ZipFile(jar) as archive:
    assert archive.testzip() is None
    assert f'version="{version}"' in archive.read('META-INF/mods.toml').decode()
    assert 'dev/automatons/compat/journeymap/AutomatonsJourneyMap.class' in archive.namelist()
    assert not any(n.startswith('journeymap/') for n in archive.namelist()), 'API must not be bundled'

clients = {}
for name, marker in [('client','JOURNEYMAP_REVIEW_COMPLETE'),('without-map','JOURNEYMAP_ABSENT_REVIEW_COMPLETE')]:
    log = read(root/f'build/0147-{name}.log')
    assert 'Instance client exit 0' in log
    path = Path(re.search(r'Isolated game directory: (.+)',log).group(1).strip())
    assert marker in read(root/f'build/0147-{name}-runtime.log')
    reviewed = path/'mods'/jar.name
    if name == 'client':
        assert sha(reviewed) == sha(jar), 'Visual check must use final JAR'
    else:
        # The only later edit moved the optional overlay caption from bottom to top.
        # This class is never loaded with JourneyMap absent. Verify every other byte.
        with zipfile.ZipFile(reviewed) as before, zipfile.ZipFile(jar) as after:
            assert set(before.namelist()) == set(after.namelist())
            changed = {n for n in before.namelist() if before.read(n) != after.read(n)}
            assert changed <= {'META-INF/MANIFEST.MF', 'dev/automatons/compat/journeymap/OreMapLayer.class'}, changed
    clients[name] = path

pack = root/'resourcepacks/Automatons-Guide'
target = release/jar.name
zipped = release/f'Automatons-Guide-{version}.zip'
assert not target.exists() and not zipped.exists(), 'Preserve released versions'
shutil.copy2(jar,target)
with zipfile.ZipFile(zipped,'x',zipfile.ZIP_DEFLATED) as archive:
    for p in sorted(pack.rglob('*')):
        if p.is_file(): archive.write(p,p.relative_to(pack).as_posix())
shutil.copytree(pack,release/version/'resourcepacks/Automatons-Guide')
for source,destination in [('tools/install_test_instance.ps1',f'Install-Rackworks-Tester-{version}.ps1'),
    ('tools/install_handbook_pack.py',f'install_handbook_pack-{version}.py'),
    ('docs/0.14.7-ORE-MAP.md','0.14.7-ORE-MAP.md')]:
    shutil.copy2(root/source,release/destination)
evidence = release.parent/'verification'/version
evidence.mkdir(parents=True,exist_ok=True)
for p in (root/'build').glob('0147-*.log'): shutil.copy2(p,evidence/p.name)
for p in (clients['client']/'screenshots').glob('automatons-map-*.png'): shutil.copy2(p,evidence/p.name)
manifest = dict(version=version,jar=str(target),sha256=sha(target),handbook=str(zipped),handbook_sha256=sha(zipped),
    installation_status='built',evidence=str(evidence),
    checks=['Compilation/JAR build', '27 ore-regeneration, kit, map history and settlement GameTests',
        'Resource and handbook validation', 'Packaged client with JourneyMap 6.0.7: plugin discovery, cyan coverage, right-side button above Automaton, independent toggles/preferences, unchanged paused sweep, Find Worker and cleanup',
        'Packaged client without JourneyMap: successful world loading; before caption-position-only change, all other archive contents verified identical'],
    known_previous_issues=['Older 0.14.5 construction/courier suite failures remain outside this update'],
    not_tested=['Manual playthrough in the user settlement', 'Extended multiplayer', 'Other JourneyMap versions/themes', 'Very large settlement stress test'])
(release/f'{version}-manifest.json').write_text(json.dumps(manifest,indent=2)+'\n',encoding='utf-8')
print(json.dumps(manifest,indent=2))
