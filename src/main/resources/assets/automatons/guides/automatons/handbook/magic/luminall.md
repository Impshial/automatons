---
navigation:
  title: "Luminall and Collectors"
  parent: "magic/index.md"
  position: 5
  icon: "luminancy:lumina_collector"
item_ids:
  - "luminancy:lumina_drain"
  - "luminancy:lumina_collector"
  - "luminancy:tank"
  - "luminancy:creative_luminall_tank"
  - "luminancy:luminall_bottle"
  - "luminancy:luminall_bucket"
  - "luminancy:dead_plant"
  - "luminancy:dead_crop"
---

# Luminall and Collectors

**One mB of Luminall equals one Lumina point.**

Luminall is liquid Lumina. Bottle it to recharge Automatons, or use it to fuel [the Machine](../machine/index.md).

| Container | Luminall | Lumina |
| --- | --- | --- |
| Bottle | 250 mB | 250 points |
| Bucket | 1,000 mB | 1,000 points |
| Full Tank | 8,000 mB | 8,000 points |

## Set up a Collector

<Recipe id="luminancy:lumina_collector" />

Craft the Collector with four stone, two Infused Lumite Shards and an empty Tank. Sneak with both hands empty or hold the Wand while looking at the Collector to see its range.

Place the Collector among flowers, grass, ripe crops or other living plants. Living trees can also supply it; placed structural logs cannot.

Each Collector reaches **four blocks in every horizontal direction**, a centered **9 by 9 area**. It can reach sources up to four blocks above or below it.

At the default maximum rate, a Collector produces **5 mB every ten seconds** on average. Partial amounts carry over between collections. The Collector holds **4,000 mB** and stops draining plants when full. Overlapping Collectors share the available energy; adding another does not double a plant's supply.

## Fill bottles

Right-click a Collector with a Glass Bottle. The bottle floats and rotates above the stand. It stays empty until the basin has a full serving (250 mB), then becomes full in one step. **Right-click the floating bottle to pick it up**, empty or full, with no tool required. If your hand is occupied, the bottle goes into inventory; if there is no room, it drops intact. To pack a Tank, sneak and right-click it with both hands empty or with the Luminance Wand in Wrench mode. Keep full bottles in your workers' supply chests.

Automatons drink only full bottles. Each restores **250 charge points** and leaves an empty Glass Bottle. Any energy beyond the worker's capacity is wasted. Drinking restores charge, not health.

Bottles have only two states: **Empty** and **Full**. Drinking or pouring empties the entire bottle in one action; bottles cannot transfer smaller amounts. A destination must have room for the whole serving. Older partial bottles keep their paid contents as a single indivisible serving; placing one on a Collector returns that fluid to its basin before normal filling resumes.

## Replace drained plants

A Collector eventually turns exhausted vegetation into **Dead Plants** or **Dead Crops**. By default, plants supply 200 mB over their lifetime and crops supply 100 mB. Immature crops do not supply energy.

Clear dead vegetation and plant something new. Dead Plants and Dead Crops do not grow, respond to bone meal or drop items. Collectors never kill trees or their leaves.

A [Wizard](../professions/luminariton.md) can tend the garden, replace dead plants and fill bottles for you.

## Store and move fluid

<Recipe id="luminancy:tank" />

Tanks hold Luminall, milk or another compatible fluid, one type at a time. **Right-click a Tank with a Glass Bottle or empty bucket to fill it.** A bottle requires 250 mB of Luminall or water; a bucket requires 1,000 mB of a compatible fluid. If there is not enough, nothing is consumed. Full Luminall bottles can be poured back in one action when the entire serving fits. Tank edges and corners stay solid and glow through a purple-to-light-purple cycle; the clear panels have no white lines. Compatible pipes can connect to any Tank face and to a Collector's sides or bottom.

You can also **place a Tank on top of a Collector** to fill it directly. Remove the Collector's bottle first. The Tank fills from fluid already stored in the Collector, so this does not increase the collection rate.

To move a filled Tank, **sneak and right-click with both hands empty or with the Luminance Wand in Wrench mode**. Empty-hand packing drops the Tank. The wand puts it in inventory when space is available. Its contents stay inside. Breaking it normally spills the fluid. A Collector keeps its stored fluid and bottle when broken.

## Creative Luminall Tank

The **Creative Luminall Tank** supplies unlimited Luminall. Find it in the **Luminancy** creative tab, or use `/give @s luminancy:creative_luminall_tank`. It has no survival recipe.

Right-click it with empty Glass Bottles or buckets to fill them. Pipes can extract from any face. It stays full, including after save/reload, and refuses incoming fluid without consuming it. It does not need a Collector, fuel or plants.

In Creative mode, sneak-right-click with the Luminance Wand in Wrench mode to move it. Placing the packed Tank restores the unlimited source. Breaking it normally also drops the creative tank without spilling fluid. The carried tank can refuel the Machine without being depleted. Ordinary Tanks remain finite.

<a name="flowers" />
## Flowers for the Wizard

Stock the workshop with any of these flowers:

- Dandelion, Poppy, Blue Orchid, Allium and Azure Bluet.
- Red, Orange, White and Pink Tulips.
- Oxeye Daisy, Cornflower and Lily of the Valley.
- Torchflower, Sunflower, Lilac, Rose Bush and Peony.
- Pitcher Plant and Pink Petals.

Wither Roses, saplings, azaleas and leaves are not planted. Flowers from other mods work when they are recognized as both plantable flowers and Lumina sources and can grow on the garden soil.

<a name="drain" />
## Turn your Lumina into Luminall

<Recipe id="luminancy:lumina_drain" />

Place a **Lumina Drain** above a Tank and stand on it. It transfers **ten of your Lumina points per second**, making ten mB of Luminall. It stops if the Tank is full or contains a different fluid.
