---
navigation:
  title: "Fisherton"
  parent: "professions/index.md"
  position: 9
  icon: "minecraft:fishing_rod"
---

# Fisherton

Fishertons fish from a shared dock and bring their catches to storage. Supply **fishing rods** and full **Luminall Bottles**.

While fishing, they keep looking at their lure in the water. They start a catch drop-off trip only when **at least six cargo slots contain an item**; stacks do not need to be full. Once a trip starts, they unload all accepted cargo while keeping one Luminall Bottle, then return to fishing.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:9,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{fisherton:{hat:'tan',shirt:'cream',waders:'tan'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

The dock is **three blocks wide and eight blocks long**, with six fishing positions along the sides. Keep the center aisle clear. Some Fishertons sit in a chair and others stand; you do not need to supply chairs.

## Water and catches

The dock needs a **10×7 area of source water**. Flowing water and a small infinite-water pool will not do.

Catches come from Minecraft's fishing loot tables. Water conditions, weather and rod enchantments affect fishing normally, and rods wear out. Keep replacements in storage.

<a name="generated-building-link-start" />

[Building preview and material costs: Fishing Dock](../worksites/fishing-dock.md#building-materials)

<a name="generated-building-link-end" />
## Hut access

Use the side door for normal access from land and the original door to reach the dock. The dock floor must be above the water, never inside its top layer. Fishertons keep watching their lure and start an unloading trip after at least six cargo slots are occupied.

## Outfit colors

Hat, shirt and waders vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)

Fishertons collect dropped fish within three blocks beside the dock, including fish floating below its edge, while continuing to watch their lure. They do not swim out after distant items. Full cargo and another player's reserved drops are respected.
