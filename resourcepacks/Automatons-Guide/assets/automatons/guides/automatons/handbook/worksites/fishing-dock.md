---
navigation:
  title: "Fishing Dock"
  parent: "worksites/index.md"
  position: 13
  icon: "minecraft:fishing_rod"
categories:
  - "worksites"
---

# Fishing Dock

Choose **Fishing Dock** at a Totem. Keep the dock and its water clear, then supply fishing rods and assign Fishertons.

<a name="generated-building-preview-start" />

<GameScene zoom=".8" interactive={true}>
  <ImportStructure src="../assets/structures/fisherton_hut_dock.nbt" />
  <IsometricCamera yaw="135" pitch="30" />
</GameScene>

Drag the preview to rotate it and inspect the building.

<a name="generated-building-preview-end" />

[Fisherton](../professions/fisherton.md) · [Construction and repairs](index.md)

<a name="generated-building-materials-start" />

<a name="building-materials" />
## Building materials

Full cost for the current building, including its furnishings and displayed items. Correctly placed existing blocks reduce the amount needed; **Build List → Missing** shows your site’s remaining shortage.

Bring **one Totem** to place the site and **one extra Chest** for the temporary construction chest, which the Builder collects afterward. These are separate from the permanent materials below.

| Material | Quantity |
| --- | ---: |
| <ItemLink id="minecraft:chest" /> | 4 |
| <ItemLink id="minecraft:cobblestone" /> | 98 |
| <ItemLink id="minecraft:glass" /> | 2 |
| <ItemLink id="minecraft:lantern" /> | 1 |
| <ItemLink id="minecraft:oak_door" /> | 2 |
| <ItemLink id="minecraft:oak_log" /> | 13 |
| <ItemLink id="minecraft:oak_planks" /> | 95 |
| <ItemLink id="minecraft:oak_slab" /> | 7 |
| <ItemLink id="minecraft:oak_stairs" /> | 42 |

<a name="generated-building-materials-end" />
## Land entrance and dock height

The hut has two doors: the original dock-facing door and a side door on the empty side of the interior, opposite the storage. Settlement paths use the side entrance; the existing door serves the dock. Both approaches rotate with the building.

The dock floor must sit **immediately above the water surface**, with source water directly beneath the deck. A submerged deck is invalid even when more water lies below it. Ghost preview and confirmation enforce the same rule and show **Dock floor must be above the water surface.** when needed. Keep the existing source-water footprint and a clear shore approach; construction does not drain the fishing area.

New huts have a second **7×7 cobblestone foundation layer**, one block below the dock floor. The ghost raises the Totem anchor by one block when aiming at shore ground, so the lower foundation can sit at the water level while the dock remains above the surface. Existing buildings keep their original foundation and material bill.
