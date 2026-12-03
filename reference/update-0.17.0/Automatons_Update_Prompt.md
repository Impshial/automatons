# Automatons update | Lumina, Pedestal networks, Loader, infusion, and quarry elevators

Implement these changes in Impshial/automatons on codex/full-expansion for Minecraft 1.20.1 Forge. The reference checkout is 0.16.2 at 8e1fa982422dc537e921ad12e4a2f8264a1a9449. Work from the current branch and retain later fixes. Deliver working survival gameplay, updated resources, and verification through the normal player and worker interactions.

The package includes the approved 16×16 texture at assets/loader.png, the full replacement quarry schematic at schematics/Quarry_Elevator_Gates.schem, and three screenshots under references/. Use the supplied texture byte-for-byte. The schematic adds two gates to the existing elevator quarry. The screenshots show the intended Pedestal GUI region, the reported raised-platform defect, and the requested gate placement.

## 1. Make one Lumina point equal one millibucket of Luminall

Use **1 mB = 1 Lumina point** wherever energy and fluid interact. A full 250 mB bottle provides 250 points, a 1,000 mB bucket represents 1,000 points, and a full 8,000 mB Tank represents 8,000 points. Keep the bottle a whole serving. Apply existing capacity and overflow rules when drinking or transferring a serving.

This is a unit conversion. Double values expressed in the old point unit so the same fluid, items, or play time buy the same work. Audit player banks, worker operating energy, service reserves, the Machine, source reserves, partial shard infusion, capacities, costs, rates per interval, refill thresholds, healing expenditure, energy rewards, defaults, tooltips, handbook entries and HUD values. Include direct transfers in either direction and conversions performed through automation. For example, a worker spending one old point per 1,200 loaded ticks now spends two points per 1,200 loaded ticks. A bottle still funds 125 such intervals if the worker can accept it. Measure health in its existing units. Preserve physical mB capacities, tank contents, bottle volume, Collector generation in mB per interval and time to fill.

Version the conversion of persisted point data so it runs once, including offline players, unloaded workers, stored items with energy tags, existing full or partial bottles, and fractional balances. Inspect which fields represent points, thirds of points, fluid volumes, or elapsed time before applying migration. A stored 250 mB bottle carrying an old 125-point tag must yield exactly 250 points after upgrade. Convert any legacy config values expressed in points, respecting server customizations. Check repeated world loads and inventory transfers for double conversion, rounding gains and lost fractional credit.

## 2. Require an existing Automaton Pedestal for Totem placement

Use a **128-block horizontal radius** measured between the Pedestal and Totem anchor blocks in the same dimension. Include the boundary. Use squared X/Z distance so diagonal placement follows the same circle. Apply this check at Totem placement and whenever an existing Pedestal is relocated. The Loader uses that same radius. The Infusing Pedestal has a separate eight-block source radius.

If the player has no placed Automaton Pedestal in the dimension, reject the Totem placement before consuming the item, opening the type selector, creating a ghost session, or reserving any land. Show **“Place an Automaton Pedestal first so you can assign Totems to it.”** If the player has a Pedestal but the proposed Totem is outside all eligible networks, explain the 128-block limit. Enforce the range on the server when the ghost moves and again when the player confirms. Preserve the item on failure or cancellation through the existing placement flow.

Link the new Totem and its construction project to the same eligible, player-owned Pedestal at placement. If an older save already contains overlapping regions, preserve established links and require an explicit choice for any new Totem eligible for both networks. Register the project in that network’s Build List immediately, including a Guard Tower with zero assigned workers. A newly placed or moved Pedestal must never automatically adopt existing unassigned Totems. Preserve existing saved links when loading older worlds. Keep legacy unassigned Totems unassigned unless the player takes an explicit assignment action.

## 3. Let the player break and move their Pedestal with its network intact

Every placed Automaton Pedestal has an exclusive 128-block horizontal region, even with zero Totems or an empty Loader slot. When placing a new Pedestal or re-placing a carried one, check the proposed center against every other placed Automaton Pedestal in the same dimension, across all owners and elevations. Both circular regions include their boundaries, so reject placement when squared horizontal center distance is at most 256², including exact contact. Use persistent positions for unloaded Pedestals, exclude the moving network’s own previous position, and validate and register the placement together on the server so simultaneous placements cannot claim intersecting regions.

On overlap, show **“Cannot place Pedestal here. Its region would overlap another Pedestal’s region.”** Block the placement before consuming the item, placing a block, registering a home or acquiring chunk tickets. A failed relocation leaves the carried Pedestal, its contents and all network connections intact. Existing overlaps in older saves can be resolved by moving a Pedestal to a valid position.

A player breaking their Pedestal can pick it up and place it again with the same network identity. Persist its ownership, connected Totems, workers, assignments, build progress, reservations, logistics, installed Loader and inventory contents. Keep one authoritative copy of each item and record. Treat a carried Pedestal as temporarily absent. Stop its chunk-loading tickets while carried and retain enough saved network data to validate its return after logout or restart.

