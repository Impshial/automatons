---
navigation:
  title: "Landscaper"
  parent: "professions/index.md"
  position: 14
  icon: "minecraft:iron_shovel"
---

# Landscaper

Landscapers connect completed buildings in your Network with useful outdoor paths. They choose routes themselves; you do not need markers or waypoints.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:14,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{landscaper:{hat:'tan',shirt:'cream',apron:'denim',gloves:'tan',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

## Shack and supplies

Choose **Landscaper's Shack** at a new Totem, inspect the ghost, and confirm its position. The tiny shack has a double chest, a door, a roof and a framed shovel. Assign a worker after construction.

Supply a **shovel and pickaxe**, **dirt**, **oak planks**, **oak fences**, and full **Luminall Bottles**. Tools wear normally; tier and mining enchantments matter. Runnertons can deliver missing tools and materials. Flowers and vanilla leaf blocks are optional decorative stock.

## Work cycle

The Landscaper surveys a connection before starting work, then follows the saved route and paves both lanes. It skips finished sections and starts surveying the next connection after finishing its assigned path. It reuses existing suitable Dirt Paths and completed routes, connecting new buildings to a shared network instead of making a road for every building pair. If an approach fails, the Landscaper tries another direction. If a worksite exit leads to a dead end, it looks for an exit on another side. If a new obstruction blocks an accepted path, it plans a detour to the same network. Work waits for unloaded areas.

Paths are normally two blocks wide with headroom for Guardingtons. At a change in height, both stairs sit side by side and face uphill. The Landscaper makes turns on the landing and can keep paving while standing on a Dirt Path. Small vegetation is cleared; suitable soil becomes Dirt Path. Natural surface replacement needs the right tool and supplied dirt before the old block is removed. This worker does not level hills, dig tunnels, farm, hunt or mine for supplies.

For an obstructing tree, the Landscaper requests a same-Network Lumberton and waits outside the fall area. The specific tree job survives shelter, recharge, unloading and reloads. Lumbertons do not replant into reserved routes.

## Working areas and bridges

Each building gets one entrance corridor through its workspace. A neighboring building's entrance may cross open Lumber Yard ground in the same Network; that accepted corridor is reserved against tree planting and can be shared. Other roads and junctions stay outside the work areas. Crop beds, livestock pens, the Quarry excavation and Wizard garden remain reserved. A blocked or protected entrance is reported instead of demolished.

Bridges use a **four-block-wide oak-plank deck**, fences on its two outer columns, and two clear walking columns. The starting unsupported limit is **16 blocks**. Supply every plank and fence. Other workers only use completed, safe connections; damage schedules repairs.

## Flowers and shrubs

Under the Totem's **Settings**, **Flowers: ON/OFF** and **Shrubs: ON/OFF** both start enabled. Flowers use supplied vanilla flowers, excluding Wither Roses. Shrubs use vanilla leaf blocks placed persistently so they do not decay. No custom shrub item is needed.

Decorations avoid work areas, paths, bridge approaches, doors and storage access. Workers leave tracked decorations alone. Turning a setting off stops future placement and leaves existing decorations intact. Connections and repairs take priority over decorating.

[How all workers use paths](../network/paths.md)

<a name="generated-building-link-start" />

[Building preview and material costs: Landscaper's Shack](../worksites/landscapers-shack.md#building-materials)

<a name="generated-building-link-end" />

## Outfit colors

Hat, shirt, apron and pocket, gloves and boots vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)
