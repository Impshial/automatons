---
navigation:
  title: "JourneyMap"
  parent: "network/index.md"
  position: 10
  icon: "minecraft:map"
---

# JourneyMap

With JourneyMap 6 installed, your map also shows your Automatons settlement. JourneyMap is optional; workers and the Town screen still work without it.

Open JourneyMap's fullscreen map and use the **Automaton On / Automaton Off** button on the right side to show or hide names. This also changes labels on the minimap. Icons and hover details stay visible, and your choice is remembered after restarting. It does not change nameplates above workers in the world.

## Icons and details

- **Automaton head:** a worker. Hover for name, profession, health, operating charge and current activity.
- **Core:** a home Pedestal.
- **Door:** a building's Totem. Hover for its name, profession and status.
- **Hammer:** an unfinished construction site, including paused projects.
- **Red tint and !:** a reported problem, missing tools, full storage, very low charge or serious injury. Hover for the available details.

Only your workers and buildings are included. Workers outside loaded chunks have dim icons and **[last known]** labels. Their position, health and activity may have changed since that record. Packed or destroyed workers disappear on the next update.

## Work areas

The fullscreen map shows **green work / scan ranges**, **purple reserved building plots**, **orange quarry excavation footprints**, and **red protected chunks**. Hover an outline for its meaning. These are overhead boundaries, not a promise that every block inside is reachable or safe. Building and quarry outlines rotate with the actual plan. Unfinished and paused building plots remain reserved.

Hunters, Operators and Guards have location markers but no fixed work-range outline. A Hunting Shed still has a reserved building plot.

## Find Worker

The Totem's **Workers → Find Worker** button keeps its normal 30-second world highlight and adds a large temporary marker to JourneyMap for 30 seconds. The temporary search label remains visible even with ordinary labels switched off. It does not teleport the worker or create a permanent waypoint.

Settlement information refreshes about every five seconds. Loaded worker positions refresh twice a second from entities already known to your client. Map updates do not load chunks or inspect inventories. The map covers your current dimension and clears when you leave the world. Very large settlements are limited to 512 markers and 512 area outlines per dimension, with a message if the limit is reached.

## Ore regeneration coverage

The separate **Ore Regen On / Ore Regen Off** button sits on the right, directly above **Automaton On / Off**. It shows or hides a translucent cyan chunk grid on the fullscreen Overworld map. Your choice is remembered. This is only a display control: it never starts, pauses, resumes or cancels ore regeneration, and it does not change Automaton labels.

A cyan cell means that chunk completed **at least one** `/automatons oreregen` pass, including the configured Lumite generation. Coverage is cumulative across repeated sweeps and saved across reloads. Skipped or unfinished chunks are not marked as completed. A finished pass can add zero ore blocks, and protected blocks inside a processed chunk remain protected. Coverage is not a promise of remaining ore at every position, nor a display of the latest pass alone.

Existing 0.14.6 chunk completion records are read gradually in the background, without loading terrain or running another sweep. The map displays **reading earlier coverage** until this finishes. Only surviving completion records can be recovered; older passes whose records were overwritten before this update cannot be reconstructed. The total counts recovered and newly completed chunks throughout the Overworld.

Coverage refreshes about every five seconds while the map is open. Panning requests the new visible region; turning the overlay off stops its requests. Only the visible area is transferred and drawn. At very distant zoom levels, **zoom in to see completed chunks** appears instead of allocating an unlimited number of overlays. Nothing is removed from the completion history. See [Testing Commands](../testing.md) for actual sweep controls.
