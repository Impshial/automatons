---
navigation:
  title: "The Machine"
  parent: "index.md"
  position: 8
  icon: "automatons:lumina_engine"
item_ids:
  - "automatons:packed_machine"
  - "automatons:machine_frame"
  - "automatons:machine_track"
  - "automatons:attachment_mount"
  - "automatons:operator_station"
  - "automatons:cargo_compartment"
  - "automatons:lumina_engine"
---

# The Machine

The Machine clears land with a **Blade** or digs a **3×3 tunnel** with a **Bore**. Drive it yourself, give it a Program, or assign an Operator. It has **108 cargo slots** and one seat.

## Build the Machine

Build two **3×4 layers**. In both tables, the first row is the front and the last row is the rear. Left and right are viewed from behind the Machine.

**Bottom layer**

| Left | Center | Right |
| --- | --- | --- |
| Frame | Frame | Frame |
| Track | Frame | Track |
| Track | Frame | Track |
| Track | Frame | Track |

**Top layer**

| Left | Center | Right |
| --- | --- | --- |
| Frame | Attachment Mount | Frame |
| Cargo Compartment | Operator Station | Cargo Compartment |
| Cargo Compartment | Tank | Cargo Compartment |
| Frame | Lumina Engine | Frame |

You need **ten Frames, six Tracks, four Cargo Compartments, one Attachment Mount, one Operator Station, one Tank and one Lumina Engine**.

The Attachment Mount uses one additional Frame. Craft three batches of Frames and two batches of Cargo Compartments for a bare Machine.

Right-click the completed assembly with the Wand in **Assign** mode. It becomes a parked Machine. If it has no home, select a Pedestal in **Controls**.

## Fuel and equipment

Right-click the body to open **Controls**. Install a Blade or Bore before starting work. Pause work before changing attachments.

Refuel by right-clicking with a Luminall Bottle, bucket or filled Tank, or put the container in the refueling slot. The engine holds **20,000 Lumina**. Bottles empty in one action only when the whole serving fits. Bulk Tanks transfer only what fits and retain the excess.

## Drive it yourself

Board through the empty Operator Station or use **Board empty seat** in Controls.

| Default control | Action |
| --- | --- |
| R | Start or stop the engine |
| I | Open Controls while riding |
| Movement keys | Drive forward, reverse and turn |
| Sneak | Dismount and park |

The driver display shows your current key bindings. Wait for the engine to finish starting before moving. Starting the engine does not resume a paused job.

The whole Machine must stay within **48 horizontal blocks of its home Pedestal**. It can cross full-width one-block steps, but stops at fluids, gaps, protected work and unloaded terrain. Leave room for its three-block width and turns.

## Cargo and moving the Machine

**Storage** has two pages. Runners on the same network can collect its cargo.

To pack the Machine, dismount and **sneak-right-click it with the Wand** in any mode. Place the packed item on clear, solid ground to reform it. Cargo, attachments, fuel and the Program stay inside. After moving it this way, start a new job from its new position.

To dismantle it into components instead, **sneak-hit it while parked with an empty seat**.

<SubPages icons={true} />

## Component recipes

<Recipe id="automatons:machine_frame" />
<Recipe id="automatons:machine_track" />
<Recipe id="automatons:attachment_mount" />
<Recipe id="automatons:operator_station" />
<Recipe id="automatons:cargo_compartment" />
<Recipe id="automatons:lumina_engine" />

[Tank recipe](../magic/luminall.md) · [Assign an Operator](../professions/operatorton.md)
