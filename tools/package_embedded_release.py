"""Archive the tested JAR and its exact Git source. The handbook ships in the JAR."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
import subprocess
import zipfile

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("destination", type=Path)
args = parser.parse_args()
version = re.search(r"(?m)^mod_version=(.+)$", (root / "gradle.properties").read_text())[1].strip()
jar = root / "build/libs" / f"automatons-{version}.jar"
dist = root / "build/distributions"
dist.mkdir(exist_ok=True)
release = args.destination.resolve()
release.mkdir(parents=True, exist_ok=True)

def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest().upper()

def publish(source, filename):
    target = release / filename
    if not target.exists():
        shutil.copy2(source, target)
    if digest(target) != digest(source):
        raise RuntimeError(f"Different artifact already exists at {target}")
    return target

subprocess.run(["git", "diff", "--quiet", "HEAD", "--", "src", "build.gradle", "gradle.properties", "tools"], cwd=root, check=True)
subprocess.run(["python", "tools/verify_machine_package.py"], cwd=root, check=True)
commit = subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=root, text=True).strip()
src = dist / f"automatons-{version}-source.zip"
subprocess.run(["git", "archive", "--format=zip", f"--output={src}", commit], cwd=root, check=True)
with zipfile.ZipFile(src) as archive:
    assert archive.comment.decode() == commit and archive.testzip() is None
files = [publish(jar, jar.name), publish(src, src.name),
         publish(root / "tools/install_test_instance.ps1", f"Install-Rackworks-Tester-{version}.ps1")]
manifest = dist / f"{version}-manifest.json"
hashes = {file.name: digest(file) for file in files}
manifest.write_text(json.dumps(dict(version=version, commit=commit, handbook="embedded", sha256=hashes), indent=2)+"\n", encoding="utf-8")
publish(manifest, manifest.name)
index = release / "SHA256.txt"
existing = index.read_text(encoding="utf-8-sig").splitlines() if index.exists() else []
entries = []
for name, checksum in hashes.items():
    matching = [line for line in existing if line.endswith("  "+name)]
    line = f"{checksum}  {name}"
    if matching and matching != [line]:
        raise RuntimeError(f"Conflicting hash for {name}")
    if not matching:
        entries.append(line)
if entries:
    prefix = b"" if not index.exists() or index.read_bytes().endswith(b"\n") else b"\n"
    with index.open("ab") as out:
        out.write(prefix + ("\n".join(entries)+"\n").encode("ascii"))
print(f"Archived {version} at {release}, commit {commit}")
