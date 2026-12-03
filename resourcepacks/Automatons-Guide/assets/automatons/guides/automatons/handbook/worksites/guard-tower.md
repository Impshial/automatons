---
navigation:
  title: "Guard Tower"
  parent: "worksites/index.md"
  position: 19
  icon: "automatons:guard_door"
item_ids:
  - "automatons:guard_door"
categories:
  - "worksites"
---

# Guard Tower

Choose **Guard Tower** when placing a new Totem. The tower is a shared recovery building for Guardingtons on that Pedestal Network. No guard assignment or production worker is required. The Builder supplies a full **64-block Stone floor**. Keep the two-block-wide entrance clear.

<a name="generated-building-preview-start" />

<GameScene zoom="1.3" interactive={true}>
  <ImportStructure src="../assets/structures/guard_tower.nbt" />
  <IsometricCamera yaw="135" pitch="30" />
</GameScene>

Drag the preview to rotate it and inspect the building.

<a name="generated-building-preview-end" />

## Recovery supplies

Stock the double chest with full Luminall bottles and drinkable **Healing** or **Strong Healing** potions. Both chest halves are usable. Runnertons request tower supplies from authorized Network storage; full Luminall bottles come only from eligible Wizard stock. The reserve target is one Luminall bottle and ten healing potions per deployed guard on the Network, at least one guard's reserve per tower. Keep spare swords and bows here too. Guards collect a replacement when that weapon breaks. Supplies are additional to the building bill.

A normal healing potion restores four health points; Strong Healing restores eight. A full Luminall bottle restores up to 250 Lumina, capped by the guard's 400-Lumina capacity. Drinking takes 32 ticks and returns an empty glass bottle. Guards may also spend their own charge to heal during recovery: five Lumina per HP, up to one HP each second, to the 60-HP return threshold. Healing retains at least twenty Lumina and charges only for health actually restored. The tower itself creates no energy.

## Visits

Guardingtons have **80 health points (40 hearts)**. At **20 health points or below**, they retreat toward a reachable, completed tower on their owner's Network. Routine visits also cover low operating charge and out-of-combat injuries. Multiple towers can share a Network; guards prefer reachable stocked towers.

A visit ends only after health reaches **60** and operating charge reaches **200 Lumina**. The guard then leaves through the wide door and resumes its existing patrol or recall. The emergency burst still triggers on a surviving downward crossing to six health points; its 50% rearm condition is separate from these tower return conditions.

Missing, blocked or unloaded towers are rechecked without forcing chunks to load. Ordinary buildings and quarry pits remain excluded from guard travel.

A Builder placing the first of the two chests leaves a complete single chest. It joins into the double chest only when the second chest is supplied and placed; existing contents are preserved.

## Guard Door

Craft one Guard Door from **six spruce planks and three iron ingots**:

| Spruce Planks | Iron Ingot | Spruce Planks |
| --- | --- | --- |
| Spruce Planks | Iron Ingot | Spruce Planks |
| Spruce Planks | Iron Ingot | Spruce Planks |

It occupies a two-block-wide, three-block-high opening. Right-click any section to operate both leaves. Breaking any section removes the assembly and drops one door. Automatons share a two-second hold and keep occupied doorways open.

[Guardington](../professions/guardington.md) Â· [Construction and repairs](index.md)

<a name="generated-building-materials-start" />

<a name="building-materials" />
## Building materials

Full cost for the current building, including its furnishings and displayed items. Correctly placed existing blocks reduce the amount needed; **Build List → Missing** shows your site’s remaining shortage.

Bring **one Totem** to place the site and **one extra Chest** for the temporary construction chest, which the Builder collects afterward. These are separate from the permanent materials below.

| Material | Quantity |
| --- | ---: |
| <ItemLink id="minecraft:chest" /> | 2 |
| <ItemLink id="automatons:guard_door" /> | 1 |
| <ItemLink id="minecraft:light_blue_stained_glass_pane" /> | 16 |
| <ItemLink id="minecraft:stone" /> | 64 |
| <ItemLink id="minecraft:stone_brick_slab" /> | 52 |
| <ItemLink id="minecraft:stone_bricks" /> | 157 |

<a name="generated-building-materials-end" />
