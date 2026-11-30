"""Package worker fixes after focused server and packaged-client checks."""
from pathlib import Path
import hashlib, json, shutil, subprocess, zipfile
root=Path(__file__).resolve().parents[1]
version="0.14.13"
release=Path("F:/Minecraft/Automatons/releases")
evidence=release.parent/"verification"/version
review=root/"build/packaged-smoke/20261129-232147"
read=lambda p:p.read_text(encoding="utf-8-sig",errors="replace")
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest().upper()
assert "All 52 required tests passed" in read(root/"build/01413-regression.log")
for name in ["regression","build"]:assert "BUILD SUCCESSFUL" in read(root/f"build/01413-{name}.log")
for name in ["resources","handbook","package"]:assert "PASS:" in read(root/f"build/01413-{name}.log")
assert "Instance client exit 0" in read(root/"build/01413-client.log")
assert "HANDBOOK_CATALOG_REVIEW_COMPLETE" in read(review/"instance-smoke.log")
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
for src,dst in [("tools/install_test_instance.ps1",f"Install-Rackworks-Tester-{version}.ps1"),("tools/install_handbook_pack.py",f"install_handbook_pack-{version}.py"),("docs/0.14.13-WORKER-FIXES.md","0.14.13-WORKER-FIXES.md")]:shutil.copy2(root/src,release/dst)
for p in (root/"build").glob("01413-*.log"):shutil.copy2(p,evidence/p.name)
for name in ["instance-smoke.log","smoke-launch.json"]:shutil.copy2(review/name,evidence/name)
shutil.copytree(review/"screenshots",evidence/"screenshots")
manifest=dict(version=version,jar=str(target),sha256=sha(target),handbook=str(guide),handbook_sha256=sha(guide),source_archive=str(source),source_sha256=sha(source),evidence=str(evidence),installation_status="built",
    checks=["52 focused Forge GameTests passed","Java 17 compilation and reobfuscated build","298 JSON resources; 67 texture dimensions; all profession geometry","54 handbook pages and 409 packaged resources validated","Packaged client loaded existing disposable lab save, checked 12 runtime material bills and 15 worker models, captured handbook catalog and exited 0","Revised fishing foundation and cost table visually inspected"],
    limitations=["No long multiplayer or manual gameplay trial","Crowded door audio not listened to live","Previously misclassified trees retain protection and need regrowing; existing duplicate equipment is preserved","Previously reported older full worksite suite failures were not rerun"])
(release/f"{version}-manifest.json").write_text(json.dumps(manifest,indent=2)+"\n",encoding="utf-8")
print(json.dumps(manifest,indent=2))
