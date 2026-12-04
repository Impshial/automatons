# Automatons | Town infrastructure, worker upgrades and utility scooters

Implement these features in the current Automatons Forge 1.20.1 project. Read the project's existing placement, claims, path, inventory and vehicle code first. Use the existing Builder profession (Buildington) for designated bridges and repair jobs.

## 1. Builder repair requests

Any automaton that encounters a broken part of its worksite or a piece of registered town infrastructure it uses can file a repair request. Show it in the existing Requests list with the site, damaged part, required materials, status and assigned Builder. Reuse the existing request details view. A Builder claims the job, obtains real supplies through the usual network, makes the repair and closes the request so the affected worker can resume.

Use the recorded schematic or approved infrastructure plan to identify damage. Merge duplicate reports, resume pending work after reload, and recognize repairs already made by a player. Coordinate with the Landscaper's existing route repairs so the same damage is paid for once. Preserve stored items, protected blocks and intentional replacements. An unloaded location is unknown until it can be checked.

## 2. Bridges with a live two-bank preview

**Placement sequence**

1. The player places a Totem on the starting bank, selects **Bridge**, chooses **Wood** or **Cobblestone**, selects a width of **3, 4 or 5**, and presses **Place**. Record the original Totem location as the first anchor. Keep it fixed throughout preview.
2. Immediately show a translucent block-by-block bridge growing from that anchor. As the player aims or moves across the water, extend or shorten the preview with actual deck blocks, stair shapes and facing, and connected fence railings along both sides. Use the water or bank under the aim as the candidate span even when beyond ordinary block interaction reach. Update as the snapped position changes. Browsing a span must work from the starting bank.
3. Upon reaching suitable dry ground on the opposite bank, show a second movable anchor that follows the aim between valid landing blocks. Its landing surface must be at or below the starting landing surface. Show an invalid preview or reason for a higher endpoint, insufficient clearance, obstruction, inadequate room for stairs, or a protection conflict. Open water can preview a partial span but cannot be confirmed as a landing.
4. Right-click once to freeze the full preview for inspection. Walking or turning leaves it frozen. Right-click again to confirm and queue one project for the Builder. Allow repositioning or cancellation before confirmation, using familiar Totem controls. A held click must never skip inspection. Use one Totem and one project, including both landings.
5. Generate one block plan used for the preview, server-side validation, materials bill, construction, navigation and later repair. Validate both banks and the whole footprint again on confirmation. Build with supplied materials from supported positions. Open the finished crossing to the town path network. Preserve existing automatic short Landscaper crossings.

**Dynamic Build List.** Recalculate a live material estimate whenever the snapped preview changes length, width, material or landing height. Freeze that estimate with the ghost. On confirmation, count the unique required placements in the approved block plan by actual item and quantity. Count deck blocks, both fence runs, stairs and planned landings. A stair occupies its own deck position. For example, at clear width three, adding one straight interior deck row over empty space adds five deck blocks (including the two outer blocks beneath the rails) and two fences, provided the approaches stay the same. If matching blocks already satisfy parts of the plan, credit them using the existing Builder rules. Only confirmation creates the construction request. The Builder's existing Build List then shows the approved project and its remaining materials.

**Bridge geometry**

Measure both anchors at the walkable bank surface. For start height A and end height B, require B ≤ A. Rise exactly two blocks from the starting bank using stairs, run the level deck at A + 2, then descend 2 + (A − B) blocks using stairs. Equal banks get two blocks of rise/descent on each side. If the far bank is three blocks lower, it gets five blocks of descent. Show both approaches including their rails and landings in the final ghost. Maintain at least two clear blocks between the water surface and the underside of the level span. If this conflicts with the fixed height or terrain, show the reason before confirmation.

Width convention proposed for this draft: 3, 4 or 5 clear walking blocks between the fence lines. Label the selector **Clear width** and show the total in the preview. Use appropriate plank or cobblestone decks and matching stairs, with fences as railings on both bridge types.

## 3. Two upgrade slots per automaton

Give every automaton two swappable upgrade slots on its Inventory tab. Both accept the same four module types. Each slot holds one module and a worker can equip two different types in either order. A Hunter might use Speed and Health while a Quarryton uses Inventory and Charge. Both slots are optional. Players can equip modules through the normal inventory interaction.

