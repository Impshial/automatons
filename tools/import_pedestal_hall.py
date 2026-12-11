"""Rebuild the Pedestal Hall using only block states from the original Sponge schematic."""
from pathlib import Path
import json
from import_worksites import decode
from author_handbook_catalog import costs

ROOT = Path(__file__).resolve().parents[1]
source = ROOT / "reference/worksites/pedestal_hall_final.schem"
hall = decode(source.read_bytes(), "automatons:pedestal")
assert hall["size"] == [12,12,12] and hall["anchor"] == [5,1,5] and not hall["frames"]
blocks = [b for b in hall["blocks"] if b["state"] != "minecraft:air"]
data = dict(version=4, size=hall["size"], anchor=hall["anchor"],
            features={"door": [5,1,1]}, blocks=blocks)
data["materials"] = costs(data)
assert data["materials"]["minecraft:oak_door"] == 4
assert data["materials"]["minecraft:flower_pot"] == 4
destination = ROOT / "src/main/resources/data/automatons/buildings/pedestal_hall.json"
destination.write_bytes((json.dumps(data, indent=2) + "\n").encode("utf-8"))
