---
navigation:
  title: "Testing Commands"
  parent: "index.md"
  position: 9
  icon: "minecraft:command_block"
---

# Testing Commands

These commands require **cheats enabled** in single-player or **operator permission level 2** on a server.

<a name="building-kits" />
## Building kits

Use `/automatons kit <building>` to receive a complete construction kit. Press Tab to choose a name, or run `/automatons kit` to see the list.

| Command | Building |
| --- | --- |
| `/automatons kit builder` | Builder's Workshop |
| `/automatons kit runner` | Warehouse |
| `/automatons kit farmer` | Farm |
| `/automatons kit fisher` | Fishing Dock |
| `/automatons kit rancher` | Ranch |
| `/automatons kit wizard` | Wizard's Tower |
| `/automatons kit lumber` | Lumber Yard |
| `/automatons kit landscaper` | Landscaper's Shack |
| `/automatons kit miner` | Mine |
| `/automatons kit quarry` | Quarry |
| `/automatons kit crafter` | Crafting Workshop |
| `/automatons kit hunter` | Hunting Shed |

Each kit contains the full current building's materials, permanent furnishings, display items, **one Totem**, and **one extra Chest** for the temporary construction chest. Dirt counts include the maximum planned ground fill. Existing matching blocks and usable ground may leave spare materials.

Materials go into your inventory. Overflow drops at your feet, reserved for you under normal item-pickup rules; clear inventory space and collect it before ordinary dropped items despawn. The chat message reports any overflow. Creative inventories do not discard excess materials.

Place the Totem, confirm the building's ghost, and put the materials in your Builder's Workshop supply chests. The command gives items; it does not place a building, assign a Builder, or bypass construction. Equip your Builder with a Hammer separately. Kits exclude ongoing profession supplies and later underground mine expansion.

You can request kits repeatedly. Full building labels also work, for example `/automatons kit Wizard's Tower`.

## Overworld ore regeneration

Use `/automatons oreregen` to start a background sweep of **all already-generated Overworld chunks**, including saved chunks far from players. It always targets the Overworld, even when issued from another dimension. It does not generate unexplored chunks or finish partially generated terrain.

The sweep reruns the configured biome ore features: ordinary vanilla ores, Lumite, and compatible ores using vanilla ore-feature definitions. Heights, vein sizes, frequency, host-rock rules and biome restrictions come from the world's current generation settings. It does not rerun terrain, caves, structures, vegetation, or large noise-generated iron/copper veins. Veins are clipped at the chunk boundary; unavailable neighboring terrain is treated conservatively for air exposure.

Each fresh sweep uses a new random seed. Existing ores remain, and mined-out air stays empty. Additional ores replace eligible remaining rock, so repeated sweeps can make the world richer. This is a testing command, not an exact restoration of mined ore positions.

Automatons-protected chunks, reserved building footprints, mine/farm infrastructure, recorded player-placed blocks and block entities are skipped. Forge claim protection can also reject changes. Older player-built stone that predates placement tracking cannot always be distinguished from natural rock: back up your world and protect such areas before a sweep.

| Command | Effect |
| --- | --- |
| `/automatons oreregen status` | Show the current state, chunks checked/skipped and ores added |
| `/automatons oreregen cancel` | Stop the sweep; ores already added remain |
| `/automatons oreregen resume` | Continue a sweep paused after reload or an error |

Only one sweep can run at a time. After completion or cancellation, `/automatons oreregen` starts a fresh one with no lifetime limit. A world reload pauses the saved sweep until you explicitly resume it; per-chunk progress prevents already-applied work from repeating within that sweep. Old retired Lumite-generation jobs remain inert.

Large worlds take longer. The job reads region metadata asynchronously, holds at most one temporary chunk read ticket, and limits work each tick. You receive a completion message if you are online; status remains available afterward.

With JourneyMap installed, the **Ore Regen On/Off** button on the right, above the Automaton button, shows completed chunks in cyan. It only controls the visible fullscreen map overlay; it has no effect on the sweep. Coverage includes any completed pass, survives reloads, and gradually recovers saved 0.14.6 receipts. See [JourneyMap](network/journeymap.md) for coverage details.
