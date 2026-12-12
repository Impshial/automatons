---
navigation:
  title: "Automaton Pedestal"
  parent: "network/index.md"
  position: 1
  icon: "automatons:pedestal"
item_ids:
  - "automatons:loader"
  - "automatons:pedestal"
---

# Automaton Pedestal

Place a new Pedestal to preview the [Pedestal Hall](../worksites/pedestal-hall.md). Move or rotate the ghost, lock it, then inspect and approve it. Cancel to recover your Pedestal. Approval places the working Pedestal immediately. Assemble your first Automaton, place a Builder’s Workshop and assign a Builder. The Builder completes the workshop first, then constructs the hall around the Pedestal. The Automaton Pedestal is your network's home. Use it to assemble workers, open the town overview and call everyone back.

<Recipe id="automatons:pedestal" />

## Assemble an Automaton

Place six [body parts](../items/components.md) in the body-shaped slots: a head at the top, a torso between two arms, and two legs below. Each body-part slot holds **one item**. Take the assembled Automaton from the **Result** slot and place them nearby.

<Recipe id="automatons:automaton" />

For a Guardian, use six armored parts. You cannot mix armored and ordinary parts.

<Recipe id="automatons:guardington" />

Both recipes are assembled here at the Pedestal.

## Check your town

Click **Town** for an overview of this Pedestal's network.

| Tab | What it shows |
| --- | --- |
| Buildings | Worksites, construction status and assigned workers. Click a building heading to expand or fold its worker list. |
| Guards | Guardians, their assignments, health, energy and current task. |
| Errors | Reported problems, the affected block and coordinates, and what needs fixing. |

Worker entries show health, charge, status and location. Loaded workers update live. **Last known** means the worker or building is unloaded, so the information may be out of date. Workers without a listed building appear in a separate group.

Scroll to see more entries. Press **Esc** or click **X** to close the overview.

## Network perimeter

Choose **Show Perimeter** to see the 17 × 17 chunk network boundary. A bright yellow line follows the ground, runs up and down block faces, and sits on the surface of water, lava and other fluids. Trees, crops, flowers and grass are ignored. With JourneyMap installed, the same yellow boundary appears on the minimap and fullscreen map. Choose **Hide Perimeter** to turn it off.

## Call workers home

**Call All Home** interrupts jobs and brings workers back. Guardians stay outdoors, patrol around home and defend the area within ten blocks. Choose **Resume Work** to release the recall. Workers still wait for daylight and safety before leaving night shelter.

Keep the route home open so workers can walk back.

## Check construction supplies

Open **Build Lists** and select a project to see its materials. The list includes unfinished buildings and mine infrastructure, including paused projects. Completed projects disappear from the list.

See [Building Worksites](../worksites/index.md) for an explanation of the material columns.

## Appearance

Use [Character Designer](character-designer.md) for pending body and eye choices at the Pedestal, or uniform colors and accessories on an assigned ordinary worker.

## Network region and relocation

Place your Pedestal before placing Totems. Each new Totem must be inside the **17 × 17 square of whole chunks** centered on its owned Pedestal in the same dimension. Height does not change the distance. A Guard Tower joins the Build List immediately, even with no assigned workers. Older unassigned Totems stay unassigned. Existing links retain their owners. Place new Totems outside shared chunks.

Neighbouring territories may share an edge. Their center chunks must be at least **17 chunks apart** on either the X or Z axis. Both territories include all four corner chunks. Shared chunks in older settlements retain their links and block new placements.

Break your Pedestal to carry its network, assembly contents and installed Loader. Workers retain their assignments; the carried network pauses. Place it where every linked Totem remains in range and its region does not overlap another Pedestal. An invalid placement keeps the item intact and reports the blocking Totem or region.

## Loader

<ItemImage id="automatons:loader" scale="3" />

<Recipe id="automatons:loader" />

Put one **Loader** in the separate slot below **Town**. It keeps all 289 chunks in the Pedestal’s territory loaded and ticking while the server runs. Workers, Collectors and machinery can continue while players are away. Removing the Loader or carrying the Pedestal releases that network's tickets. Replacing a valid carried Pedestal restores coverage at its new location. The hall stays at its approved site when the Pedestal moves.

The Loader label and slot are centered together. Open **Town** to see worksite details and reported problems.

The recipe makes one Loader from **four Ender Pearls, four Iron Ingots and one Lumina Core**: pearls in the corners, iron at the four edge centers, and the core in the center.