Before consuming the item or changing any world state, validate **every linked Totem** against the proposed Pedestal position, including Totems in unloaded chunks. Use persistent network membership and anchor positions. Reject placement if a Totem would be outside the 128-block radius or in a different dimension. Keep the Pedestal and its contents in the player’s inventory and identify a blocking Totem in the message. A valid placement reactivates the original network, updates workers’ home coordinates and the Loader center, and preserves project progress. Ensure another copy of the same network identity cannot become active simultaneously.

Trace TotemPlacement, Station.configure, StationBlock placement/removal, WorldData home registration, worker home binding, and cleanup paths. Check both the item-in-hand and the server-side records across a move. Existing removal logic marks a home absent and needs to distinguish relocation from permanent loss.

## 4. Add the Loader item and Pedestal inventory slot

Register an item named **Loader**. Copy assets/loader.png into the mod’s item texture directory under that name and supply its item model and localization. Use this shaped recipe for one Loader. The current Lumina Core registry ID is automatons:magica_core.

| Left | Center | Right |
| --- | --- | --- |
| Ender Pearl | Iron Ingot | Ender Pearl |
| Iron Ingot | Lumina Core | Iron Ingot |
| Ender Pearl | Iron Ingot | Ender Pearl |

In the Automaton Pedestal GUI, replace the highlighted Lumina label, bar and point count below the Town button with a row labeled **Loader** and a single item slot at the right. See references/01-pedestal-slot.webp. Accept one Loader. Support insertion, removal and shift-click through the normal container. Keep this slot separate from the six assembly parts and result, including in old inventories and recipe checks.

While installed in a placed Pedestal, keep the chunks intersecting its 128-block horizontal coverage loaded and ticking so workers, collectors and worksite machinery can run while players are away and the server is running. Include edge chunks that contain in-range block centers. Track tickets per Pedestal and reconcile on installation, removal, relocation, restart and chunk reload. Releasing one Pedestal’s tickets must respect coverage from other Loaders. Verify that taking the Loader out or picking up the Pedestal releases its old tickets and that an invalid placement acquires none.

## 5. Let Infusing Pedestals draw from nearby Collectors and Tanks

An Infusing Pedestal with an eligible shard can draw stored Luminall directly from Collectors and Tanks within **eight blocks**, including at exactly eight. Measure center-to-center distance in three dimensions. Use 1 mB per point of shard charge. Permit a nearby reservoir to advance infusion even when the donating player is away. Preserve the existing player and Luminariton infusion paths.

Scan loaded sources efficiently. Accept the registered Luminall fluid, respect existing extraction and permission rules, and draw only as needed for real progress. When several sources are available, use a consistent order. Preserve the intended infusion speed and fair distribution across occupied corners. Coordinate sources within the existing transfer interval so two sources cannot pay for the same progress. Account for sub-point shard progress exactly when a fluid handler transfers whole millibuckets. Preserve any paid remainder across saves. A full shard, empty tank, incompatible fluid or competing extraction must never produce free charge or discard paid energy. Reuse the existing completion and feedback path.

## 6. Fix lower elevator docking and player collision

In the reported quarry, the deck stops one block above the floor and Quarrytons cannot board. Make the top surface of the one-block-thick platform line up exactly with the surrounding walking surface. If feet on the pit floor are at Y=60, the docked deck spans Y=59 to Y=60. Excavate the full 2×3 footprint to that depth. Leave the two solid approach blocks just outside it available for boarding.

Apply this at the first landing, on every layer change and in already-built elevator quarries affected by the offset. Have a Quarryton mine the six footprint cells through normal mining rules and handle partially cleared layers. Publish the new lower stop once the shaft and boarding approach are ready. Derive the digging depth, docking height, waiting positions, AI navigation targets and player call zone from the same floor reference. Quarrytons should walk aboard and off without jumping.

Fix the reported issue where players fall through the moving deck. Use one server-authoritative trajectory for the physical platform, its riders, and its gate positions. Keep server collision aligned with the full 2×3 deck during acceleration, travel and stopping. Synchronize the client view between ticks for a smooth ride in **both directions**. Maintain each supported rider’s relative position and apply platform displacement exactly once. Check normal survival players riding alone, multiple players, and a player sharing with Quarrytons. Boarding and walking off at either dock must work normally. A supported rider must reach the other dock without clipping, snapping between block levels, accumulating fall damage, or needing to jump.

## 7. Add one configurable player elevator key

Resolve the action bar label from the player’s actual Minecraft key mapping, including after rebinding. Choose an available default in the repository’s current key mappings. Use the same key in all three situations.

| Where the player is | Action bar prompt | Result of a key press |
| --- | --- | --- |
| On either of the two solid approach blocks immediately in front of the lower shaft, with the elevator away | Press [key] to call elevator | Queue a call to this quarry’s current lower landing. |
| Aboard the platform while docked at the top | Press [key] to lower elevator | Request a downward ride. |
| Aboard the platform while docked at the bottom | Press [key] to raise elevator | Request an upward ride. |