**Speed.** At the default command setting, a worker operates at its profession's normal 1× rate. Equipping Speed in either slot gives that worker a 1.5× rate, halfway between command settings 1 and 2. Use the existing `WorkerSpeed` logic behind `/automatons setspeed` for on-foot movement and every work action the command already scales. Preserve each profession's base pace, including the Runnerton's walk speed. Support a fractional effective multiplier throughout the calculation. Round work durations up to whole ticks with a minimum of one tick. A 30-tick action takes 20 ticks with Speed equipped. Removing the module immediately restores the normal rate at setting 1.

Keep command permissions and saved test settings intact. For operator testing, settings 2 through 5 take precedence and retain their existing rates. Returning to setting 1 restores the equipped rate. Equipping a module changes only that worker and never writes a command setting.

**Inventory** adds usable cargo slots on top of profession capacity. **Health** increases maximum HP. **Charge** increases maximum operating Lumina. Keep the bonus values centralized for balancing. Cargo transfers, unload trips and the GUI must use the same effective capacity. Block removal of Inventory if the remaining slots cannot hold all carried items. Repeated Health or Charge swaps must never refill the worker.

Persist both slots across saves, packing and profession changes. Load existing workers with empty slots when upgrade data is absent and preserve existing cargo and retired items. In a disposable world, verify both example loadouts, swap their slot order, reload the world and remove one module while the other stays active. Check walking and a timed work action at 1×, 1.5× and operator setting 2 (2×), then return to setting 1 and confirm the equipped rate resumes.

## 4. Landscaper path stairs

At one-block elevation changes on paths, place actual correctly oriented stair blocks across the walking lanes. Support consecutive rises and travel in both directions. Use supplied material, retain headroom and recognize the completed stairs during path use and repair. Reuse existing good stairs where possible. Suggested palette: cobblestone on dirt paths and matching wooden stairs on timber approaches.

## 5. Luminall-powered utility scooter

Use the supplied images under `references/scooter/` as the visual reference for a Vespa-style Minecraft vehicle. Capture the body silhouette, front leg shield, step-through frame, saddle, wheels and handlebars at a scale that works with players and automaton riders. Give it a cute, quiet motor with audible start, running and coast-down states. Let the actual references guide the proportions and details.

- All scooter interactions take place directly in the world. The scooter has no GUI. Its sole player-facing fuel readout is a small circular analog dial on the right side of the rider-facing handlebar dashboard, modeled on the E/F fuel dial in the two dashboard photos. Give it a contrasting pivoting needle and five fixed marks around the arc: E, ¼, ½, ¾, F. The needle points to the actual remaining proportion and moves smoothly between markings as Luminall is added or consumed. It remains readable when parked. A separate dashboard lamp lights while the ignition is on and goes dark when switched off. Both instruments must be legible from the seated player's first-person view. Omit fuel values and bars from the riding HUD, tooltips, Jade overlays, chat and packed item's display.
- Right-click the deployed scooter with any Minecraft dye to repaint its body panels, including the leg shield, front fender and rear cowling. Apply this interaction before mounting. Keep the seat, tires, trim, lamps and gauge readable in their own materials. Sync the new color to nearby players and preserve it with fuel and assignment across storage, redeployment and world reloads. Check a dye change with a partly filled tank: the paint should change immediately and the needle should continue to show the same fuel level.
- Players can ride it. Every automaton profession can ride a scooter assigned to that specific worker. Support a visible assignment through the existing Wand pattern. An assigned scooter can be ridden by a player when free. Only one rider can occupy it at a time.
- Use the same seated rider pose and mounted animations as riding a horse for players and every automaton profession. Adapt the pose to the scooter's proportions so the rider sits on the saddle, faces forward, reaches the grips and rests both feet on the floorboard. Keep the rider seated while parked, accelerating, turning and coasting. Resume normal on-foot animations on dismount. In a disposable world, check a player in third person and an assigned automaton through a full ride, and confirm the seated player's view of the dashboard.
- Provide simple start, accelerate and stop actions, using normal directional steering. Move and turn smoothly across ordinary terrain, roads, stairs and bridges. Climb a one-block rise without manual jumping when there is headroom. Target a top speed of twice normal player speed. Proposed baseline for tuning: twice an unmodified player's on-foot sprint speed on level ground. Keep the worker Speed module independent of vehicle speed.
- A stop command while moving begins a visible coast. On clear, level ground roll at least one more block before coming to rest. Obstructions stop the scooter safely. Consume real Luminall and preserve remaining fuel between rides and item/entity forms.
- On a suitable trip, an assigned worker takes the scooter out of its own cargo, places it in a clear spot, mounts and rides, then dismounts and stows it when fully stopped. If its cargo has filled up, leave the scooter parked in the world. When a slot opens, the worker can return within reach and retrieve it. Keep the same assignment and fuel throughout, including after reload. Prevent duplicate scooters or lost cargo at every handoff.
- Integrate with real destinations. A Runner should be able to ride toward a distant delivery, park outside and walk the last stretch. A Builder can do the same on the way to a bridge. Other professions use the same riding and stowing mechanics.

