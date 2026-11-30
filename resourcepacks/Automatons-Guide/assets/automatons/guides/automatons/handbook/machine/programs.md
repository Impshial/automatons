---
navigation:
  title: "Attachments and Programs"
  parent: "machine/index.md"
  position: 1
  icon: "automatons:program"
item_ids:
  - "automatons:program"
  - "automatons:blade_attachment"
  - "automatons:bore_attachment"
---

# Attachments and Programs

## Choose an attachment

The **Blade** clears soft terrain, plants and natural trees. It cannot mine blocks that require a pickaxe. Harvested vegetation can add Lumina to the engine.

The **Bore** cuts a tunnel **three blocks wide and three blocks high**, leaving the floor in place. It mines any breakable material, including logs, plants, dirt, grass, sand, gravel and stone. **Bedrock and other unbreakable blocks** stop it. Its recipe needs **three undamaged Diamond Pickaxes**. Drops follow the appropriate diamond-tier tool rules. Boring does not generate Lumina.

After each cut batch, the Bore pauses for **at least one second** to let sand and gravel fall. It waits longer while blocks are falling overhead, then mines material that refilled the same cutting area before advancing. This wait survives pausing and reloading. Container contents drop normally; the container block or packed Shulker Box goes into cargo. Protection, fluids, fuel, cargo capacity and safe ground still limit operation.

<Recipe id="automatons:blade_attachment" />
<Recipe id="automatons:bore_attachment" />

## Clear a chunk

Install the Blade and select **Chunk** mode. Select the current chunk, check its yellow outline, then choose **Start Work**.

The Machine clears the surface within that **16×16 chunk**. It does not dig a quarry or continue into another chunk. Leave turning space around the edges. A tree crossing the boundary can stop the job until you clear the obstruction.

An [Operatorton](../professions/operatorton.md) can return to unload and continue work. An unattended Machine requests Runnerton collection when its cargo is full.

## Write a Program

<Recipe id="automatons:program" />

Insert a Program in **Controls**, then open **Program**. Name it and enter instructions. Put each instruction on its own line to make the route easier to read.

| Instruction | Action |
| --- | --- |
| N, S, E, W | Face that compass direction |
| N10, E3 | Face that direction and move the given number of blocks |
| . | Wait one second |
| ... | Wait three seconds |
| DROPOFF | Retrace the route to the saved start and unload |

For example:

```text
N10
E3
...
DROPOFF
```

This travels ten blocks north, then three east, waits three seconds and returns to unload.

Use **Check** to find errors and **Save** to store the instructions. **Save & Start Work** saves the Machine's current position as the starting point and begins the route.

Distances must be whole numbers from **1 to 4,096**. Instructions do not loop. The route preview shows the Machine's width, but you still need to check the terrain.

## Unloading and resuming

Place receiving chests within **four blocks of the start**, outside the Machine's route. Network unloading points within six blocks can also be used. If storage is full, make room before work can continue.

After **DROPOFF**, the next movement begins at the saved start.

**Pause** keeps progress; **Resume** continues it. **Start Work** begins again, and **Cancel** discards the remaining job. Keep the same Program installed and unchanged while a job is paused.

After a world reload, the Machine is parked with its progress saved. If you drove it away from a paused job, return it to the position and facing where it paused before resuming.