Entering a player interaction zone displays its prompt. A key press initiates the player request. Clear the prompt when it ceases to apply. Deduplicate repeated calls, validate proximity and dock state on the server, and complete any current trip before serving a queued call. A called deck waits long enough for the caller to board and issue Raise. Allow a short boarding window of about one second after a departure request. A Quarryton already requesting a ride can depart automatically. Show “Elevator departing” while that trip is committed. Give arriving riders time to walk off before reversing. Keep the idle return to the surface after a worker drop-off when there is no waiting caller or rider to serve.

Player calls operate the elevator directly. Quarrytons actively mining keep their mining target, progress, and work state. A lone player can descend, leave the deck, call it back later, and ride up with no Quarryton present. Keep the existing automatic worker call, boarding, shared rides and unloading behavior. Resolve simultaneous worker and player requests without reversing mid-trip, stranding a caller, or waiting indefinitely for a caller who has left.

## 8. Build and operate two oak fence gates

Use schematics/Quarry_Elevator_Gates.schem as the updated complete quarry authoring asset. The two closed oak fence gates sit over the two protruding planks at the pit-facing edge, matching references/03-elevator-gates.webp. In the unrotated schematic the gates occupy (13, 1, 9) and (14, 1, 9). Both face south toward the pit. Preserve rotations through the totem preview, Builderton construction, runtime building template, and handbook representation. Add exactly two oak fence gates to the construction materials. The Buildington places them during construction.

The gates are part of the moving platform. Include them in the same handoff that converts the paid planks into the runtime deck. Their visual position, open state and collision must agree. Close both at the upper dock and throughout travel. Open both together only when the platform has stopped flush at the lower landing, for both empty calls and occupied descents. When the pair transitions from closed to open, play the vanilla oak fence gate opening sound once at the platform on the blocks sound channel for nearby players. Have the server broadcast it for both called and occupied descents. Remaining docked, syncing an already-open gate to a client, and reloading an open gate must stay silent. Keep them open while riders cross the threshold. Close them immediately before ascent, once the threshold is clear. Keep the side entrance usable at the upper dock. Avoid static duplicate gates, repair jobs rebuilding gates left behind in midair, or manual gate toggles leaving the elevator in an invalid state. Support existing completed elevator quarries through the existing construction/upgrade mechanism and prevent duplicate supply charges or platforms after a reload.

## Acceptance checks

1. Migrate an old save with points, thirds, charged items and stored fluid. Reload twice. Drink a 250 mB bottle, transfer a bucket, and compare worker lifetime and infusion duration against the old balance.
2. Try placing a Totem before placing a Pedestal. Verify the error, retained item, and absence of a project or reservation. Place a Pedestal and try Totems at horizontal distances 128 and 129, including with different elevations. Place a Guard Tower and verify its Build List membership without a worker. Test new Pedestals with center separations of 255, 256 and 257 blocks along one axis. Reject the first two with the overlap error and accept the third if otherwise valid. Cover diagonal offsets, different elevations, other owners, an unloaded Pedestal, separate dimensions and simultaneous attempts. Verify that a pre-existing unassigned Totem stays unassigned.
3. Move a working Pedestal with a Loader, an active build and workers. Try an invalid move that would exclude a linked Totem in an unloaded chunk. Separately try a move that keeps all Totems in range but intersects another Pedestal’s region. Verify both refusals preserve the carried item, its network identity and contents. Then place it at a valid location and verify inventory, projects, return-to-home navigation and chunk tickets across restart.
4. Craft the Loader with the stated recipe, inspect the approved texture in the right-hand slot, leave player simulation range, and verify actual worker progress. Place two valid Pedestals just over 256 blocks apart with their coverage reaching different blocks of the same edge chunk. Remove one Loader and verify that the other keeps its ticket for that chunk.
5. Infuse from a Collector and from a Tank, with the player away. Test eight blocks, just outside eight, low fluid, fractional progress and mixed donors. Reconcile actual mB removed against actual shard charge.
6. Build the gated quarry through the Totem and a Buildington. Compare the ghost, finished build, materials and gate orientation for rotated placements. Verify the reported one-block lip is gone on an existing quarry and stays gone after two more layers.
7. In survival on a multiplayer server, call the elevator while a Quarryton is mining and watch it continue its task. Ride down and up alone, then share a trip with workers. Test a deep shaft, a remapped key, gates at both docks, and save/reload during travel. Listen at the lower dock on both an empty call and an occupied descent. Each opening should be audible once, including to a nearby observer, with no repeat while docked. Verify feet stay supported and crossing the lower threshold works in both directions.

Run the repository’s relevant build and existing checks. Add focused regression coverage for the unit migration, network identity, and docking/collision failures. Report which checks passed, which actions were observed in a game client, and anything still awaiting in-game verification.
