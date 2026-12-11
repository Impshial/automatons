---
navigation:
  title: "Wizard"
  parent: "professions/index.md"
  position: 12
  icon: "automatons:luminall_bottle"
---

# Wizard

Wizards tend Collectors, fill Luminall Bottles, infuse Lumite Shards and heal injured Automatons.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:12,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{luminariton:{hat:'violet',robe:'violet',trim:'ochre',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

Their workplace is a raised tower overlooking **four connected gardens and twelve Collectors**, with paths, low cobblestone walls and a central fountain. Keep the rear ladder and the opening at its top clear so they can reach the workshop.

Workers and couriers take turns on the ladder and wait clear of its landing. Couriers descend to the courtyard before routing to another building. A blocked ladder reports its location and retries.

## Supply the workshop

Provide **Glass Bottles**, **buckets**, **raw Lumite Shards** and [garden flowers](../magic/luminall.md#flowers). Collectors must contain Luminall before bottles can be filled.

The Wizard plants the **288 garden spaces within Collector range** and replaces drained flowers using stock from storage. When both carried stock and tower chests are out of planting flowers, the Wizard can use ordinary bone meal on grass in an empty garden cell. Growth stays inside the bed and can produce grass or biome flowers. Flower deliveries take priority again as soon as they arrive.

Paths, the fountain and healing approaches stay clear. Wizards do not plant trees. Other Automatons leave the courtyard's flowers alone.

Runners collect spare filled Luminall Bottles from the Tower's designated storage to deliver to Automatons. They leave the Wizard's reserved supplies in place and do not take filled bottles from other workplaces.

## Healing

Injured workers at half health or less seek a safe visit. Healing happens within **four blocks of the Wizard**, so leave space for workers to gather at ground level.

The Wizard heals up to **half a heart per second** for each recipient, giving priority to the most badly injured. They can also heal themselves.

## The Lumina reserve

Alongside their own 400-point charge, Wizards have a separate **800-point reserve** for healing and infusion. The reserve starts empty and needs full Luminall Bottles.

| Work | Reserve cost |
| --- | --- |
| Restore one heart | 8 Lumina |
| Infuse one shard | 50 Lumina |

They refill the reserve when it falls to **250 points or less**, provided bottles are available. Recharging their own operating energy comes first.

[Collectors and Luminall](../magic/luminall.md)

<a name="generated-building-link-start" />

[Building preview and material costs: Wizard's Tower](../worksites/luminariton-tower.md#building-materials)

<a name="generated-building-link-end" />
## Service scheduling and stored Luminall

The displayed profession is now **Wizard**, and the building is **Wizard's Tower**. Existing workers, buildings, assignments, inventories and reserves retain their saved identities.

Wizards can bottle Luminall from both Collectors and the tower Tank. They rotate through infusion, bottling, garden maintenance and Tank transfers so sustained gardening or bottling does not indefinitely starve other feasible duties. Healing and service-reserve refill remain priorities. The 400-point operating charge and 800-point service reserve are separate.

A paused, recalled, incomplete or otherwise unavailable Wizard worksite is not offered to injured workers as a service destination. Multiple Wizards share the Infuser's transfer rate, and stock transfers remain real inventory operations.

Wizards use the same shard placement sound, louder transfer sound, restrained runes and steady upward-fill display as player infusion. They do not heal players or directly recharge other workers.

## Outfit colors

Hat, robe, trim and boots vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)
