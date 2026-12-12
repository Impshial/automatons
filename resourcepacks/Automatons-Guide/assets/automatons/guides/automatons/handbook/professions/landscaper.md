---
navigation:
  title: "Landscaper"
  parent: "professions/index.md"
  position: 14
  icon: "minecraft:iron_shovel"
---

# Landscaper

When flower planting is enabled, the shack requests up to 16 decorative flowers. Wizards have first choice of available planting stock. An empty flower chest leaves paving on schedule. An idle Landscaper waits inside the shack.

Landscapers connect completed buildings in your Network with useful outdoor paths. They choose routes themselves; you do not need markers or waypoints.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:14,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{landscaper:{hat:'tan',shirt:'cream',apron:'denim',gloves:'tan',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

## Shack and supplies

Choose **Landscaper's Shack** at a new Totem, inspect the ghost, and confirm its position. The tiny shack has a double chest, a door, a roof and a framed shovel. Assign a worker after construction.

Supply a **shovel and pickaxe**, **dirt**, **oak planks**, **oak fences**, and full **Luminall Bottles**. Tools wear normally; tier and mining enchantments matter. Runners can deliver missing tools and materials. Flowers in the shack chest are optional.

## Work cycle

When you assign the first Landscaper, it surveys the completed village buildings and saves the entrances, junctions, bridges and stairs before paving. Later hires join the saved plan. They can pave another branch or help from the far end of the same unfinished road. New buildings connect to a reachable junction on the existing path network. The Pedestal Hall gets a two-block-wide connection at each of its two doorways. At a Quarry, the settlement entrance is the door facing the village.

A Landscaper follows the saved rows and resumes at its recorded position after a reload. If a row is obstructed, its status shows the coordinates. Clearing that space lets the worker continue on the same route. If a building has no accessible connection during the survey, other feasible connections can proceed.

Landscapers pave both lanes of each path, including player-placed dirt or grass along the approved route. Flat turns have room for both lanes. At a change in height, both stairs sit side by side and face uphill. The Landscaper makes turns on the landing and can keep paving while standing on a Dirt Path. Small vegetation is cleared; suitable soil becomes Dirt Path. Natural surface replacement needs the right tool and supplied dirt before the old block is removed. This worker does not level hills, dig tunnels, farm, hunt or mine for supplies.

During the survey, the Landscaper sends tree-clearing requests to Lumberjacks in the same network. It can pave clear sections while tree work is pending and waits outside the fall area when necessary. The specific tree job survives shelter, recharge, unloading and reloads. Lumberjacks do not replant into reserved routes.

## Working areas and bridges

Paths use designated entrance corridors through each workspace. A neighboring building's entrance may cross open Lumber Yard ground in the same Network; that accepted corridor is reserved against tree planting and can be shared. Other roads and junctions stay outside the work areas. Crop beds, livestock pens, the Quarry excavation and Wizard garden remain reserved. A blocked or protected entrance is reported instead of demolished.

Bridges use a **four-block-wide oak-plank deck**, fences on its two outer columns, and two clear walking columns. The starting unsupported limit is **16 blocks**. Supply every plank and fence. Other workers only use completed, safe connections; damage schedules repairs.

## Flowers

While paving, Landscapers plant flowers they already carry along the edge of each finished section. They randomly choose among the varieties that can grow there. If they run out, paving continues. Between jobs, they fill empty borders using flowers from the shack chest or wildflowers they gather within the Pedestal network. They leave player-planted flowers, roadside decorations and flowers in work areas alone. They keep walking lanes, stairs, bridges and storage access clear. Wither Roses are excluded. Use **Flowers** in the shack’s **Settings** to turn gathering and planting on or off. Planted flowers stay in place.

[How all workers use paths](../network/paths.md)

<a name="generated-building-link-start" />

[Building preview and material costs: Landscaper's Shack](../worksites/landscapers-shack.md#building-materials)

<a name="generated-building-link-end" />

## Outfit colors

Hat, shirt, apron and pocket, gloves and boots vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)
