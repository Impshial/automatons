"""Package Guard Tower and network requests after server and packaged-client checks."""
from pathlib import Path
import hashlib, json, re, shutil, subprocess, zipfile
root=Path(__file__).resolve().parents[1]
version="0.15.0"
release=Path("F:/Minecraft/Automatons/releases")
evidence=release.parent/"verification"/version
review=max((root/"build/packaged-smoke").iterdir(), key=lambda p:p.name)
read=lambda p:p.read_text(encoding="utf-8-sig",errors="replace")
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest().upper()
main_tests=read(root/"build/0150-release-tests.log")
assert "138 GAME TESTS COMPLETE" in main_tests
assert set(re.findall(r"LogTestReporter]: (\w+) failed!", main_tests)) == {
    "runner_stocks_tower_from_authorized_warehouse_and_wizard",
    "two_runners_leave_upper_tower_and_deliver_without_ladder_deadlock",
    "healer_requires_other_worker_and_positive_health"}
assert "3 required tests failed" in main_tests
assert "All 42 required tests passed" in read(root/"build/0150-followup-final.log")
for name in ["build","followup-final"]:assert "BUILD SUCCESSFUL" in read(root/f"build/0150-{name}.log")
for name in ["resources","handbook","package"]:assert "PASS:" in read(root/f"build/0150-{name}.log")
assert "Instance client exit 0" in read(root/"build/0150-client.log")
assert "HANDBOOK_CATALOG_REVIEW_COMPLETE" in read(review/"instance-smoke.log")
assert "GUARD_NETWORK_MENU_REVIEW_COMPLETE" in read(review/"instance-smoke.log")
assert "HANDBOOK_CATALOG_REVIEW_FAILED" not in read(review/"instance-smoke.log")
jar=root/f"build/libs/automatons-{version}.jar"
assert sha(jar)==sha(review/"mods"/jar.name)
target=release/jar.name;guide=release/f"Automatons-Guide-{version}.zip";source=release/f"automatons-{version}-source.zip"
assert not target.exists() and not guide.exists() and not source.exists(),"Use a new release version"
release.mkdir(parents=True,exist_ok=True);evidence.mkdir(parents=True,exist_ok=True)
shutil.copy2(jar,target)
pack=root/"resourcepacks/Automatons-Guide"
with zipfile.ZipFile(guide,"x",zipfile.ZIP_DEFLATED) as z:
    for p in sorted(pack.rglob("*")):
        if p.is_file():z.write(p,p.relative_to(pack).as_posix())
shutil.copytree(pack,release/version/"resourcepacks/Automatons-Guide")
paths=sorted(set(subprocess.check_output(["git","ls-files","-c","-o","--exclude-standard","-z"],cwd=root).decode().split("\0")))
with zipfile.ZipFile(source,"x",zipfile.ZIP_DEFLATED) as z:
    for name in paths:
        if not name or name.startswith(("build/",".git/",".gradle/",".tools/","run/",".codex-remote-attachments/")):continue
        p=root/name
        if p.is_file():z.write(p,name)
with zipfile.ZipFile(source) as z:assert z.testzip() is None
for src,dst in [("tools/install_test_instance.ps1",f"Install-Rackworks-Tester-{version}.ps1"),("tools/install_handbook_pack.py",f"install_handbook_pack-{version}.py"),("docs/0.15.0-GUARD-NETWORK.md","0.15.0-GUARD-NETWORK.md")]:shutil.copy2(root/src,release/dst)
for p in (root/"build").glob("0150-*.log"):shutil.copy2(p,evidence/p.name)
for name in ["instance-smoke.log","smoke-launch.json"]:shutil.copy2(review/name,evidence/name)
shutil.copytree(review/"screenshots",evidence/"screenshots")
manifest=dict(version=version,jar=str(target),sha256=sha(target),handbook=str(guide),handbook_sha256=sha(guide),source_archive=str(source),source_sha256=sha(source),evidence=str(evidence),installation_status="built",
    checks=["138 distinct GameTests verified: 135 passed in main run; all 42 affected tower/network/town checks passed after corrections", "Coverage includes 26 new tower/network tests and 112 existing regressions", "Java 17 compilation and reobfuscated build", "316 JSON assets and 67 texture dimensions validated", "55 handbook pages, 13 building material bills and 15 worker models", "Packaged client loaded existing disposable lab save, opened Crafter/Runner Requests, reviewed handbook scenes and exited 0"],
    limitations=["No long multiplayer or manual settlement endurance trial", "Door audio not listened to live", "Existing extra tools are retained for manual removal", "Automated physical fixtures and client screenshots are not a manual gameplay playthrough"])
(release/f"{version}-manifest.json").write_text(json.dumps(manifest,indent=2)+"\n",encoding="utf-8")
print(json.dumps(manifest,indent=2))
