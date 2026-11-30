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

The Infusing Pedestal charges raw Lumite Shards using your Lumina. Each shard costs **25 Lumina**.

<Recipe id="automatons:infusing_pedestal" />

## Charge a shard

1. Right-click a raised corner with a raw Lumite Shard. Each corner holds one shard.
2. Stay within **four blocks** with Lumina in your bar.
3. Watch the shard fill from the bottom with its infused texture as Lumina transfers. The shard keeps a constant size while charging. A soft crystal sound accompanies the transfer; green particles and a higher chime mark completion.
4. Right-click that corner with an **empty hand** or a **matching stack of infused shards with room** to collect it. A pop confirms retrieval. Partly charged shards still need an empty hand.

<GameScene zoom="2.6" interactive={true}>
  <ImportStructure src="../assets/structures/infusion.nbt" />
  <IsometricCamera yaw="135" pitch="30" />
</GameScene>

One shard takes about **five seconds**. Four shards share the pedestal's charging speed and take about **twenty seconds** in total.

You can leave or take a shard out before it finishes. Its charge is saved, and infusion continues from that point when you return it. Partly charged shards do not stack.

## If charging stops

Check your Lumina bar and move closer. A shard draws energy from the player who placed it, so someone else standing nearby will not keep it charging for you.

Use completed shards to craft [Lumina Cores](cores.md).
## Placement sound and runes

A successful raw-shard placement plays one short crystalline sound. Actual Lumina transfer plays a louder, distance-attenuated magical tone. Four occupied corners share the pedestal's sound cadence.

During transfer, up to two tiny rune marks briefly appear near shards, fading in about half a second. The shard stays a steady size; its full texture fills upward to indicate progress. Player and Wizard infusion share these effects, and the existing retrieval pop remains.
