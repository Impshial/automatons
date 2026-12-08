---
navigation:
  title: "Hunterton"
  parent: "professions/index.md"
  position: 7
  icon: "minecraft:bow"
---

# Hunterton

Huntertons hunt adult passive animals within **96 blocks of their home Pedestal**, including bees, cod, salmon, tropical fish, pufferfish and supported animals from other mods. Their Hunting Shed is where they restock and unload.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:7,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{hunterton:{shirt:'forest',cap:'forest',quiver:'tan',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

Equip them with a **sword**, a **bow and arrows**, or both. Keep arrows and full Luminall Bottles in the Hunting Shed's chests.

Hunters keep partial loads while roaming. They return to unload when their cargo is full, or drop off a smaller load when they are already within **20 blocks of their Hunting Shed**. They may still return for supplies or take shelter before their cargo fills.

## Animals they leave alone

- Babies.
- Horses and other equines.
- Cats, wolves and pets.
- Livestock managed by a Rancherton, even after it escapes its pen.

Weapons use their normal damage, enchantments and durability. Bows need ammunition, and hunters avoid shooting through friendly creatures.

Camouflage reduces the distance at which hostile mobs first spot a Hunterton by **25%**. It does not make an attacker forget them once a fight has begun.

At dusk or when attacked, they seek an enclosed building with a reachable wooden door, including a nearby player-built house. They can shelter with their cargo still aboard. They keep the door closed while hostile mobs remain within 16 blocks outside and resume hunting when it is daylight and safe.

<a name="generated-building-link-start" />

[Building preview and material costs: Hunting Shed](../worksites/hunting-shed.md#building-materials)

<a name="generated-building-link-end" />

## Outfit colors

Camouflage shirt, cap, quiver and boots vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)