## 6. Survival crafting recipes

Proposed first-pass recipes for a normal 3×3 crafting table. Use shaped recipes and expose them through the mod's normal recipe displays and Crafterton crafting workflow. Register exactly four new upgrade items: Speed, Inventory, Health and Charge. Craft each module directly from existing ingredients in the same layout. Pattern strings below run left to right from the top row down. A period means an empty slot.

| Output | Top | Middle | Bottom | Key |
|---|---|---|---|---|
| Speed Upgrade ×1 | `.F.` | `CKC` | `.R.` | F feather, C copper ingot, K Lumina Core, R redstone dust |
| Inventory Upgrade ×1 | `.B.` | `CKC` | `.R.` | B Chest (`minecraft:chest`), C copper ingot, K Lumina Core, R redstone dust |
| Health Upgrade ×1 | `.I.` | `CKC` | `.R.` | I iron chestplate, C copper ingot, K Lumina Core, R redstone dust |
| Charge Upgrade ×1 | `.T.` | `CKC` | `.R.` | T empty Tank, C copper ingot, K Lumina Core, R redstone dust |
| Wheel ×2 | `.R.` | `RIR` | `.R.` | R Rubber, I iron ingot (hub) |
| Utility Scooter ×1 | `.SB` | `TBE` | `W.W` | S Operator Station (Machine seat), B iron bars (one per slot), T empty Tank, E Lumina Engine, W Wheel |

Register **Rubber** (`automatons:rubber`) and a standard furnace smelting recipe with one `minecraft:slime_ball` as input and one Rubber as output. Add the concrete item to the shared item tag `forge:rubber` in `data/forge/tags/items/rubber.json` with `replace: false`. In the Wheel recipe use the ingredient `{"tag":"forge:rubber"}` so any tagged rubber works, including the standalone Automatons item. The furnace always outputs `automatons:rubber`. Give the Crafterton access to the recipe through its usual furnace workflow. Each pair of wheels takes four Rubber and one iron ingot.

Register the new component as `automatons:wheel` with the display name **Wheel** and its own inventory icon. A single Wheel recipe produces the pair required for one scooter. The scooter recipe consumes one Wheel in each lower corner. Keep the Machine's tracked drivetrain and its recipes intact. Use the existing Lumina Engine as the scooter's main expense and the existing Tank for Luminall storage. The Machine seat is the existing Operator Station (`automatons:operator_station`). Put it at top center, with one iron bars item at top right and another in the center. Use empty Tanks so crafting never silently discards stored fluid. The scooter starts with an empty fuel tank and no worker assignment. Test every pattern through the crafting table and the recipe planner. Include the straight-deck-row example in the bridge material-count checks.

Verify with the repository's normal workflow in disposable worlds. Include checks that the frozen bridge preview matches completed blocks on equal and unequal banks, and that an assigned scooter survives a full-inventory park/retrieve cycle. Check the dashboard from the seated player’s view with the ignition off and on, at empty, partial and full fuel, and after dyeing and redeploying the scooter. Report the balance values and controls chosen.
