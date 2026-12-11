---
navigation:
  title: "Lumberjack"
  parent: "professions/index.md"
  position: 1
  icon: "minecraft:iron_axe"
categories:
  - "professions"
---

# Lumberjack

A Lumberjack climbing a temporary pillar trims natural leaves and vines directly overhead to clear room for the next step. Player-planted foliage is protected.

Lumberjacks cut trees, collect the fallen wood and replant when they have saplings.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:1,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{lumberton:{shirt:'burgundy',cap:'sage',suspenders:'tan',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

Assign one to a completed **Lumber Yard** and provide an **axe**. Keep spare axes, saplings and logs in the yard chests. A Lumberjack can fetch logs, build a temporary pillar and climb it to reach high branches or fallen timber. It cuts other visible, reachable logs from the same spot before taking the pillar down and recovering its logs. Carried dirt or planks can also serve as supports.

## Felling trees

Trees fall onto their sides as log blocks. The Lumberjack then cuts up the fallen trunk and brings the wood to storage. They unload between trees after collecting roughly two stacks, or after carrying a smaller load for about a minute.

If the landing becomes blocked or loses its support during a fall, a tree that cannot continue for about five seconds releases its remaining wood and saved canopy drops as collectible items. Already-landed logs stay ordinary blocks that you can break. Sideways logs are harvested individually.

Natural trees and trees grown from saplings can be harvested. Building timbers are left alone.

You can fell trees yourself with a **stone axe or better**. Cut the first, second or third trunk log above the ground. Cutting the second or third log leaves the lower logs as a stump you can harvest normally. Lumberjacks leave the same stump when they make an upper cut. Cutting a higher log or a side branch does not fell the whole tree.

## Leave room for the fall

A tree needs a clear place to land. Lumberjacks can clear small obstructions, but avoid protected land, buildings and storage. If one tree is blocked, they look for another.

For a stone obstruction, they request help from a **Tunnel Miner on the same network**. The miner needs a suitable pickaxe and returns to their mine work afterward.

## Replanting

Keep saplings available in local storage. Lumberjacks fetch them when their carried supply runs out. Runners leave planting reserves behind during bulk collection and can carry requested planting supplies.

At dusk, Lumberjacks stop work and head indoors. New [Lumber Yard buildings](../worksites/lumber-yard.md) have walls and an oak door; older open-sided yards may need a nearby shelter.

<a name="generated-building-link-start" />

[Building preview and material costs: Lumber Yard](../worksites/lumber-yard.md#building-materials)

<a name="generated-building-link-end" />
## Landscaper requests

A same-Network Landscaper can request removal of one specific tree obstructing an approved path. Lumberjacks may service that owned, permission-checked request outside the ordinary Lumber Yard harvesting area. Requests and fallen timber remain tied to the route across interruptions and reloads. Trees are not replanted in the reserved entrance corridor or path footprint.

## Outfit colors

Plaid shirt, cap, suspenders and boots vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)

Lumberjacks scan up to **25 blocks above and below the Totem**. They also harvest loose and floating logs within that range. Standing trees with missing lower logs can still fall as a whole tree. Player-placed building logs and registered building structures remain protected. Trees grown with bonemeal use the same felling system as naturally grown trees. Acacia trunks and angled branches fall together. Workers search for a standing position within eye-level chopping reach on uneven ground; higher logs require their temporary climbing blocks. If an approach makes no movement for five seconds, the worker releases that tree and tries other work before retrying it.


## Storage and equipment

Lumberjacks take one axe at a time. Existing spare equipment remains in its slot until you remove it. Restocking skips tools that cannot fit, so an extra axe in storage does not block unloading or sapling collection. Missing tree roots are rechecked against the remaining logs before storage capacity is tested.
