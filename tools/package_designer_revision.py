"""Release 0.16.1 only after focused tests and both packaged-world review passes."""
from pathlib import Path
import hashlib,json,shutil,subprocess,zipfile
ROOT=Path(__file__).resolve().parents[1]
VERSION="0.16.1"
RELEASE=Path("F:/Minecraft/Automatons/releases")
EVIDENCE=RELEASE.parent/"verification"/VERSION
read=lambda p:p.read_text(encoding="utf-8-sig",errors="replace")
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest().upper()
checks=read(ROOT/"build/0161-final-checks.log")
assert "All 34 required tests passed" in checks and "BUILD SUCCESSFUL" in checks
assert "BUILD SUCCESSFUL" in read(ROOT/"build/0161-build.log")
for name in ["resources","outfits","shapes","handbook","package"]:
    text=read(ROOT/f"build/0161-{name}.log")
    assert "PASS:" in text and "Traceback" not in text,name
jar=ROOT/f"build/libs/automatons-{VERSION}.jar"
reviews=[]
for flag in ["--character-review","--character-reload"]:
    candidates=[]
    for p in (ROOT/"build/packaged-smoke").iterdir():
        if not (p/"smoke-launch.json").exists() or not (p/"instance-smoke.log").exists():continue
        launch=json.loads(read(p/"smoke-launch.json"));log=read(p/"instance-smoke.log")
        if launch.get("version")==VERSION and flag in launch.get("options",[]) and "CHARACTER_DESIGNER_REVIEW_COMPLETE" in log and "CHARACTER_DESIGNER_REVIEW_FAILED" not in log:
            if sha(p/"mods"/jar.name)==sha(jar):candidates.append(p)
    assert candidates,flag+" has no successful review for this JAR"
    reviews.append(max(candidates,key=lambda p:p.name))
outputs=[RELEASE/jar.name,RELEASE/f"Automatons-Guide-{VERSION}.zip",RELEASE/f"automatons-{VERSION}-source.zip"]
assert not any(p.exists() for p in outputs),"Do not overwrite an issued release"
RELEASE.mkdir(parents=True,exist_ok=True);EVIDENCE.mkdir(parents=True,exist_ok=True)
shutil.copy2(jar,outputs[0]);pack=ROOT/"resourcepacks/Automatons-Guide"
with zipfile.ZipFile(outputs[1],"x",zipfile.ZIP_DEFLATED) as archive:
    for p in sorted(pack.rglob("*")):
        if p.is_file():archive.write(p,p.relative_to(pack).as_posix())
shutil.copytree(pack,RELEASE/VERSION/"resourcepacks/Automatons-Guide")
paths=set(subprocess.check_output(["git","ls-files","-c","-o","--exclude-standard","-z"],cwd=ROOT).decode().split("\0"))
with zipfile.ZipFile(outputs[2],"x",zipfile.ZIP_DEFLATED) as archive:
    for name in sorted(paths):
        if not name or name.startswith(("build/",".git/",".gradle/",".tools/","run/",".codex-remote-attachments/")):continue
        p=ROOT/name
        if p.is_file():archive.write(p,name)
with zipfile.ZipFile(outputs[2]) as archive:assert archive.testzip() is None
for src,dst in [("tools/install_test_instance.ps1",f"Install-Rackworks-Tester-{VERSION}.ps1"),("tools/install_handbook_pack.py",f"install_handbook_pack-{VERSION}.py"),(f"docs/{VERSION}-DESIGNER-REVISION.md",f"{VERSION}-DESIGNER-REVISION.md")]:shutil.copy2(ROOT/src,RELEASE/dst)
for p in (ROOT/"build").glob("0161-*.log"):shutil.copy2(p,EVIDENCE/p.name)
for p in reviews:
    folder=EVIDENCE/p.name;folder.mkdir()
    for name in ["instance-smoke.log","smoke-launch.json","character-original.dat"]:
        if (p/name).exists():shutil.copy2(p/name,folder/name)
    shutil.copytree(p/"screenshots",folder/"screenshots")
manifest=dict(version=VERSION,jar=str(outputs[0]),sha256=sha(outputs[0]),handbook=str(outputs[1]),handbook_sha256=sha(outputs[1]),source_archive=str(outputs[2]),source_sha256=sha(outputs[2]),evidence=str(EVIDENCE),installation_status="built",
    checks=["34 focused GameTests", "Java 17 compilation and reobfuscated build", "Resources, outfits, body geometry and external handbook validation", "Packaged full-modset client: crafting, Save, Reset, Cancel and actual world reload", "Fixed eye styles, reverse cycling, Round openings and disabled controls", "Name/current/original transfer to deployed worker and clothing edit pause release"],
    limitations=["Scripted client checks are not a manual gameplay playthrough", "GUI click sound uses the standard event; no listening check", "No new two-client live session or extended settlement trial"])
(RELEASE/f"{VERSION}-manifest.json").write_text(json.dumps(manifest,indent=2)+"\n",encoding="utf-8")
print(json.dumps(manifest,indent=2))
