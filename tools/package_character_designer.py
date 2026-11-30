"""Package the Character Designer after server, resource and packaged-client checks."""
from pathlib import Path
import hashlib, json, re, shutil, subprocess, zipfile
root=Path(__file__).resolve().parents[1]
version="0.16.0"
release=Path("F:/Minecraft/Automatons/releases")
evidence=release.parent/"verification"/version
review=max((root/"build/packaged-smoke").iterdir(), key=lambda p:p.name)
read=lambda p:p.read_text(encoding="utf-8-sig",errors="replace")
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest().upper()
assert "All 31 required tests passed" in read(root/"build/0160-tests-final.log")
for name in ["build"]:assert "BUILD SUCCESSFUL" in read(root/f"build/0160-{name}.log")
for name in ["resources","outfits","shapes","handbook","package"]:assert "PASS:" in read(root/f"build/0160-{name}.log")
assert "Instance client exit 0" in read(root/"build/0160-client-final.log")
reviews=[p for p in (root/"build/packaged-smoke").iterdir() if (p/"instance-smoke.log").exists() and "CHARACTER_DESIGNER_REVIEW_COMPLETE" in read(p/"instance-smoke.log")]
review=max(reviews,key=lambda p:p.name)
assert "CHARACTER_DESIGNER_REVIEW_FAILED" not in read(review/"instance-smoke.log")
network=[]
for p in (root/"build/packaged-smoke").iterdir():
    if not (p/"smoke-launch.json").exists() or not (p/"instance-smoke.log").exists(): continue
    options=json.loads(read(p/"smoke-launch.json")).get("options",[])
    if "--character-network" in options and "OUTFIT_REVIEW_COMPLETE" in read(p/"instance-smoke.log"):network.append(p)
assert any("OUTFIT_TWO_CLIENTS_LATE_JOIN_AND_JOB_CHANGE_PASS" in read(p/"instance-smoke.log") for p in network)
assert any("OUTFIT_OBSERVER_PASS restored" in read(p/"instance-smoke.log") for p in network)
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
for src,dst in [("tools/install_test_instance.ps1",f"Install-Rackworks-Tester-{version}.ps1"),("tools/install_handbook_pack.py",f"install_handbook_pack-{version}.py"),("docs/0.16.0-CHARACTER-DESIGNER.md","0.16.0-CHARACTER-DESIGNER.md")]:shutil.copy2(root/src,release/dst)
for p in (root/"build").glob("0160-*.log"):shutil.copy2(p,evidence/p.name)
for name in ["instance-smoke.log","smoke-launch.json"]:shutil.copy2(review/name,evidence/name)
shutil.copytree(review/"screenshots",evidence/"screenshots")
for p in network:
    folder=evidence/"network"/p.name;folder.mkdir(parents=True,exist_ok=True)
    for name in ["instance-smoke.log","smoke-launch.json","outfit-expectations.json"]:
        if (p/name).exists():shutil.copy2(p/name,folder/name)
    if (p/"screenshots").exists():shutil.copytree(p/"screenshots",folder/"screenshots")
manifest=dict(version=version,jar=str(target),sha256=sha(target),handbook=str(guide),handbook_sha256=sha(guide),source_archive=str(source),source_sha256=sha(source),evidence=str(evidence),installation_status="built",
    checks=["31 focused GameTests passed in a fresh world", "Java 17 compilation and reobfuscated build", "Assets, outfit palettes, nine fitted body frames and handbook validated", "Both real editor menus, Save, pickup and deployment verified by packaged client", "Front, side, three-quarter, hammer animation and all ordinary uniform comparisons captured", "Two live clients matched 21 saved appearances and uniforms on late join and profession changes"],
    limitations=["No long manual settlement endurance trial", "No manual helmeted ladder animation or visual doorway clothing-clearance review", "Automated physical fixtures and scripted client captures are not a manual gameplay playthrough"])
(release/f"{version}-manifest.json").write_text(json.dumps(manifest,indent=2)+"\n",encoding="utf-8")
print(json.dumps(manifest,indent=2))
