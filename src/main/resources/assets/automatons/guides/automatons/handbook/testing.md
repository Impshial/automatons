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

## Worker test speed

These commands do not require aiming, line of sight, or a nearby selected worker.

| Command | Applies to |
| --- | --- |
| `/automatons setquarryspeed <1-5>` | All Quarry Miners |
| `/automatons quarryspeed <1-5>` | Alias for `setquarryspeed` |
| `/automatons setlumberspeed <1-5>` | All Lumberjacks |
| `/automatons setminingspeed <1-5>` | All Tunnel Miners |
| `/automatons setspeed <name> <1-5>` | One named automaton, any profession |

| Setting | Walking and work rate |
| --- | --- |
| `1` | Normal (1×) |
| `2` | 2× |
| `3` | 4× |
| `4` | 8× |
| `5` | 16× |

For example, `/automatons setquarryspeed 5` speeds up all Quarry Miners. `/automatons setspeed Paloma 1` then restores normal speed for Paloma alone. Another collective command reapplies the setting to the whole profession. Collective settings apply across dimensions and also to workers created or loaded later. Settings survive saving, loading and packing workers.

Press Tab to complete an automaton's name. Names with spaces use quotes, for example `/automatons setspeed "Paloma the Miner" 3`. Duplicate names have an ID in their autocomplete entries. Named commands list loaded workers across all server dimensions; an unloaded worker must be loaded before selecting it by name.

Work speed covers mining, chopping, building, planting, harvesting, crafting actions, fishing waits, animal care, courier scheduling, landscaping, combat actions, Wizard services and an Operator's cutting work. Materials, tools, durability, drops and energy costs still apply. Each action takes at least one tick. World growth, furnace processing, Machine travel, elevator travel, boarding and safety waits keep their normal timing.

## Teleport to a totem

Use `/automatons tp <name>` to move a loaded automaton to clear indoor floor space beside its assigned totem. Press Tab to select its name. This works for every profession; Guards use their assigned protection totem. Inventory, identity and speed settings are retained.

Use `/automatons tphere <name>` to bring a loaded automaton to your position, including from another dimension. Press Tab to choose its name. If two workers share a name, select the entry with the matching ID. For names with spaces, use quotes, as in `/automatons tphere "Garden Helper"`. The command requires operator permission level 2.

The destination building must be complete and loaded, with clear standing room. The command reports a missing totem or blocked destination instead of placing the worker in solid blocks or outside. A worker without an assigned totem needs an assignment first.
