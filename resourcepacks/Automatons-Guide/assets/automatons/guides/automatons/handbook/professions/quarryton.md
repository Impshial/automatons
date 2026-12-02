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

Rows alternate direction, so each row starts at the end of the previous row. Colleagues reserve separate rows. The fenced pit has a shared elevator beside the surface building.

## Before digging

Let a Buildington finish the surface site. Supply a **usable pickaxe**, **torches** and filler blocks such as cobblestone or dirt.

A Quarryton will not start without a pickaxe. A shovel helps with soil but cannot replace it. Harder blocks need the appropriate pickaxe tier; keep replacements available when tools break.

## Access and safety

**Only Quarrytons may enter the fenced excavation or its access shaft.** Builders, Guards, Runnertons and every other profession stay outside, including during combat, emergencies, recalls and deliveries. This applies while construction is unfinished or paused too. The surface hut and storage remain accessible; Builders construct from their supply-chest position outside the site.

If an older save leaves another worker trapped inside, it is moved to safe, loaded ground outside the fence with its inventory, charge and assignment preserved. If no safe exit exists, clear supported ground with headroom outside the fence; recovery retries every five seconds.

The Builder constructs the elevator housing and its six-plank platform as part of the quarry. Up to four Quarrytons share its 2×2 standing area. Workers board at the side entrance above ground and leave toward the pit below. No call button or player operation is needed.

Workers returning to storage, supplies, shelter or safety call the elevator by reaching the lower waiting area. Arriving riders leave first. After drop-off the platform returns to the upper dock, taking waiting upward passengers when space is available. Overflow waits on solid ground.

After a complete mining layer, one Quarryton clears one layer of six blocks beneath the lower stop. Those blocks produce normal drops and use the worker's tools. The next stop becomes available only when all six cells and the walk-on landing are clear. Interrupted excavation resumes from the remaining cells. Travel and passenger positions are saved.

Keep both entrances and the shaft clear. **Elevator landing blocked** means the approach needs solid footing and headroom. **Elevator travel blocked** means something obstructs the moving deck or its passengers. A blocked extension leaves the previous stop available. Quarrytons stop at dusk and retreat from attacks using the elevator; Guards remain outside the pit.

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
