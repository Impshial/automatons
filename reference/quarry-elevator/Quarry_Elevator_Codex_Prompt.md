# Implement the quarry elevator and build a new quarry schematic

Work in the Automatons Minecraft 1.20.1 Forge repository. Deliver a functioning Quarryton elevator and a **brand-new, complete quarry schematic** that includes it. The new schematic must be the quarry that players preview, place, and have built through the existing totem workflow. Use the supplied pictures as the build reference. Trace the current quarry schematic loader, rotation and pivot conventions, Builderton material accounting, Quarryton navigation, layer progression, and save format before choosing implementation classes.

## 1. Build the replacement quarry

Import the supplied Quarry_Elevator.schem as the block-by-block source of truth. It is a complete Sponge v2 schematic for Minecraft 1.20.1 based on the active revision 4 quarry template. Convert it into the runtime building template and other derived assets the repository requires. Use the current quarry as a reference for the building, work area, storage, fence line, and totem anchor. Preserve the established quarry layout and dimensions wherever the elevator does not require a change. Include the complete quarry in the new file. A separate elevator-only schematic would leave the old opening and navigation in the active build.

Viewed **from inside the pit looking toward the quarry building**, put the elevator in the rim **to the right of the former ladder**, beside the building, at the green rectangle in reference 01. Remove the ladder and its shaft from the new design. Fill the former opening in front of the building, continue the cobblestone rim and fence through that spot, and remove any excavation or AI logic that recreates the old access hole. Retain access between the building and the new upper entrance.

| Part | Build requirement |
| --- | --- |
| Housing | A 4×4-block outer footprint with log corner posts and log beams. Use plank walls at the back and on the enclosed sides. Match the openings in the reference photos. |
| Riding space | A clear 2×2 standing area within the frame, with headroom for Quarrytons. |
| Moving floor | One rigid plank platform, two blocks wide and three deep. The interior occupies 2×2 and the extra 2×1 row forms the threshold. All six cells travel together. |
| Upper entrance | Provide a walkable side entrance from ground level beside the quarry building, as shown in reference 05. Dock the platform flush with the approach. |
| Lower entrance | Open toward the pit so workers can wait on solid ground directly in front of the shaft, board, and step off at the active floor. |
| Overhead assembly | Use the fence pieces and plank cap shown in references 03 and 04 to suggest the cable mechanism. The frame, walls, and overhead structure remain fixed while the floor travels. |

Define the two boarding approaches, the platform footprint and the shaft using coordinates local to the schematic. Rotate these with the quarry. Update the ghost preview, construction plan, materials, and completion logic so the preview matches the completed build. Initialize exactly one working platform when the lift is ready. While it is away from the upper dock, the building system must recognize those six cells as moving equipment and avoid placing replacement planks there. Keep the platform materials in the build cost exactly once. Keep existing quarries in old saves usable. If they lack the new housing, preserve their existing access and avoid rewriting player builds on world load.

### Coordinates in the supplied schematic

Coordinates here are zero-based file indices in (x, y, z) order. The template is 17 wide, 8 high, and 26 long. Use the existing anchor at (8, 1, 0). For metadata expressed in the existing quarry's logical coordinates, add (-1, -1, 0) to file indices. Preserve the modded totem and the 16 empty chest blocks. Follow the repository's schematic convention for structure_void cells (leave terrain untouched) and explicit air (clear). The entire 15×15 working area is initially untouched terrain.

The former shaft mouth at (8, 0, 9) is sealed with cobblestone and fenced above. The new housing occupies x=12..15 and z=6..9. The six docked floor blocks are x=13..14, y=0, z=7..9, including the threshold at z=9. Replace exactly these six static authoring planks with the single runtime platform when the build completes. Their upper surface is y=1. Workers enter the upper dock from the west at x=12, z=7..8. At the lower landing they enter from the pit side at z=10, outside the platform footprint. Derive shaft extension cells from that footprint. On a rotated build apply the existing building transform to all reference positions and directions.

## 2. Make motion visibly smooth in both directions

This is a physical ride. From either landing, an observer should see the same wooden deck leave the dock, pass continuously through fractional heights, and settle flush at its destination. A Quarryton’s feet should stay planted on the deck throughout the trip. Apply the same motion to all four cases: a loaded descent, an empty ascent after drop-off, an empty descent answering a call, and a loaded ascent.

Use one server-authoritative movement timeline for the entire platform. Store the departure and destination heights and the progress of the active trip. A moving entity with a platform renderer and passenger support is one suitable implementation if it fits the codebase. Use floating-point vertical positions during travel. Ease briefly into motion, maintain a sensible travel speed on deep shafts, and ease to a stop. Short trips, including a one-block descent, should use a shorter continuous profile. Travel time should increase with distance. The ascent and descent should feel alike.

