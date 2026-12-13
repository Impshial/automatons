---
navigation:
  title: "Tunnel Miner"
  parent: "professions/index.md"
  position: 2
  icon: "minecraft:iron_pickaxe"
categories:
  - "professions"
---

# Tunnel Miner

Tunnel Miners dig repeating strip mines, with a central passage, side branches and storage on each level.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:2,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{minington:{helmet:'ochre',shirt:'cream',coveralls:'denim',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

Have a Builder finish the **Mine entrance**, then assign your miners. Give them **pickaxes**, **ladders**, **torches** and **eight chests per landing**. A shovel helps with soil, but does not replace the pickaxe.

## The mining pattern

The first landing is **20 blocks below the entrance**. Each new level is **four blocks lower**, with no sideways offset.

Each landing is 5×5 with three blocks of headroom. Four double chests provide storage at the back. Earlier landings remain available for unloading and Runner collection.

A **three-wide, two-high central corridor** extends 25 blocks beyond the landing. Twenty **one-wide, two-high side branches** form ten opposing pairs. The first four branches are 24 blocks long; the others are 25.

Miners take separate branches, return to them after unloading and finish the current level before moving down.

## Caves, fluids and lighting

A side branch ends when it reaches an open cave or fluid. An obstruction in the central corridor pauses the level for you to inspect and acknowledge.

Keep torches stocked. Miners require **block light of at least eight** in their work area. Glowing ore and a held light do not replace placed lighting.

Keep the ladder route and chest lids clear so miners and Runners can reach every landing.

[Mine entrance](../worksites/mine.md) · [Quarry Miner](quarryton.md) · [Mining problems](../troubleshooting.md#mine)

<a name="generated-building-link-start" />

[Building preview and material costs: Mine](../worksites/mine.md#building-materials)

<a name="generated-building-link-end" />

## Outfit colors

Helmet paint, undershirt, coveralls and boots vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)
