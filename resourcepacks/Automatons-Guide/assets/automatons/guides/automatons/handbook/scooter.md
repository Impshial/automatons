---
navigation:
  title: "Utility Scooter"
  parent: "index.md"
  position: 13
  icon: "automatons:utility_scooter"
item_ids:
  - "automatons:utility_scooter"
  - "automatons:wheel"
  - "automatons:rubber"
---

# Utility Scooter

Place the scooter on solid ground with clear space. Right-click with a Luminall container to refuel, a dye to repaint, or an empty hand to ride.

Use **Vehicle engine** in Controls (default **R**) to start or stop. **W** accelerates, **A/D** steer, and **S** stops the engine and begins coasting. **Shift** dismounts. A stop on clear level ground coasts at least one block; an obstruction stops the vehicle. One-block rises are climbed automatically when headroom allows.

The right dashboard's circular gauge shows fuel from **E** to **F**, with quarter marks. The separate lamp lights while the ignition is on. Both work while parked; there is no vehicle menu. The tank holds four buckets of Luminall. Top speed is twice normal player sprint speed, independent of worker speed commands and modules.

## Assign and carry

Select an owned Automaton with the Wand's assignment mode, then use the Wand on the stopped, empty scooter. Its visible name identifies the assigned worker. Players can ride an assigned scooter when free.

Sneak-use the Wand's pickup mode, or sneak-hit the stopped, empty scooter, to pack it. Fuel, paint and assignment are preserved. Give the packed item to the assigned worker's cargo.

Riders look ahead on clear, supported ground and slow down for corners and parking.

On suitable loaded trips of at least 12 blocks, the worker deploys and rides the scooter, parks near the destination and finishes on foot. It stows the scooter only after stopping. Full cargo leaves the scooter parked; the worker returns within reach to retrieve it when space becomes available. Assigned scooters stay in cargo during ordinary unloading.

If a rider makes no progress for three seconds, it stops, dismounts and packs its scooter when cargo space permits. It continues on foot around parked scooters. Riding resumes only after at least ten seconds and moving six blocks away from the obstruction.

## Recipes

Smelt one Slimeball into one Rubber. Four Rubber and one Iron Ingot craft two Wheels. Wheel recipes accept other items in the shared `forge:rubber` tag.

<Recipe id="automatons:rubber" />
<Recipe id="automatons:wheel" />
<Recipe id="automatons:utility_scooter" />

The scooter recipe requires an empty Tank, including its bottle slot. Newly crafted scooters are empty and unassigned.
