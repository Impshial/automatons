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

Placing a new Automaton Pedestal creates a network and shows a guide reminder for five seconds before it fades. The Automaton Pedestal is your network's home. Use it to assemble workers, open the town overview and call everyone back.

<Recipe id="automatons:pedestal" />

## Assemble an Automaton

Place six [body parts](../items/components.md) in the body-shaped slots: a head at the top, a torso between two arms, and two legs below. Each body-part slot holds **one item**. Take the assembled Automaton from the **Result** slot and place them nearby.

<Recipe id="automatons:automaton" />

For a Guardington, use six armored parts. You cannot mix armored and ordinary parts.

<Recipe id="automatons:guardington" />

Both recipes are assembled here at the Pedestal.

## Check your town

Click **Town** for an overview of this Pedestal's network.

| Tab | What it shows |
| --- | --- |
| Buildings | Worksites, construction status and assigned workers. Click a building heading to expand or fold its worker list. |
| Guards | Guardingtons, their assignments, health, energy and current task. |
| Errors | Reported problems, the affected block and coordinates, and what needs fixing. |

Worker entries show health, charge, status and location. Loaded workers update live. **Last known** means the worker or building is unloaded, so the information may be out of date. Workers without a listed building appear in a separate group.

Scroll to see more entries. Press **Esc** or click **X** to close the overview.

## Network perimeter

Choose **Show Perimeter** to see the 128-block network boundary. A bright yellow line follows the ground, runs up and down block faces, and sits on the surface of water, lava and other fluids. Trees, crops, flowers and grass are ignored. Choose **Hide Perimeter** to turn it off.

## Call workers home

**Call All Home** interrupts jobs and brings workers back. Guardingtons stay outdoors, patrol around home and defend the area within ten blocks. Choose **Resume Work** to release the recall. Workers still wait for daylight and safety before leaving night shelter.

Keep the route home open so workers can walk back.

## Check construction supplies

Open **Build Lists** and select a project to see its materials. The list includes unfinished buildings and mine infrastructure, including paused projects. Completed projects disappear from the list.

See [Building Worksites](../worksites/index.md) for an explanation of the material columns.

## Appearance

Use [Character Designer](character-designer.md) for pending body and eye choices at the Pedestal, or uniform colors and accessories on an assigned ordinary worker.

## Network region and relocation

Place your Pedestal before placing Totems. Each new Totem must be within **128 blocks horizontally** of its owned Pedestal in the same dimension. Height does not change the distance. A Guard Tower joins the Build List immediately, even with no assigned workers. Older unassigned Totems stay unassigned. If older network regions overlap, choose a Pedestal when placing a Totem.

New Pedestal regions cannot overlap or touch another placed Pedestal's region, including another player's or an unloaded Pedestal. Along one axis, centers must be at least **257 blocks apart**.

Break your Pedestal to carry its network, assembly contents and installed Loader. Workers retain their assignments; the carried network pauses. Place it where every linked Totem remains in range and its region does not overlap another Pedestal. An invalid placement keeps the item intact and reports the blocking Totem or region.

## Loader

<ItemImage id="automatons:loader" scale="3" />

<Recipe id="automatons:loader" />

Put one **Loader** in the separate slot below **Town**. It keeps chunks intersecting the Pedestal's 128-block region loaded and ticking while the server runs, including chunks at the circular boundary. Workers, Collectors and machinery can continue while players are away. Removing the Loader or carrying the Pedestal releases that network's tickets. Replacing a valid carried Pedestal restores coverage at its new location.

The Loader label and slot are centered together. Open **Town** to see worksite details and reported problems.

The recipe makes one Loader from **four Ender Pearls, four Iron Ingots and one Lumina Core**: pearls in the corners, iron at the four edge centers, and the core in the center.
