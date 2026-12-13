---
navigation:
  title: "Infusing Pedestal"
  parent: "magic/index.md"
  position: 3
  icon: "automatons:infusing_pedestal"
item_ids:
  - "automatons:infusing_pedestal"
  - "automatons:infused_lumite_shard"
---

# Infusing Pedestal

The Infusing Pedestal charges raw Lumite Shards using player Lumina, Wizard service energy or nearby stored Luminall. Each shard costs **50 Lumina**.

<Recipe id="automatons:infusing_pedestal" />

## Charge a shard

1. Right-click a raised corner with a raw Lumite Shard. Each corner holds one shard.
2. To donate your own Lumina, stay within **four blocks** with Lumina in your bar. A nearby Collector or Tank can supply the shard while you are away.
3. Watch the shard fill from the bottom with its infused texture as Lumina transfers. The shard brightens as it charges and stays the same size. A soft crystal sound accompanies the transfer. Green particles and a higher chime mark full charge.
4. Right-click that corner with an **empty hand** or a **matching stack of infused shards with room** to collect it. A pop confirms retrieval. Partly charged shards still need an empty hand.

<GameScene zoom="2.6" interactive={true}>
  <ImportStructure src="../assets/structures/infusion.nbt" />
  <IsometricCamera yaw="135" pitch="30" />
</GameScene>

One shard takes about **five seconds**. Four shards share the pedestal's charging speed and take about **twenty seconds** in total.

You can leave or take a shard out before it finishes. Its charge is saved, and infusion continues from that point when you return it. Partly charged shards do not stack.

## If charging stops

Check your Lumina bar and move closer, or supply a nearby Collector or Tank. Player donations come from the player who placed the shard.

Use completed shards to craft [Lumina Cores](cores.md).
## Placement sound and runes

A successful raw-shard placement plays one short crystalline sound. Actual Lumina transfer plays a louder, distance-attenuated magical tone. Four occupied corners share the pedestal's sound cadence.

During transfer, up to two tiny rune marks briefly appear near shards, fading in about half a second. The shard stays a steady size; its full texture fills upward to indicate progress. Player and Wizard infusion share these effects, and the existing retrieval pop remains.

## Nearby fluid supplies

Loaded Collectors and Tanks within **eight blocks in three dimensions**, including exactly eight, can pay for infusion without a player present. Only Luminall is accepted. **One mB supplies one Lumina point**. The pedestal uses the nearest permitted source first. Particles travel from the supplying Collector or Tank to the shard.

All four corners and all donor types share one transfer schedule. At the default interval the pedestal distributes two points every four ticks. A shard needs 50 points. Four shards share that rate. Paid fractional progress remains saved in the shard; paid fluid remainder remains in the pedestal, including its dropped item.
