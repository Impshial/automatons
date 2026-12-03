---
navigation:
  title: "Rancherton"
  parent: "professions/index.md"
  position: 10
  icon: "minecraft:shears"
---

# Rancherton

Ranchertons tend **sheep, cows, chickens and pigs** inside their fenced pasture. Bring the animals yourself, then keep the fence and gates intact.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:10,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{rancherton:{hat:'tan',band:'cream',gloves:'tan',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

## Supplies

| Supply | Used for |
| --- | --- |
| Shears | Shearing sheep |
| Buckets and a compatible Tank | Collecting and storing milk |
| Leads | Moving surplus animals into the shed |
| Wheat | Breeding sheep and cows |
| Wheat Seeds | Breeding chickens |
| Carrots | Breeding pigs |

Ranchertons gather dropped eggs and reuse buckets after transferring milk into a Tank. Each cow can be milked once every **twenty minutes** of game time.

## Herd size

Each species starts with a target of **eight**. In **Settings**, adjust its target from **two to 64** and enable or disable its **Population Management**. Disabling it stops breeding and culling for that species; shearing, milking and egg collection can continue.

Ranchertons breed animals using the supplied food. Surplus adults are led into the shed and culled in one action with the gate closed. No weapon is needed. **Babies and the last two adults are always spared.**

Managed livestock are protected from Huntertons, even if they escape. A broken fence stops ranch work until you repair it.

<a name="generated-building-link-start" />

[Building preview and material costs: Ranch](../worksites/ranch.md#building-materials)

<a name="generated-building-link-end" />

## Outfit colors

Hat, hat band, gloves and boots vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)
