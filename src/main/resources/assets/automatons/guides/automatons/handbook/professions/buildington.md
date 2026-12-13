---
navigation:
  title: "Builder"
  parent: "professions/index.md"
  position: 4
  icon: "automatons:hammer"
categories:
  - "professions"
---

# Builder

Builders construct the network's workplaces. Your first one builds their own workshop before taking on other projects.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:4,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{buildington:{apron:'denim',belt:'tan',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

## Get started

Choose **Builder's Workshop** at a Totem. Give an ordinary Automaton a **Hammer**, then assign them with the Wand. You do not need a completed workshop to begin.

Put building materials in reachable chests outside the yellow footprint and entrance. **Build List** shows what is missing. When the Builder runs out of work they can do with their current load, their activity names a missing material. You can supply materials a few at a time.

On a slope, the Build List includes the dirt needed to fill dry gaps beneath the planned floors and foundations. Builders fill each gap from the ground up. Projects already under construction get this survey once when their site is loaded.

Builders use their Workshop's interior storage and their own temporary construction chest. They do not borrow from nearby personal chests or unrelated chests beside a new project.

Builders request missing materials and equipment from Runners automatically. Keep construction stock in the Builder's Workshop: [Runners leave those materials there](runnerton.md#builder-stock), even when another worker requests them.

## Shared construction

When two or more projects are available, open the Builder's **Status** tab and choose **Select Project** beneath **Build List**. Pick the building by name and coordinates, then click **Select**. The Builder leaves supplies for the previous build before switching. After the selected build finishes, automatic assignment resumes.

Available Builders can work on the same project. When another building starts, a helper moves to it while one Builder continues the first project. When the first project finishes, that Builder joins the remaining work. Builders stay within their owner's Network.

The team shares one construction chest and one material bill. After clearing, a lone Builder takes everything the remaining build needs that is available and fits in cargo. A crew splits the available placements and keeps paired supplies together, such as an item frame and its display item. Each Builder spends its own load before collecting more. Large builds continue in full loads as cargo space opens. Reassigned Builders leave their construction supplies for the remaining team before changing sites. The Totem lists all assigned Builders.

## Preparing the site

Before leaving for a new project, the Builder collects a construction chest and fills spare cargo space with available required materials. They bring this kit for cleanup so construction can follow immediately. Missing materials can still arrive later.

Before building, they clear natural obstructions throughout the footprint, up to **16 blocks above the Totem**. If a tree is in the way, they clear the whole tree, including its branches and canopy beyond the outline. Builders reach high obstructions from stable ground; they do not need climbing blocks.

During clearing, ground preparation and construction, the Builder works from a safe spot **within four blocks of the construction chest**, outside the footprint. They can reach the entire schematic from that spot, including roofs and decorations. Supply trips to the workshop and final cleanup still happen normally. Keep solid ground and two blocks of headroom beside the chest.

For a Wizard courtyard, supply **dirt** wherever ground is missing. The Builder reuses existing soil and uses the Hammer to make paths and grow grass. You do not need Grass Blocks, Dirt Path items or Silk Touch.

Correctly placed parts of the building are kept. Misplaced chests in the clearing area break normally and drop their contents; planned storage and the construction chest are preserved. Other conflicting workstations need your attention.

Building plans use **oak** in place of spruce and dark oak. Existing parts of older projects remain in place; new or missing wooden parts use oak.

## Following the job

Builders also construct [designated bridges and repair missing infrastructure](../network/bridges.md). Bridge construction advances along supported positions rather than using a single bank-side staging point. Repair requests appear in the shared **Requests** list with materials and location in **Details**.

Open the Builder's screen to see their current project and its **Build List**. The Totem and home Pedestal also show construction materials.

If work stops, check **Details**. It points you to the blocked route, conflicting block or chest that needs more space. When storage is full, make room for the listed items.

[Builder's Workshop](../worksites/builders-shed.md) · [Construction controls](../worksites/index.md)

<a name="generated-building-link-start" />

[Building preview and material costs: Builder's Workshop](../worksites/builders-shed.md#building-materials)

<a name="generated-building-link-end" />

## Outfit colors

Apron and pouch, belt and boots vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)
