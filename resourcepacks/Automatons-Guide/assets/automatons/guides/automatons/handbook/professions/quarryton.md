---
navigation:
  title: "Quarryton"
  parent: "professions/index.md"
  position: 11
  icon: "minecraft:diamond_pickaxe"
---

# Quarryton

Quarrytons excavate a **15×15 pit**, one complete layer at a time. Use the Totem's **Settings** to choose a bottom height, or choose **Dig to Bottom**. Bedrock stays in place.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:11,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{Operating:200000},Outfits:{quarryton:{helmet:'rust',apron:'denim',band:'cream',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

Rows alternate direction, so each row starts at the end of the previous row. Colleagues reserve separate rows. New quarry sites have an oak fence around the pit, with a clear opening at the ladder approach. Existing sites keep their saved layout.

## Before digging

Let a Buildington finish the surface site. Supply a **usable pickaxe**, **ladders**, **torches** and filler blocks such as cobblestone or dirt.

A Quarryton will not start without a pickaxe. A shovel helps with soil but cannot replace it. Harder blocks need the appropriate pickaxe tier; keep replacements available when tools break.

## Access and safety

**Only Quarrytons may enter the fenced excavation or its access shaft.** Builders, Guards, Runnertons and every other profession stay outside, including during combat, emergencies, recalls and deliveries. This applies while construction is unfinished or paused too. The surface hut and storage remain accessible; Builders construct from their supply-chest position outside the site.

If an older save leaves another worker trapped inside, it is moved to safe, loaded ground outside the fence with its inventory, charge and assignment preserved. If no safe exit exists, clear supported ground with headroom outside the fence; recovery retries every five seconds.

A fresh quarry starts at ground level with **no ladder**. The ladder extends after each completed layer, ending at the current walkable floor rather than one block below it. Workers caught on an old extra rung climb to the correct exit. They recover the exposed extra rung into cargo and use one supplied dirt or other safe filler block to support that exit; keep filler stocked. The repair journal survives reloads. Deeper buried legacy rungs remain intact until excavation reaches them.

Keep the ladder and its backing outside the pit intact. Workers need it to reach surface storage and shelter. Quarrytons stop work at dusk and retreat from attacks. Guardingtons do not enter the quarry.

When replacing a lost Quarry Totem, use the same anchor and orientation. Before digging, workers survey the existing pit a layer at a time. Cleared layers and cells count as finished, and intact ladder sections are reused. Missing or incorrectly facing rungs still need repair and supplies. Older saved quarry plans receive this survey once after updating. The survey never digs blocks or consumes materials.

If access is blocked, the status and **Details** identify the access coordinates. Check the floor leading to the ladder, its backing and its rungs. A paused quarry stays paused after recovery; use the Quarry Totem's **Settings → Resume after checking** after inspecting it.

Quarrytons plug reachable water and lava with their filler blocks. **Void detected at X, Y, Z — inspect and resume** means there are **at least three vertically connected, unexplored air blocks** beside or beneath the work face. One- or two-block pockets do not trigger this warning. Air above the quarry's original surface, recorded excavation and already acknowledged openings do not count toward the threshold. The opening may be a gap or shaft rather than a cave.

Inspect the reported position, make the opening safe as needed, then choose **Resume after checking** in the Quarry Totem's Settings. Pauses saved before this update remain paused until you resume them. Fluid, protection and safe-access checks apply independently of the void threshold.

They place spaced torches on permanent outside walls as they descend, instead of covering temporary floors with lights. Old floor torches are recovered when they obstruct excavation. Keep torches stocked.

Supply messages name the missing pickaxe or materials and quantities. When a Runnerton belongs to the network, Quarrytons request supplies and use their own storage instead of visiting another building. **Details** explains a blocking shortage.

[Mining problems](../troubleshooting.md#mine) · [Minington strip mines](minington.md)

<a name="generated-building-link-start" />

[Building preview and material costs: Quarry](../worksites/quarry.md#building-materials)

<a name="generated-building-link-end" />

## Outfit colors

Helmet paint, apron, goggle band and boots vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)

Quarrytons finish entering or leaving the ladder before resuming excavation or supply trips. Workers sharing a shaft wait beside its approach rather than crowding the ladder opening. The lowest rung stays at the current walking level.
