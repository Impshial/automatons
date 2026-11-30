# Courtyard and worker update — 0.11.0

New Luminariton sites use the versioned layout in
`reference/courtyard-0.11.0/manifests/luminariton_tower_courtyard.json`.
The matching editable schematic and native structure are in its `schematics/`
and `structures/` directories. `materials.json` is the matching bill;
`previews/courtyard-plan.png` plots the exact surface roles and production coverage.
`tools/author_courtyard.py` regenerates them from the retained tower and explicit masks.
`tools/import_expansion.py` validates all native cells against their manifests and
copies the versioned source to `src/main/resources/data/automatons/buildings/`
and `structures/expansion/`. Completed old sites retain blueprint version 3 and
`luminariton_tower_courtyard_v1.json`; there is no automatic demolition or migration.

The courtyard has 222 path cells, 288 grass cells, 12 Collector cells, 82 perimeter
walls and a 21-cell fountain footprint. Ten further path cells and six wall returns
connect to the unchanged raised tower. The fountain uses 36 Stone Bricks and one
Water Bucket, returned as an empty Bucket after placement. Masonry must finish
before water is released. The service point is the dry path at courtyard M17.

There are at most 614 missing soil cells, including support beneath walls and
Collectors. Existing Dirt, Grass Blocks and Dirt Paths reduce the actual Dirt
requirement. The Build List distinguishes supplied Dirt from Hammer work: 232 path
conversions and 288 garden cells. Grass Blocks and Dirt Path items are never requested.
Builders clear obstructions first, then perform paid terrain work and construction
at four ticks per action. An existing finished conversion costs nothing on retry.

Whole-tree clearing preflights the bounded natural trunk, branches and exclusive
canopy. Structural wood, another reservation, protection, unavailable chunks and
ambiguous extents stop it with block coordinates. Its remaining task survives reload.
The ordinary clearing volume remains 16 blocks above the Totem; only the identified
intersecting tree may extend beyond that volume. Builders use stable ground for
overhead clearing and no longer request climbing stock. Prior supports are recovered.
The later player request supersedes the original prompt's climbing requirement.

Collectors retain their existing world-space -1..+2 scan and energy balance.
Exactly 180 grass cells are production planting positions in every rotation;
all 288 garden cells remain protected even when empty. The other 108 cells are
landscape or player decoration, not extra automatic flower demand.

The verified vanilla planting candidates are Dandelion, Poppy, Blue Orchid,
Allium, Azure Bluet, Red Tulip, Orange Tulip, White Tulip, Pink Tulip, Oxeye Daisy,
Cornflower, Lily of the Valley, Torchflower, Sunflower, Lilac, Rose Bush, Peony,
Pitcher Plant and Pink Petals. Wither Roses, saplings, tree-producing stock,
azaleas and leaves are excluded. Dead vegetation still drops nothing.

Compatibility uses the intersection of `minecraft:small_flowers`,
`minecraft:tall_flowers`, Pink Petals or `automatons:planting_flowers` with the
existing `automatons:magica/flowers` source tag and actual source rules.
`automatons:planting_excluded` can exclude unsafe plants. A normal BlockItem needs
no mapping. A non-BlockItem implementing Forge IPlantable needs an explicit
`data/<namespace>/automatons_planting/<name>.json` mapping, for example:

```json
{"item":"example:flower_seeds","block":"example:flower","optional":true}
```

The returned plant must match that block, survive there, and already be an eligible
Lumina flower. Neither a planting mapping nor an inclusion override grants energy.
Optional mappings with absent registrations are ignored. Existing datapacks remain
the authority for source eligibility. Test-only fixture registrations are gated by
`automatons.plantingTests` and are not registered during ordinary play.

Routine Runnerton collections wait for at least two eligible items. A stack-sized
batch can leave immediately; smaller batches wait ten seconds (or leave when the
source has no free storage slots). An explicit supply request can depart for one
item. At pickup they load eligible mixed output that fits both cargo and destination,
leaving local reserves and other couriers' claims intact. Freight persists with
the parcel and remains real cargo throughout delivery.

Construction deliveries share the project's remaining bill: real chest stock,
the Builder's carried load and all incoming courier reservations count once.
The Builder uses its Shed first. Runnertons bring shortages from other network
storage directly to the placed construction chest while building continues.
Late Shed stock cannot make the Builder duplicate a reserved load. Reservations
survive reload; canceled projects do not inherit another project's shipment.

Huntertons roam a six-chunk (96-block) radius around the home pedestal and name
their prey in the status. Passive Animal implementations from mods follow the
same eligibility rules as vanilla food animals; pets, babies and managed ranch
livestock remain protected. Camouflage reduces hostile acquisition visibility by 25%, without dropping an existing target. Automatons can shelter in nearby enclosed buildings with reachable wooden doors, including ordinary player-built houses. Doorless outdoor sites do not count as shelter. Hostiles within 16 blocks outside keep the entrance closed, including after line of sight is lost; routine navigation cannot reopen it into danger.

A Tank placed on a Collector receives up to 5 mB each server tick, the same rate
as bottle filling, until the Collector empties or the Tank fills. An incompatible
Tank is not mixed. Wand packing drops a Tank item retaining its fluid data on the
ground. Ordinary breaking keeps the existing spill behavior. Standalone Tanks use
non-overlapping purple solid rails/posts and inset glass panels with native UV scale.

See `VERIFICATION.md` for the release's actual test and installation evidence.