Render between simulation ticks using partial-tick interpolation or an equivalent synchronized trajectory. Give clients enough information to follow the motion between network updates and to show the correct position when they first observe an active trip. Move collision and riders along that same trajectory. Keep each rider’s horizontal offset on the deck. Suspend ordinary walking, jumping, and path recalculation during transit. Restore navigation after docking. Avoid double-applying vertical movement through both passenger handling and a separate position update.

**Reject** a solution that repeatedly removes and places six plank blocks at integer Y values, teleports riders up or down one block per step, or visually interpolates the floor while passengers snap between levels. Check foot contact from the side while the lift crosses several block boundaries in each direction.

## 3. Let Quarrytons operate it themselves

- The normal idle position is the upper dock. A Quarryton whose next task is below approaches the upper entrance, boards, rides down, and exits onto the active quarry floor. Give other Quarrytons already waiting at that landing an opportunity to share the trip. Use distinct standing spots in the 2×2 riding area. Overflow waits on solid ground.
- At the lower dock, let arriving riders step off first. Once they clear the platform, it automatically returns to the surface. If workers are already waiting to go up, let them board that return trip. An empty platform still returns.
- A Quarryton that needs the surface walks to a reachable waiting spot directly in front of the shaft on the active floor. Reaching the spot calls the elevator. The Quarryton waits there until the platform docks, boards, rides up, and resumes its original task. This requires no player interaction, call panel, button, or control item.
- Workers at the same quarry share one elevator and one outstanding call per landing. A new call during travel must be served at a dock without reversing mid-shaft. A worker that leaves, unloads, or changes jobs must release its spot. A missing rider must never hold the elevator indefinitely.
- Teach the AI that the open shaft is traversable only when the platform is docked at its landing. The waiting and exit spots must be outside the moving footprint. Connect the lift to actual mining and return-to-surface tasks, including existing unloading or resupply trips where applicable.

## 4. Lower the bottom stop as the quarry deepens

Use the quarry’s existing definition of the active working layer. When the Quarryton finishes a layer, have it mine **one horizontal layer of six blocks** immediately beneath the current lower dock across the platform’s **2×3 footprint**. This extends the travel path by **one block vertically**. The six refers to the area removed, not the depth. A platform parked at the surface must not cause the worker to target the top of the shaft.

Reuse Quarryton mining behavior for tool requirements, drops, mining restrictions and depth limits. Have one worker claim the extension per layer. Count already-clear cells toward completion and resume partial work after interruption. Coordinate the work from solid ground with the deck clear of the excavation. Check that all six cells and the new walk-on landing are ready before activating the deeper stop. A blocked cell or unreachable exit keeps the previous valid stop available. Keep an in-flight destination stable and apply the new stop to the next trip that can use it. Ordinary quarry mining must protect the structure and respect the dedicated shaft footprint.

## 5. Verify through normal gameplay

1. Place and complete a fresh quarry through the totem and Builderton. Compare its preview and completed build to the references. Confirm the ladder and old hole are gone. Check rotated placements so both landings still connect on the intended sides.
2. Send one Quarryton down. Watch the loaded descent and empty ascent from the shaft side. Have the same worker call from below and watch the empty descent and loaded ascent. Check a one-block trip and a deeper trip. All four rides should move smoothly, dock flush, and keep riders and collision aligned.
3. Repeat with at least two Quarrytons riding together, then with workers waiting at opposite ends. Confirm orderly boarding and disembarking, no falls, no duplicate journeys, and no stranded worker.
4. Finish two successive mining layers. Confirm that each extension clears only its six cells, lowers the stop by one, and gives the next returning worker a usable landing. Interrupt an extension midway, then resume it.
5. Save and reload during a trip and during excavation. Verify exactly one platform, consistent riders, a valid landing, and mining progress. Check motion from a multiplayer observer if a client is available. Verify the old-save behavior against a quarry built before this change.
6. Run the repository’s relevant build and tests. Report the path and format of the new quarry schematic, how the totem selects it, the movement and passenger implementation, and which in-game checks were performed. Identify any visual checks that still need a Minecraft client.

## Reference images in the package

| File | What to match |
| --- | --- |
| references/01-placement.webp | Green placement rectangle relative to the building, rim, and old ladder |
| references/02-upper-dock.webp | Pit-facing front and the platform parked at the rim |
| references/03-back.webp | Rear plank wall, log frame, and overhead assembly |
| references/04-overhead.webp | Frame footprint, fence pieces, and plank cap |
| references/05-surface-entry.webp | Ground-level side entrance beside the quarry building |
| references/06-lower-dock.webp | Platform flush with the pit floor and an open approach |
