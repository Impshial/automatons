"""Package the verified 0.16.2 working tree through the established release layout."""
from pathlib import Path
import hashlib
import json
import re
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = "0.16.2"
RELEASE = Path("F:/Minecraft/Automatons/releases")
EVIDENCE = RELEASE.parent / "verification" / VERSION
read = lambda p: p.read_text(encoding="utf-8-sig", errors="replace")
sha = lambda p: hashlib.sha256(p.read_bytes()).hexdigest().upper()

def same_elevator_runtime(reviewed, final):
    # Only the opt-in Runner fixture changed after the elevator client review.
    with zipfile.ZipFile(reviewed) as before, zipfile.ZipFile(final) as after:
        names = set(before.namelist()) | set(after.namelist())
        changed = {name for name in names if name not in before.namelist()
                   or name not in after.namelist() or before.read(name) != after.read(name)}
        return changed <= {'META-INF/MANIFEST.MF', 'dev/automatons/client/RunningVisualSmoke.class'}

checks = read(ROOT / "build/0162-final-tests.log")
passed = re.search(r"All (\d+) required tests passed", checks)
assert passed and "BUILD SUCCESSFUL" in checks, "Regression suite has not passed"
# Forge 1.20.1 prints the total test count in that line, including optional failures.
optional = re.search(r"(\d+) optional tests failed", checks)
optional_failed = int(optional[1]) if optional else 0
passed_count = int(passed[1]) - optional_failed
assert "BUILD SUCCESSFUL" in read(ROOT / "build/0162-build.log")
for name in ["resources", "handbook", "package"]:
    log = read(ROOT / f"build/0162-{name}.log")
    assert "PASS:" in log and "Traceback" not in log, name
jar = ROOT / f"build/libs/automatons-{VERSION}.jar"
reviews = []
elevator_reviews = []
for path in (ROOT / "build/packaged-smoke").iterdir():
    if not (path / "smoke-launch.json").exists() or not (path / "instance-smoke.log").exists():
        continue
    launch = json.loads(read(path / "smoke-launch.json"))
    log = read(path / "instance-smoke.log")
    if launch.get("version") == VERSION and "AUTOMATONS_RUNNING_VISUAL_COMPLETE" in log:
        if ("AUTOMATONS_RUNNING_PASSAGE door=true corner=true physicalHandoff=true" in log
                and "AUTOMATONS_RUNNING_PASSAGE_FAILED" not in log
                and sha(path / "mods" / jar.name) == sha(jar)):
            reviews.append(path)
    if launch.get("version") == VERSION and "QUARRY_ELEVATOR_REVIEW_COMPLETE" in log:
        if "QUARRY_ELEVATOR_REVIEW_FAILED" not in log and same_elevator_runtime(path / "mods" / jar.name, jar):
            elevator_reviews.append(path)
assert reviews, "Packaged Runner door/travel review has not passed for this JAR"
review = max(reviews, key=lambda path: path.name)
assert elevator_reviews, "Packaged elevator client review has not passed for this JAR"
elevator_review = max(elevator_reviews, key=lambda path: path.name)
outputs = [RELEASE / jar.name, RELEASE / f"Automatons-Guide-{VERSION}.zip",
           RELEASE / f"automatons-{VERSION}-source.zip"]
assert not any(path.exists() for path in outputs), "Do not overwrite an issued release"
RELEASE.mkdir(parents=True, exist_ok=True)
EVIDENCE.mkdir(parents=True, exist_ok=True)
shutil.copy2(jar, outputs[0])
pack = ROOT / "resourcepacks/Automatons-Guide"
with zipfile.ZipFile(outputs[1], "x", zipfile.ZIP_DEFLATED) as archive:
    for path in sorted(pack.rglob("*")):
        if path.is_file():
            archive.write(path, path.relative_to(pack).as_posix())
shutil.copytree(pack, RELEASE / VERSION / "resourcepacks/Automatons-Guide")
paths = set(subprocess.check_output(
    ["git", "ls-files", "-c", "-o", "--exclude-standard", "-z"], cwd=ROOT).decode().split("\0"))
paths.update(p.relative_to(ROOT).as_posix() for p in pack.rglob("*") if p.is_file())
with zipfile.ZipFile(outputs[2], "x", zipfile.ZIP_DEFLATED) as archive:
    for name in sorted(paths):
        if not name or name.startswith(("build/", ".git/", ".gradle/", ".tools/", "run/", ".codex-remote-attachments/")):
            continue
        path = ROOT / name
        if path.is_file():
            archive.write(path, name)
with zipfile.ZipFile(outputs[2]) as archive:
    assert archive.testzip() is None
    assert "reference/quarry-elevator/Quarry_Elevator.schem" in archive.namelist()
for src, dst in [("tools/install_test_instance.ps1", f"Install-Rackworks-Tester-{VERSION}.ps1"),
                 ("tools/install_handbook_pack.py", f"install_handbook_pack-{VERSION}.py"),
                 (f"docs/{VERSION}-WORKER-COORDINATION.md", f"{VERSION}-WORKER-COORDINATION.md")]:
    shutil.copy2(ROOT / src, RELEASE / dst)
for path in (ROOT / "build").glob("0162-*.log"):
    shutil.copy2(path, EVIDENCE / path.name)
for review in [review, elevator_review]:
    destination = EVIDENCE / review.name
    destination.mkdir()
    for name in ["instance-smoke.log", "smoke-launch.json"]:
        shutil.copy2(review / name, destination / name)
    shutil.copytree(review / "screenshots", destination / "screenshots")
schematics = RELEASE / VERSION / "schematics"
schematics.mkdir(parents=True, exist_ok=True)
for filename in ["quarryton_surface.schem", "quarryton_surface.json"]:
    shutil.copy2(ROOT / "build/town-schematics" / filename, schematics / filename)
manifest = dict(version=VERSION, jar=str(outputs[0]), sha256=sha(outputs[0]),
                handbook=str(outputs[1]), handbook_sha256=sha(outputs[1]),
                source_archive=str(outputs[2]), source_sha256=sha(outputs[2]),
                evidence=str(EVIDENCE), installation_status="built",
                required_tests_passed=passed_count, optional_tests_failed=optional_failed,
                elevator_review_note="Runtime byte comparison permits only the later opt-in RunningVisualSmoke fixture and JAR manifest to differ",
                checks=["Construction, courier, shelter, quarry and movement GameTests",
                        "Resource and handbook validation; exact packaged resource agreement",
                        "Packaged full-modset client: Runner door passage and physical delivery",
                        "Packaged client: complete quarry and four elevator ride cases with foot contact"],
                limitations=["Scripted client checks are not a manual settlement playthrough",
                             "Optional legacy Minington missing-top-rung repair fixture fails; Minington access was retained",
                             "Earlier broad legacy suite: 116 passed, 30 failed; not a claim that all repository tests pass",
                             "No listening check or two-client multiplayer session",
                             "User's quarry world has not been modified or playtested"])
(RELEASE / f"{VERSION}-manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
print(json.dumps(manifest, indent=2))
