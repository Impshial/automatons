"""Package the focused reconstruction/performance patch without claiming a new visual review."""
from pathlib import Path
import hashlib
import json
import re
import shutil
import zipfile

root = Path(__file__).resolve().parents[1]
release = Path('F:/Minecraft/Automatons/releases')
version = re.search(r'(?m)^mod_version=(.+)$', (root/'gradle.properties').read_text()).group(1).strip()
assert version == '0.13.1'
log = (root/'build/rebuild-final-verification.log').read_text(encoding='utf-8-sig', errors='replace')
assert 'All 22 required tests passed' in log and 'BUILD SUCCESSFUL' in log
route_log = (root/'build/rebuild-route-verification.log').read_text(encoding='utf-8-sig', errors='replace')
assert 'All 3 required tests passed' in route_log and 'BUILD SUCCESSFUL' in route_log
for name in ['rebuild-handbook.log', 'rebuild-resources.log']:
    assert 'PASS:' in (root/'build'/name).read_text(encoding='utf-8-sig')
jar = root/'build/libs'/f'automatons-{version}.jar'
target = release/jar.name
assert not target.exists(), 'Do not overwrite a published release'
sha = lambda path: hashlib.sha256(path.read_bytes()).hexdigest().upper()
shutil.copy2(jar, target)
pack = root/'resourcepacks/Automatons-Guide'
pack_zip = release/f'Automatons-Guide-{version}.zip'
with zipfile.ZipFile(pack_zip, 'x', zipfile.ZIP_DEFLATED) as archive:
    for file in sorted(pack.rglob('*')):
        if file.is_file(): archive.write(file, file.relative_to(pack).as_posix())
with zipfile.ZipFile(pack_zip) as archive:
    assert archive.testzip() is None
shutil.copytree(pack, release/version/'resourcepacks/Automatons-Guide')
shutil.copy2(root/'tools/install_test_instance.ps1', release/f'Install-Rackworks-Tester-{version}.ps1')
shutil.copy2(root/'tools/install_handbook_pack.py', release/f'install_handbook_pack-{version}.py')
shutil.copy2(root/'docs/0.13.1-REBUILD-AND-PERFORMANCE.md', release/'0.13.1-REBUILD-AND-PERFORMANCE.md')
evidence = release.parent/'verification'/version
evidence.mkdir(parents=True, exist_ok=True)
for name in ['rebuild-final-verification.log', 'rebuild-route-verification.log', 'rebuild-handbook.log', 'rebuild-resources.log',
             'live-lag-summary.txt', 'live-lag-thread.txt', 'live-lag-deep-0130.jfr',
             'live-crash-windows.txt', 'quarry-save-crash-0120.txt']:
    shutil.copy2(root/'build'/name, evidence/name)
manifest = {'version': version, 'jar': str(target), 'sha256': sha(target),
            'handbook': str(pack_zip), 'handbook_sha256': sha(pack_zip),
            'focused_tests': 22, 'installation_status': 'built', 'evidence': str(evidence),
            'final_change_recheck': 'All 3 movement tests rerun after the final idle-route retention correction; included in the 22 distinct checks.',
            'remaining_issue': 'Native Java exit 0xC0000374 on 0.13.0 has no identified cause; this patch fixes the separately reproduced MinePlan save crash.',
            'not_tested': ['Post-update performance in the current user world', 'Dedicated multiplayer',
                           'Third-party shaders/protection plugins', 'Full profession playthroughs']}
(release/f'{version}-manifest.json').write_text(json.dumps(manifest, indent=2)+'\n')
print(json.dumps(manifest, indent=2))
