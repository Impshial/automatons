---
navigation:
  title: "Totems"
  parent: "network/index.md"
  position: 2
  icon: "automatons:totem"
item_ids:
  - "automatons:totem"
---

# Totems

A Totem's building type is fixed once you confirm placement. Place a new Totem for a different building. **Choose the building and confirm its position before assigning any workers.** Use the Wand to assign an Automaton, and they take on that job automatically.

<Recipe id="automatons:totem" />

Each production Totem supports **six workers** from the same owner and home Pedestal. Assigned Guardians protect the site without using those six places. Operators work at Machines instead of production Totems.

<a name="preview-a-new-building" />

## Preview a new building

Select a Totem in your hotbar to see yellow lines around nearby building footprints and the edge of your Pedestal territory. Finished buildings and construction sites use the same outline. Switch slots or finish placing the Totem to hide the lines. If your stack still has Totems, switch away and back to show them again.

Placing a new Totem opens **Choose a building**. Select a workplace to close the selector and show its translucent schematic. The Totem is provisional: no worksite is reserved and no Builder starts work yet.

The preview starts facing away from you, in the direction you faced when you placed the Totem. Aim at the ground to position it. It snaps to whole blocks. Press **R** to rotate it a quarter-turn around the ghost Totem, which stays at the anchor.

**Right-click once to freeze** the preview, then walk around to inspect it. To commit, release the button and **right-click the ghost Totem itself** from nearby. Clicking another part of the building does not confirm. **Shift + right-click the frozen Totem** returns to positioning with the same building selected.

A red preview is invalid. The message explains the conflict, such as **Overlaps Lumber Yard** or **Protected area**. The complete worksite is checked, including empty courtyards and pastures, existing buildings and unfinished or paused projects. Ordinary terrain that the Builder can clear does not count as protected land. You can freeze an invalid preview for inspection, but must resolve its conflict or reposition before confirming.

Press **Esc** to cancel and get your Totem back. If your inventory is full, it drops beside you. Disconnecting, dying or leaving the dimension also cancels placement. In Creative, the original Totem stays in your inventory and cancellation does not add another one. Existing placed Totems continue to open their usual control screens.

## Houses

Choose **House** beside **Bridge** on the last row. The workplaces above them are listed A–Z, left to right. The preview starts with one of eight designs. Press **B** to open the design selector. Scroll over the design name or use the arrows, then choose **Done**. You can change the design before or after freezing the preview. The Totem sits in the rear wall. Rotate the preview to face the entrance toward the village path. The floor meets the approach at walking height.

The selector cycles through Oak Gable, Spruce Lean-to, Birch Porch, Stone End Cottage, Offset Gable, Oak Hip Cottage, Corner Nook and High Window Cottage. A larger roof or footprint can turn a previously valid preview red. Once you confirm, **Build List** shows the materials for that design.

When a Builder finishes a house, up to two unhoused workers from the same Pedestal network move in automatically. Guardians continue their patrols. Open the house Totem's **Overview** to see its residents. A resident keeps their workplace and profession. Additional workers can move in when a place opens.

## Using the Totem

| Tab | Use it to |
| --- | --- |
| Overview | Check the site's current work, storage and shortages |
| Workers | See assigned workers and guards |
| Settings | Change options for this profession |

The building's name and icon appear at the top of the menu. Use **Rename…** to give the building a name such as **North Quarry**. Houses have one tab, **Overview**, which shows the design, resident count and residents' names once built.

At workplaces, **Workers** shows up to six production workers, with guards listed separately. Click a worker’s name to open their screen when you are within eight blocks. **Find Worker** highlights that worker for 30 seconds, and **Unassign** releases their assignment. **Assign…** opens a list of eligible nearby workers to choose from.

During construction, open **Build List** to check supplies. The button disappears when the building is complete. If a problem needs attention, **Details** gives the location and what needs fixing.

## Work areas

At a Farm, Lumber Yard, Mine or Quarry, choose **Show Range** on **Overview** to see the edge of its work area. A yellow line follows ground, block faces and fluid surfaces. Trees and other vegetation are ignored. You can also see the Pedestal perimeter at the same time. Choose **Hide Range** to turn off the site's outline.

Breaking a Totem releases its building, quarry or mine, and farm reservations. The server also checks every five seconds for abandoned plots whose Totem is missing. Unloaded sites are left alone until their anchor chunk loads. Cleanup removes reservation records, not the remaining building blocks, chest contents or your wand-protected chunks.

To recover a lost building plot, choose the same design and rotate the preview until its doors and walls line up with the building. New placements use the current design's anchor. For an older building with a porch or interior Totem, clear the rear-wall block shown by the preview so the replacement Totem can fit. After confirmation, matching blocks and displays count as already built. Correctly positioned chests keep their contents; only missing or mismatched blocks need materials. A Builder still performs the final site checks. Misplaced chests that must be cleared drop the chest and its contents on the ground, while protected chests and the active construction chest stay intact.

Work areas depend on the profession. Lumber Yards and Farms have a default **32-block range**. Hunters travel up to **96 blocks from their home Pedestal**. Ranchers work inside their pasture, Fishers use the dock, and Quarry Miners excavate their marked pit. Mine levels have their own passages and storage.

Keep worksite chests reachable, with room to open their lids. Workers cannot use storage in unloaded chunks.

[Assign a worker](wand.md) · [Choose a profession](../professions/index.md) · [Build a worksite](../worksites/index.md)

Install a [Recharger](../items/recharger.md) to restore charge to workers inside the building.
