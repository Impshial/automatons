## 0.23.5

Felled logs stay in place when a touching tree falls. Players and Lumbertons can still harvest them individually. Requires Luminancy 0.5.1 or later.

## 0.23.4

Requires Luminancy 0.5.0 or later for Minecraft 1.20.1. The installer and Forge metadata both accept newer releases. Local builds use the sibling Luminancy version when present.

## 0.23.3

The creative tab uses the Automaton item as its icon.

## 0.23.2

Requires Luminancy 0.4.x on the server and clients. Upgrade both mods together. Luminancy now supplies the fuel pieces, their recipes and save migration. Saved production orders and plans use the new item IDs.

# Changelog

## 0.14.11 - Bore update and Creative Luminall Tank

- Allow the Bore to mine any breakable block, including wood, plants, dirt, grass, sand, gravel and containers. Keep unbreakable blocks, permissions and operating safety checks intact.
- Use normal diamond-tier harvest drops and preserve container contents through normal removal callbacks.
- Wait at least 20 ticks after each Bore cut batch, keep waiting for falling blocks overhead, and clear the same face before advancing. Preserve this stage across pause/reload without repeating paid cuts.
- Add a Creative Luminall Tank with unlimited extraction, bottle/bucket filling, portable refueling, normal Wand pickup and no survival recipe. It rejects incoming fluid and does not spill when broken.
- Update the Machine and Luminall handbook pages and documentation.

## 0.14.10 - Magical Guardington burst

- Replace the burst's tonal impact with an original deep pressure rush and low irregular static, removing pitched and echo layers.
- Replace the solid ball with a spherical cloud of glowing particles and runes; add an emissive white energy ring reaching 48 blocks in 18 ticks, fading out by tick 26.
- Add twelve expanding emissive runes and short-lived purple sparks, respecting particle settings and bounded rendering budgets.
- Start fading the ball at eight ticks and remove it at 24 ticks; retain the two-second scene flash, radius, damage and recovery behavior.
- Include the pending 0.14.9 quarry, runner and guard-help updates, and update the handbook.

## 0.14.9 - Quarry floors and Guardington response

- Start new quarries without a shaft or ladder. Extend the ladder to the walkable floor, never the next solid layer. Recover workers from an exposed extra rung and repair its footing with real filler, returning the ladder and preserving repair progress across reloads.
- Connect quarry fences to the hut, with two clear blocks either side of the ladder approach. Add a rear door next to the Totem for land/storage access; keep the pit door. Rotate both entrances and reserve the fenced approach for Quarrytons. Preserve old build journals and completed layouts.
- Emit Runnerton foot dust only during actual horizontal motion, retaining running speed.
- Expand the Guardington burst to radius 16, triple base damage to 0.3 health per Lumina spent, hold the bright scene flash for 40 ticks and fade for eight. Add an original loud resonant/crystalline sound at volume 4. Preserve the ten-Lumina reserve, filtering and emergency recovery.
- Call every available loaded guard in the same owner's Network when a guard is attacked. Preserve active fights and emergency recovery. Persist calls and clear dead, unavailable or expired targets.
- Regenerate the quarry preview and material bill, and update the handbook. Includes the 0.14.7 JourneyMap ore overlay and 0.14.8 shared quarry access restrictions.

## 0.14.8 - Quarryton-only excavation access

- Keep every other profession outside quarry excavations and access shafts, including Builders, Guards and Runnertons. Apply rotated, full-body boundaries to path searches, cached routes, direct movement, pushes and Machine passengers; pauses, ownership and emergencies do not bypass them.
- Keep the surface hut and storage accessible. Builders retain remote construction from their permitted supply-chest stance.
- Recover non-Quarrytons already inside to loaded, safe ground outside the fence, preserving cargo, charge, assignments and construction progress. If there is no safe exit, stop and report it; retry without loading chunks or modifying terrain.
- Update the handbook. Includes the 0.14.7 JourneyMap Ore Regen overlay and independent right-side toggle.

## 0.14.7 - JourneyMap ore coverage

- Add a dedicated Ore Regen On/Off button on the right, directly above Automaton On/Off. It affects only the fullscreen overlay, never the running sweep or Automaton labels.
- Show completed chunks in a translucent cyan grid. Keep cumulative completion history across repeat passes and reloads; exclude skipped and unfinished chunks. Import surviving 0.14.6 receipts gradually without chunk loading or regeneration.
- Bound map requests and images to the visible area; preserve independent preferences and clear images/textures on toggles, map closure and world changes. Update the handbook. Matching client/server release required (network protocol 14).

## 0.14.6 - Building kits and repeatable ore sweeps

- Add `/automatons kit <building>` with all 12 requested names, tab completion, authoritative schematic material counts, a Totem and construction chest. Preserve overflow in Survival and Creative inventories.
- Add `/automatons oreregen` with status, cancel and resume controls. Process already-generated Overworld chunks incrementally using configured ore features, without generating new terrain. Keep per-chunk progress, skip protected and recorded player-placed blocks, and allow fresh passes after completion.
- Add a Testing Commands handbook page. Both commands require cheats/operator permission level 2.

## 0.14.5 - JourneyMap integration

- Add optional JourneyMap building and worker markers, work/protection outlines, status details and Find Worker highlighting.
- Add the persistent right-side Automaton On/Off label toggle. See `0.14.5-JOURNEYMAP.md` for checks and known broader-suite failures.

## 0.14.4 - Quarry void threshold

- Warn only for three or more vertically connected unexplored air blocks beside or beneath the quarry work face. One- and two-block pockets no longer trigger the opening warning; sky above the original surface and known excavation do not inflate the count.
- Replace the quarry warning with "Void detected at X, Y, Z — inspect and resume" and retain explicit acknowledgement, saved pauses and all other hazard checks.
- Update the Quarryton handbook. Include 0.14.3's recharge reserves and farmland-memory fix.

## 0.14.3 - Building recharge reserves and farmland removal

- Runnertons replenish one full Luminall Bottle per assigned Automaton in each completed building's designated storage, with a minimum of one for an unstaffed building. Worker backpack bottles remain independent reserves.
- Count unloaded assigned workers, batch reserve deliveries, retain cargo when storage is full or unavailable, and recheck real stock before transfer. Filled bottles still come only from the Wizard for delivery; personal chests and player inventories stay excluded.
- Allow Runnertons to use their own building's delivered reserve for personal recharging without permitting redistribution.
- Forget a farmland soil cell after a successful player break, clearing strip, replant and worker claims while preserving crop selectors and ordinary crop harvesting.
- Update the Runnerton and Farmington handbook pages. Pass 22 focused courier and Farm regression checks.

## 0.14.2 - Courier supply ownership

- Source filled Luminall Bottles only from Wizard storage for requested deliveries; leave recipient bottles in place and exclude filled bottles from mixed/bulk output collection.
- Restrict Runnerton storage access to schematic storage, registered depots, construction chests and initial Builder staging, excluding nearby personal chests and player inventories.
- Revalidate saved pickups; preserve and return cancelled or legacy bottle cargo to Wizard storage. Courier emergency refills follow the same source rule.
- Update the Runnerton and Wizard handbook pages.

## 0.14.1 - Worksite warnings and Farm persistence

- Reattach saved Farm plans on Totem load and worker fallback, retaining crop selectors, bone-meal settings and field progress.
- Clear stale Fisherton missing-rod alerts when fishing resumes; clear shared tool shortages without erasing unrelated warnings.
- Keep completed building material and terrain-work counts at zero after renovations or blueprint updates. Preserve active construction accounting and block reuse.
- Document completed-building customization and amber worker beacons in the handbook.

## 0.14.0 - Settlement paths and Lumina

- Add the Landscaper, shack, persistent shared path network, entrance corridors, tree-help jobs, physical bridges, decorations and shared worker path preference.
- Add a fishing hut side entrance and consistent above-water dock validation. Rename the displayed Luminariton profession to Wizard while preserving saved IDs, and fix Tank bottling, service scheduling and healing availability.
- Add shared infusion placement sounds and subtle runes, Lumina lights and fueled healing Campfire, the Nether Ashwisp and Ember, and Guardington emergency bursts with outdoor recovery.
- Refresh handbook instructions, building material tables and 3D scenes. See `0.14.0-TOWN-EXPANSION.md` for recipes, balance defaults and verification limits.

## 0.13.7 - Building catalog, paired parts and timber recovery

- Add current schematic material tables and rotatable 3D previews for all 11 buildings, including furnishings, courtyard and pasture areas. Add a 3D model to all 13 profession pages and the unassigned Automaton page.
- Derive handbook costs from the current blueprints and verify them against the construction system. Refresh the Lumber Yard preview to its enclosed design and show display frames and armor stands.
- Recover a fall that cannot advance for five seconds as collectible wood and saved canopy drops. Preserve unpaid recovery items across reloads, and leave replacement blocks intact. Sideways fallen logs no longer qualify as rooted trees.
- Craft ordinary arms and legs in two outer columns with an empty middle column, producing two matching parts. Update the handbook's live recipes and instructions.
- Preserve the infusion changes and keep the farming investigation paused.

## 0.13.6 - Steady shards and clearer transfer sound

- Remove the shard's size pulse on each Lumina transfer. Retain the bottom-up fill, floating, rotation and particles.
- Raise the transfer sound volume from 0.28 to 0.40; retain its pitch and timing.
- Update the Infusing Pedestal handbook page. Farming behavior is unchanged while its investigation is paused.

## 0.13.5 - Restore Totem range and simplify Farm selectors

- Farms continue discovering newly added farmland after their initial survey, using a bounded shared scan. Existing strip assignments and crop selections remain intact; protected ground, buildings and other farms are excluded.

- Restore Show Range / Hide Range on the active Totem Overview screen. The dialog redesign had left the control on the unused legacy screen. Exclude Hunters, Operators, Guards and unconfigured sites.
- Retain the overlay after closing the menu, show the current quarry footprint and depth, and bound terrain reads per tick with cached periodic refreshes.
- Remove Farm Clear buttons. Both mouse buttons apply the cursor's crop sample or remove the selection when the cursor is empty; labels update from the server's selection. Invalid samples are ignored and samples are not consumed.
- Update the handbook's Totem and Farmington pages. Retain the 0.13.4 infused-shard pickup fix.

## 0.13.4 - Collect infused shards into the held stack

- Retrieve a completed shard with an empty hand or a matching infused-shard stack with available space. Preserve donor ownership, item metadata, the stack limit and the pickup pop.
- Full or mismatched stacks leave the pedestal shard untouched; completed shards are never placed back on an empty corner. Partial shards still require an empty hand. Preserve protection against automatic empty-offhand pickup when the main hand already holds infused shards.
- Update the Infusing Pedestal handbook instructions.

## 0.13.3 - Infusion feedback and chest-side building

- Add quiet, rate-limited crystal pulses during actual Lumina transfer and a pickup pop when a shard is removed. No XP sound effects.
- Fill displayed shards from bottom to top using the infused shard's texture, preserving the raw texture above the charge level and avoiding overlapping faces.
- Move the Pedestal's Lumina label, bar, points and messages below the Town button; label the assembly output Result.
- Keep builders on safe ground within four blocks of their construction chest for clearing, terrain preparation, construction and decorations. Retain normal workshop supply trips and final chest collection.
- Replace spruce and dark oak parts with oak across runtime schematics, structure previews, material counts and the courier construction reserve. Existing wood in older projects remains valid; new missing parts use oak.
- Update the matching handbook and structure previews.

## 0.13.2 - Recover quarry depth and worksite waiting

- Replacement quarry Totems and older quarry plans survey the loaded excavation, one layer per tick, before assigning work. Credit cleared layers and cells, retain remaining rock and fluids, reuse correctly oriented supported ladders, and rebuild missing access sections in order.
- Preserve pauses, bottom-height limits and unexplored cave warnings. Recovery does not alter terrain, consume supplies or award mining advancements.
- Show the destination coordinates and Details when a mine/quarry access path cannot be reached. Failed path searches respect their retry interval.
- Idle assigned workers wait at their Totem rather than the main Pedestal. Explicit Call All Home still returns to the Pedestal, and the travel message names that destination.
- Update the Quarryton and Runnerton handbook pages.

## 0.13.1 - Reuse existing buildings and preserve chest drops

- Fix a world-save/update crash while a Quarryton recovers an obsolete floor torch without a replacement position. Preserve that optional position correctly across reloads.
- Fix an idle courier loop that could run eight full path searches every tick. Keep progressing routes, bound retries, use the tower ladder to leave, and stagger empty delivery queue checks every 40–49 ticks while movement continues every tick.
- Runnertons always sprint while powered and working, moving 30% faster than their configured walking speed.
- Cache schematic chest coordinates instead of scanning entire blueprints for each courier inventory lookup. A live profile found courier selection in 69% of sampled server execution, with repeated chest-list generation in 46%.
- Replacing a lost Totem credits matching schematic blocks immediately, preserving chest contents and existing displays. Only missing or incorrectly oriented blocks need materials.
- Fully present buildings pass through the Builder's final checks without demanding a spare construction chest or consuming materials.
- Cleanup breaks misplaced chests through Minecraft's normal destruction path, dropping the chest and its contents even when the Builder's cargo is full. Matching schematic chests, active construction chests and protected blocks remain intact.
- Document recovery and chest cleanup in the handbook.

## 0.13.0 - Inspectable ghost Totem placement

- New Totems open a building selector and preview the current schematic with translucent textures, whole-block positioning and four rotations around the Totem anchor.
- Separate right-clicks freeze and confirm; confirmation targets only the ghost Totem. Shift-right-click repositions it and Escape cancels.
- Validate complete reserved footprints and existing protection on the server before committing. Invalid previews turn red and show the reason; preview sessions never reserve a worksite or start construction.
- Hold survival Totems provisionally and refund once on cancellation, disconnect, death or reload; creative stacks remain unchanged. Keep the 0.12.1 orphan-zone cleanup.
- Update the handbook's getting-started, Totem and worksite instructions.

## 0.12.1 - Orphaned worksite cleanup hotfix

- Breaking a Totem immediately releases its building, mine/quarry, farm, tree cleanup and logistics reservations.
- Check loaded worksite anchors every 100 ticks (five seconds) and remove abandoned plots. Recover old quarry reservations using their saved shaft, orientation and verified excavation boundary.
- Preserve valid paused sites, unloaded sites, physical blocks, chest contents and player-protected chunks. Persist mine-to-Totem ownership for reliable future cleanup.
- Ghost schematic placement remains in development and is not included in this hotfix.

## 0.12.0 - Town dialogs, advancements and worker recovery

- Reorganize worksite and worker screens, restore complete rosters and Find Worker, and share consistent material/ingredient dialogs and actionable Details.
- Add the approved twenty-advancement tree with saved owner credit, offline replay and twelve distinct profession criteria. Update forty GuideMe handbook pages to match the final labels and behavior.
- Fix Runnerton tower ladder contention and the courtyard exit loop. Retain progressing movement paths and short approach commands across work ticks.
- Give Quarrytons separate serpentine rows, specific supply requests, courier resupply and spaced permanent wall lights. Fence newly constructed quarries.
- Bring the Builder's chest and available materials before clearing; stage the load while allowing cleanup to continue when additional materials are missing. Assigned workers wait near unfinished buildings.
- Add the Crafterton's Wrench and ingredient list, named unsupported-recipe errors, a framed wrench on new workshops, ground-length Luminariton robes and a distinct Quarryton helmet/goggle arrangement.

See [0.12.0 integration and verification](0.12.0-INTEGRATION.md) for focused checks and explicitly untested long-term gameplay.

## 0.11.2 - Town overview, night shelter and guard defense

- Enclose new Lumber Yard buildings with the existing oak-plank palette and one oak door. Update the exported schematic and material bills; preserve existing saved layouts.

- Generate a count-free construction master list from every packaged schematic. Runnertons never remove those materials from Builder Sheds, even for explicit requests or saved orders; other Shed items may fulfill explicit Automaton requests. Builders continually publish missing material and equipment requests.
- Add a live Town dialog on the Pedestal with buildings and assigned workers, guards, health, energy, status, locations and detailed blockers. Mark unloaded records as last known.
- Workers seek enclosed buildings at dusk and resume at dawn. Guardingtons remain outdoors during danger, darkness and recall, keeping their full-sized bodies.
- Close used wooden doors after entry and exit, including player-built houses; wait for approaching workers and occupied doorways. Respect powered doors and keep shelter doors closed against outside hostiles.
- Prioritize Guardington retaliation, including when injured. Target hostile mobs and mobs attacking players, recover stalled patrols and clear eligible natural obstructions without damaging buildings or protected/player-placed blocks.
- Hunters keep partial cargo while roaming, unloading when full or within 20 blocks of their building.

## 0.11.0 - Courtyard, worker travel and supply loads

- Coordinate Builder and Runnerton construction deliveries, including late Shed stock and saved in-transit reservations.
- Huntertons roam six chunks (96 blocks) from their home Pedestal and name their prey in their status. Camouflage reduces initial hostile detection by 25%.
- All professions can take shelter in nearby enclosed buildings with reachable wooden doors, including player-built houses. They close the door after entering and keep it closed while hostile mobs wait outside.
- Replace newly commissioned Luminariton courtyards with four connected gardens, twelve Collectors, dirt paths, 88 boundary/approach walls and a contained fountain. Preserve the raised tower and all existing saved blueprint identities.
- Reuse soil, pay real Dirt for missing ground, and use Hammer actions to prepare grass and paths. Place fountain water last with one Water Bucket and retain the empty Bucket.
- Finish bounded, identified obstructing trees, including their canopy beyond the usual 16-block clearing height. Preflight protection and structural wood before cutting, and persist interrupted cleanup. Builders clear overhead foliage from stable ground without climbing blocks; recover old temporary supports.
- Halve Builder construction speed. Fill useful cargo across Builder Shed chests, keep checking late materials and return full cleanup loads before collecting an emptied construction chest.
- Improve shared navigation on lower path/slab surfaces, retain progressing routes and retry stalled or partial routes. Wide Guards finish dirt-path steps correctly. Lumbertons recognize diagonal branches as part of their rooted tree and remove natural leaves obstructing nearby timber while preserving placed/protected leaves.
- Batch routine Runnerton pickups until multiple items are available; full stacks leave promptly, smaller batches age for ten seconds. Explicit requests can still collect one item. Collect other eligible stock at the visited chest and preserve mixed freight through reload and delivery.
- Restore Find Worker on Totem worker rosters, highlighting the selected owned worker for 30 seconds.
- Use vanilla panels, buttons, slots, keyboard navigation and fitted layouts across control screens and dialogs, including small windows. Keep the shared Build List, Details and Totem E-key behavior.
- Plant eligible shared-tag flowers only when existing Lumina source rules also accept them. Cover 180 production cells while protecting all 288 garden cells. Add narrow planting tags/item mappings for compatibility without granting energy eligibility.
- Synchronize red Guardington combat eyes; restore normal eyes after combat and retain black eyes at zero charge, without changing their body geometry.
- A Tank placed above a Collector fills at the bottle transfer rate, preserving capacity and fluid type. Give standalone Tanks solid purple edges/corners. Wand packing drops the filled Tank into the world instead of inserting it into the player's inventory.

## 0.10.1 - Builder recovery, work details and rendering

- Show the Builder's assigned building and coordinates, with a Build List scoped to that assignment. Totems open the shared Pedestal material table in a dialog.
- Keep Totem and worker dialogs open when the inventory key is pressed, while preserving text entry and Escape.
- Keep supply chest destinations stable while travelling. A full construction materials chest reports the chest coordinates and carried items that cannot be stored, including surplus returns; cargo remains intact and retries when space is freed.
- Remember the material that stopped construction and fetch it from the Builder's shed when it becomes available, instead of repeatedly collecting and returning unrelated site stock. Reserve cargo room for the next required material.
- Clear the whole construction footprint up to 16 blocks above the Totem before placement. Use inventory-funded climbing supports for high obstructions and recover them afterward; preserve matching authored structure, containers, protection and fluids. Replan blocked construction access.
- Treat a builder already safely inside its shed as home, without requiring an arbitrary center position.
- Require a usable pickaxe for Quarrytons, request replacement after breakage, and explain the required harvest tier, equipment mismatch and target coordinates. Recalled quarry workers on lower surface hillsides continue home instead of returning to the shaft.
- Reject overlapping building perimeters even at different ground heights. Show protected and reserved conflict regions in green for 60 seconds after a rejected Totem setup; include the full yellow perimeter in rendering bounds and retain its rendering registration when the camera turns.
- Bake only exposed outfit/body surfaces for all 13 professions and unassigned workers. Correct sleeve joint clearance and robe/leg intersection while retaining native atlas UVs.
- Shorten Guardington's visible neck to one model unit, raise its torso and shoulders, and give it a taller, wider head with a fitted helmet.
- Provide a scrollable Details dialog for hard construction and persistent travel failures, including block identity, coordinates, dimension and corrective action.

## 0.10.0 - Thirteen professions and supplied layouts

- Reuse six professions and add Hunterton, Crafterton, Fisherton, Rancherton, Quarryton, Luminariton and armored Guardington.
- Assign professions through eleven configured Totem purposes or directly through Machine assignment. Add purpose-specific menus, six production places and a separate guard roster.
- Import ten supplied native layouts with matching schematics and exact material bills. Add fixed strip-mine levels, external-shaft quarrying, dock reservations, ranch handling and physical mage workshop access.
- Add operating energy, a separate mage healing reserve, 2 mB per Lumina conversion and quarter-rate Collectors. Persist plant/crop exhaustion; dead vegetation drops nothing when broken.
- Extend real crafting, furnace fuel/remainders, equipment deliveries, livestock protection, threat retreat, patrols and chest-grave recovery.
- Add thirteen native appearances, armored components, expanded tests and updated editable handbook pages. Release verification and installation status are recorded separately in VERIFICATION.md.

Entries below describe earlier releases and are historical records, not current setup instructions.

## 0.9.1 - Mine access, portable Machines and fluid handling

- Miningtons open the first shaft block and build twenty ladder rungs through the surface, without requiring an existing output chest.
- Ladder travel requires a physical approach, shares its passage lease during recall, and stops at the exit instead of inheriting vanilla climbing acceleration into the roof.
- Existing mines repair their omitted top rung with a real ladder. Distant Lumbertons can follow partial routes home.
- Tunnel is the default; quarry controls are temporarily hidden. Added optional excavation support for Blocks You Need: Luna natural stones.
- Machine and component models omit hidden and coplanar face sections; native 16×16 texture mapping is retained.


- Full/partial Luminall bottles and carried Tanks refuel the Machine directly on right-click, preserving overflow and fractional energy. Drinking partial bottles gives proportional energy and returns Glass Bottles in survival and creative.
- Shift-right-click with a Wand packs the complete Machine, retaining cargo, equipment, Program and fuel; placing it reforms a parked Machine. Relocation clears the old physical route.
- Engine R is edge-triggered and startup displays "Starting... Please wait" until ready.
- Add a craftable Lumina Drain atop Tanks. Standing on it transfers personal Lumina to stored Luminall without rounding loss.
- Tank faces use the complete native glass texture. Wand packing preserves fluid; ordinary breaking spills it into a temporary, uncollectable puddle that evaporates in three seconds.

## 0.9.0 - The Machine, Operatorton and brighter Lumite

- Form the exact 24-block assembly in any cardinal orientation; compact to a three-block chassis while retaining Tank contents and 108 cargo slots.
- Add iron-framed native Minecraft models, animated tracks, a physical Blade or nine-drill Bore, a recessed seat, engine transitions and driver-only controls/HUD.
- Share one server controller across manual driving, bounded single-chunk surface clearing and editable Program cards. Preserve exact progress, waits and recorded return routes through pauses and saves.
- Add survival Luminall refueling, container returns, full-footprint 48-block range, full-width one-block steps, protected harvest transactions, real cargo capacity and conserved dismantling drops/fuel.
- Add the Operatorton profession with exclusive network assignments, physical boarding and automatic unload/return trips. Unattended cargo requests use Runnerton deliveries.
- Add Controls, numbered/scrolling Program editor and 108-slot Storage tabs, plus external handbook pages and all component recipes.
- Brighten 50 dark purple interior pixels in each 16×16 Lumite ore texture. Existing stone/deepslate backgrounds, chipped rims, transparency, shard sprites and block geometry remain unchanged.

## 0.8.3 - Real fallen logs, forestry help and stone Collector

- Recreate the supplied Collector reference as a stone pedestal with an open basin, raised bottle stand, visible lavender fluid and glass bottle with a wooden stopper. Collision follows the basin and pillar. No copper; recipes and capacities remain unchanged.
- All completed falls place ordinary sideways log blocks. Lumbertons retain the exact job positions and chop those real blocks; the hidden job record preserves partial cargo across reloads. Manual harvesting and player replacements retire the old work without duplicate drops.
- Replace multipart log collision with vanilla block collision and targeting. Preserve full animation bounds through position updates. Check loaded timber jobs and reconcile client animations against server identities every five seconds, in bounded batches.
- Check fall plans before travelling to a tree. When needed, clear permitted obstructions with chopping animation and recovered drops. Choose a limited clearing plan; respect protected worksite structures, storage, player structural logs, fluids and unbreakable blocks.
- Lumbertons never break pickaxe-tagged blocks. They queue persisted obstacle requests on their own network, visible under Logistics / Requests, and try other trees. A capable, active Minington claims the work, collects the drops and returns to its saved mine workload. Dirt and planks replace cobblestone for new climbing supports.
- Keep failed trees deferred for 20 seconds and seek other work without unnecessary servicing trips.
- Deliver harvested cargo between trees after two stacks of output or a minute carrying a smaller load. Keep the existing replanting and climbing reserves.

## 0.8.2 - Nearby pickup and Builder shed waiting

- All professions and unassigned workers collect nearby visible item drops while working, waiting, idle or paused. Pickup does not start a new travel job; delays, ownership and inventory capacity remain respected.
- Appropriate tools fill free tool slots; extra or unrelated tools can be carried as cargo. Partial pickups preserve the remaining stack and item metadata. Farmers share the pickup ownership checks; Miningtons use the common pickup loop.
- Idle Builders return inside their completed shed and stay at a stable, supported spot until a construction request arrives. Incomplete sheds retain the main-Pedestal waiting fallback, and Recall still sends Builders to the Pedestal.

## 0.8.1 - Collector and Tank materials

- Replace all Collector metal trim with vanilla stone and all Tank metal framing with vanilla glass, including break particles and inherited item models. Recipes and gameplay are unchanged.

## 0.8.0 - Luminall, Collector and Tank

- Raise Hammer durability to 2,000; apply door-gap alignment to Builders and other professions as well as Runnertons.
- Add Main Pedestal Build Lists for active network projects, with status, location and scrollable material availability/shortages.

- Add registered Luminall source/flowing fluid and bucket, passive Lumina Collectors, craftable fluid Tanks, visible partially fillable bottles and full-bottle drinking through the existing Lumina bank.
- Reuse producer tags/tree recognition; include planted gardens and mature crops. Scan a 4×4 footprint, share producer output between overlapping Collectors, respect rate/capacity limits and loaded chunks. Show the exact boundary with the Wand.
- Expose standard Forge fluid capabilities. Retain fluid/bottles in saved block entities and dropped machine items. Refuse using a filled Tank in the Collector recipe.
- Add the exact requested recipes and editable handbook chapter. See LUMINALL.md for all configurable defaults and balance.
- Give Deepslate Lumite its own −64..0 range with triangular peak −32 and a separate JER estimate. Center cluster sampling on block centers.
- Stop automatic completed-shard offhand retrieval and raise Infuser shards by three pixels.
- Let Builders begin with partial materials and replenish later, retaining their project claim and temporary construction chest.

## 0.7.5 - Editable handbook resource pack

- Move all handbook Markdown, screenshots and scene structures into the unpacked `Automatons-Guide` resource pack. Guide content is excluded from the mod JAR.
- Edit pages directly and reload resources with F3+T. The old authoring script now exports only scene structures; it cannot overwrite page text.
- Install and enable the pack alongside the mod. Future installations preserve customized pages/assets, extra files and deliberate deletions while updating untouched defaults. Back up changed defaults and Minecraft options.
- Keep all gameplay, recipes, models and game textures unchanged from 0.7.4.

## 0.7.4 - Construction staging, movement and infuser surfaces

- Halve construction speed to one action every two ticks. Use the exact supplied small coal and charcoal piece sprites.
- Stage the complete building kit in a paid temporary chest outside the footprint. Runnertons can deliver materials there. Builders refill locally, then reclaim the chest and return leftovers to their home storage after construction. Missing stock explicitly reports "Waiting for materials".
- Buildingtons walk clockwise between supported positions outside the structure after small batches of work. Clear pending movement when stopping and reserve their construction look direction from idle looking.
- Leave extra workstations and containers in blueprint air cells intact. Automatically break obstructing structural blocks while preserving container contents. Protected and unbreakable blocks remain blocked with explicit status.
- Send workers awaiting construction to the main Pedestal. Breaking a Totem releases its construction reservation, cancels deliveries safely and preserves its supply chest contents.
- Remove overlapping infuser socket top faces and match collision to the visible lower trim. Preserve supplied shard PNGs and ore textures/models.

## 0.7.3 - Supplied shard artwork

- Use the supplied raw and infused shard PNGs byte-for-byte at their native 16x16 size.
- Preserve those files through asset generation. Ore artwork, block models and gameplay are unchanged.

## 0.7.2 - Lighter Lumite and raw shards

- Slightly brighten the visible Lumite while preserving the stone, painted rim, shadows, and existing glow mask.
- Give raw shards very pale purple interiors, preserving every edge pixel and the original silhouette. Infused shards and block geometry are unchanged.

## 0.7.1 — Crumbled Lumite textures

- Paint a chipped stone rim and shaded crystal interior into two opaque 16x16 textures. Preserve exact supplied vanilla stone/deepslate background pixels outside the artwork.
- Retain the original cube geometry and align its existing flat emissive mask with the new Lumite pixels. Keep zero world-light emission and all gameplay behavior from 0.7.0.
- Preserve original supplied ore images in the reference archive. Asset generation validates the new authoritative files. Show previews before launching Minecraft for future texture reviews.

## 0.7.0 — Handbook, fuel pieces and perimeter construction

- Buildingtons choose a reachable supported position outside their footprint, face their targets and swing while placing every level. Empty foundation cells no longer require a path into the hole. Correct foundation blocks are no longer removed to create a temporary access route. Construction proceeds from the foundation upward, retaining material costs, tool wear, permissions and placement sounds.
- Add Piece of Coal and Piece of Charcoal with four reversible shapeless 8:1 conversions and one-eighth of the parent's fuel time. Pieces cannot substitute for whole coal in unrelated recipes.
- Remove every Automatons command and all retrogen execution. Preserve saved history and existing ore without restarting pending jobs or acquiring loading tickets.
- Allow felling from the rooted trunk's lowest three log levels, including the lower stump once. Players and workers in the fall path do not veto initiation, falling or landing; block/protection and ownership rules remain.
- Increase new-chunk Lumite's configured size from 6 to 8, retaining eight attempts, Y=-32..64 and the triangular distribution. Use the supplied stone and deepslate texture files byte-for-byte; resource generation preserves all current PNGs.
- Add optional native JER 1.4.0.247 information for both ore variants, using the same default generation definition and explicitly labeling the candidate-placement estimate.
- Add the survival-craftable Automaton Handbook, 29 pages, live recipes, seven actual structure scenes, screenshots and item navigation. GuideME 20.1.15 is required on both sides; JEI/JER remain optional. Collector mechanics remain a design checkpoint.

## 0.6.0 — Lumina and Lumite


- Rename visible energy to Lumina while preserving exact saved points/thirds, reward rules, independent XP behavior and existing core identities.

- Add stone/deepslate Lumite Ore, raw and infused shards, stone-tier harvesting, Fortune/Silk Touch loot and emissive veins with zero world light.

- Replace core infusion with four physical shard corners. Each shard costs 25 Lumina; all corners share the old transfer rate. Preserve owner-specific payments and item-bound partial progress.

- Craft Lumina Cores from four infused shards around an Empty Core. Empty Cores use raw shards; the infuser uses a diamond. Remove amethyst from active recipes.

- Retire all ten upgrades and the unused Upgrade Plate. Remove acquisition, slots and effects; preserve inert old items and return installed contents once.

- Preserve legacy partial-core credit with donor-aware recovery and an explicit operator path for unknown ownership.

- Add the temporary operator/console one-world-one-pass retrogen job, persistent scope/receipts, pause/resume, exclusions, and loading of saved chunks without promoting neighboring terrain. It never runs automatically.

- Redraw the native Hammer and give it slow positive player mining with wooden-pickaxe harvest eligibility; retain 250 durability and builder timing.





## 0.5.0 — The Network and purpose-specific worksites



- One Totem surface radius covers work and nearby chests. No inner exclusion or separate storage overlay. Defaults: Lumber/Farm 32, Mine 6, Builder/Warehouse 8.

- Add Buildingtons, Hammers, Farmingtons and shared field boards; retain existing fast construction cadence and Magica balance.

- Import all five supplied buildings with real identification frames, exact placed-item lists, empty containers, fixed live Totem anchors and four-direction rotation. Remove the mine hatch and move Builder's Shed chests within four blocks of the anchor.

- Persist exclusive construction claims through restocking and unloading. Bootstrap the first Builder's Shed without a courier. Miners begin shared underground infrastructure after surface handover.

- Adopt existing farmland or reserve one reachable 9×9 field. Use real water buckets, hoes, planting stock and optional bone meal. Preserve one full replant reserve across local stocks and courier reservations.

- Add purpose/facing setup, farm controls, build progress and Network summaries using the existing menus. Add builder/farmer clothing and action-held farm supplies.

- Remove owned felled-tree leaves immediately with normal decay-style drops; preserve placed and shared foliage and avoid axe enchantments or extra Magica.

- Target new worlds for this milestone; retain normal project, field, worker and parcel persistence.



## 0.4.2 — independent mining and forestry access



- Remove the pedestal Recipes link; Unassigned workers apply their first profession without a confirmation. Existing job changes still warn about interrupting/resetting work.



- Minington helmet grows one model pixel wider and taller; body collision dimensions stay unchanged.



- Logistics lists worker activity and pickup/supply requests. Registered mine depots remain pickup points when their Totem also hosts a warehouse.



- Runnertons never withdraw tools, torches or saplings from chests. Old parcels already in cargo can finish safely. Builders leave reserved supplies in staging chests and request that they be moved before chest removal; construction torches must be carried.



- Lumbertons fetch saplings from storage and retain a planting reserve. Forestry's default vertical range grows to ±32. High wood can be reached with inventory-funded dirt/cobblestone/plank pillars, recovered after work and journaled across reloads.



- Keep unrelated tree discoveries on terrain changes and skip heightmap-guaranteed empty space within bounded scan work.



- Long return trips time out only when movement stops, so unloading does not strand miners halfway back to distant work.

- Each tunnel miner has its own saved branch and resumes it after unloading or pausing. New branches connect through the platform-side access passage; existing excavated blocks remain in place.



- Quarry work lights persistent stairs, avoids remote lighting detours and unnecessary single-miner yielding; normal player/tool block-breaking times remain unchanged.



## 0.4.1 — construction and continuous work



- New 7×6×8 warehouse schematic: 81 planks, 38 logs, 56 slabs, 26 cobblestone, 12 glass, 16 chests, 4 torches and one door. Existing approved buildings keep their original blueprint; untouched plans use the new one.



- Faster construction decisions, player-style placement sounds, yellow site outlines, live scrollable build lists, soft terrain clearing, and safe evacuation/removal of recognized supply chests in the footprint. Verification follows blueprint cells; surrounding block changes do not halt building.



- Mine entrances have open access without trapdoors. Existing hatches are recovered as item drops. Saved completion is shared by miners, and working miners take turns at the active face.



- Mining resumes after unloading at the existing work position; pauses hold position. Supply checks precede trips, and stale deferred-path state no longer stalls restocking.



- New mines default to quarries beginning at the platform's outer edge. Existing mine modes and excavated routes remain saved.



- Profession dropdown with Apply Job and explicit interruption confirmation; no Rebind button. Totem tabs and a larger profession-settings popup replace chest controls and cramped work panels. All Totem chests supply and store items.



- Pedestal preview uses the current entity texture. Its screen has a lower Magica section and only worker names/work-enabled status below it.



- Lumbertons replant carried saplings at cleared stumps after felling; dark oak requires four saplings and a suitable 2×2 patch. Planting consumes real items and respects placement protection.



## 0.4.0 — Runnertons and shared logistics



Added the Runnerton job, one persistent doubled cargo inventory, physical courier requests/reservations, underground collection, shared schematic warehouse construction and recoverable full-storage handling. Imported the supplied closed-roof minehead for new mines; preserved existing entrances and depths. Added mouthless widened faces, visible job gear, dynamic packed-item rendering and Logistics menus. See RUNNERTON.md for the exact materials and controls.



Courier routing now handles partial-path progress and full-body doorway clearance. Overlapping Totem ranges share canonical chest reports and reservations; logistics scans have a separate bounded budget. Verified with 113 server GameTests and the packaged courier scenario.



## 0.3.1



- New mines descend 20 blocks. Existing excavated mines preserve their original depth and progress.



- Require four real chest items before new mine construction and install two ordinary double chests against the underground platform walls. Miners unload there, try the other pair when one is full, and retain surface supply trips.



- Mine falling material from safe footing at least two horizontal blocks away, wait for the column to settle, and conserve normal block loot and tool wear.



- Preserve water/lava boundaries, return to the underground platform, and choose an unused forward/side direction. Save blocked routes and keep the original shaft, depot and passages.



- Match normal grounded-player tool break duration without upgrades, using one-tick work updates. Stone now takes 12/8/6 ticks with unenchanted stone/iron/diamond picks. Shared Speed/Efficiency upgrades still apply.



- Show platform depth, underground storage and route direction in the Mine panel. Client/server protocol 4 requires matching release versions.



## 0.3.0



- Added the Minington job, real pickaxe/shovel work, one persistent shared mine per Totem, supplied arch/ladder/chamber construction, serpentine Tunnel mode and a winding-stair Quarry mode.



- Added actual torch supplies, server block-light checks, bounded stock, shortage recovery, missing-light repair and replacement-before-recovery of mine torches that obstruct excavation. Mining emits normal ore XP and no Magica.



- Added independent mining range upgrades, gray beveled menus, Mine/Forestry panels, declared-geometry amber outlines and a 30-second Find glow on each Totem worker detail page.



- Fixed client collision registration for Lumberton-felled logs, with one solid collision part per landed log. Smoothed synchronized falling progress between client ticks.



- Enlarged the wooden head to 8×8×8 model units, with violet eyes and visible expressive mouths guided by the supplied image. Total standing height is now 1.625 blocks.



- Added the complete 640-name catalog, permanent server-wide name reservations, Unicode canonicalization, deterministic legacy conflict migration and compound/numeric exhaustion fallbacks. Successful assembly allocates once; previews do not allocate.



- Names persist through packing, deployment, jobs and links. Name tags use the same uniqueness registry. Totem rows, worker details, item names and selection messages use personal names while internal actions keep UUIDs.



- Added the per-home **Show Automaton Names: ON/OFF** toggle, default ON. It controls the normal overhead label, caches the setting for unloaded homes, and respects the saved pedestal identity across dimensions and rebinds.



## 0.2.4



- Fixed fall plans rejecting grass, flowers, crops and shared natural leaves as solid obstructions. Only foliage intersecting the fall corridor is trimmed beyond the tree's own crown; neighboring trunks, placed leaves and protected blocks remain intact.



- Preserve cleared foliage drops in the existing timber ledger, removing both halves of tall plants and paying their item only once. Already removed canopy no longer enlarges the moving trunk's obstruction area.



- A tree that still cannot fit is deferred after three seconds, with a shared twenty-second retry delay so other Lumbertons can take reachable work. Revalidation and commit failures use the same recovery path.



- Added regression coverage for the reported two-worker forest layout, ground cover, shared leaves, protected foliage and impossible-fall recovery.



## 0.2.3



- Magica HUD and pedestal readouts show whole points only, retaining exact fractional accounting.



- Player-felled trees become real log blocks on landing, with normal block breaking, preserved wood type/orientation, and one-time foliage loot. Obstruction and reload checks preserve the pending tree.



- Replaced scattered-log fallback and separate log motion with connected trunk/branch rotation. Falls preserve shape and can rest across uneven terrain or blocks, with distinct occupied coordinates.



- Lumbertons plan around the full fallen tree, search multiple approach sides together, and replan after a movement stall. Blocked timber claims are released temporarily so reachable work can continue.



- Workers unload collected cargo while area discovery is incomplete, avoiding idle waits during a long rescan.



- Restored full timber bounds after save/load and included distant tree tips in collision/reservation searches. Expanded natural canopy recognition to the full six-leaf support distance.



- Added a complete history since the full redesign prompt in `HISTORY-SINCE-REDESIGN.md`.



## 0.2.2



- Lumbertons seek reachable dropped log items on the ground within their Totem’s range and collect them into cargo for storage.



- Added half-size small Magica orbs worth exactly one-third of the unchanged large value, persistent fractional balances, 10% large crop chance, and two small log orbs plus a 40% large chance. Flowers/grass yield small orbs.



- Falling logs turn horizontal halfway through the animation.



- Removed overlapping stacked timber fallback: every log reserves a distinct landing cell. Unsafe/no-space trees wait; older stacked jobs migrate with their remaining wood intact.



- Taller purple/white Magica bar below a raised XP bar; health/food also reserve space. JEI infusion cost text has no shadow.



- New translated arm/leg and full 3×3 head/torso recipes. Automaton Core display name becomes Automaton Torso; the old registry ID remains for saved items.



- Refreshed symmetrical pedestal and Magica-tipped wand textures; lowered, more transparent pedestal preview.



- Continuous chopping swings, corrected hand transform, target gaze and standing/fallen-log damage cracks. Workers navigate away from fallen timber and clear obstructing leaves.



- Stone-or-better player felling after a completed Survival base-log break; conserved remaining-log ledger.



- Lumbertons now harvest loose, stripped and placed logs as well as natural trees. Grass and flowers remain passable. Totem collision is explicitly blocked in navigation so workers route around its thin base.



- Revised tool times and five-tick rounding keep Diamond and Netherite measurably faster. Show Work Area toggles one-block-high green/blue air-cell range markers following terrain.



## 0.2.1 — 22 October 2026



- Infusion emits overlapping bursts of 2–4 differently sized particles from varied upper-chest positions. Each follows its own curved path, travel speed and approach angle into the core.



- Added optional JEI API integration for server-data-driven six-part Automaton assembly and 50-Magica core infusion, with pedestal catalysts and a Recipes link in the assembly screen.



- Added opt-in side-camera particle captures and actual JEI recipe lookup/display checks to the Lab scenario.



## 0.2.0 — 22 October 2026



- Added independent Magica collection, HUD, source eligibility and placement provenance; world infusion spends exactly 50 points per full core.



- Added the complete survival recipe chain, six-component atomic output assembly, permanent item hologram, 16-pixel component art and a half-height black/white infuser with animated donor transfer.



- Added generic Unassigned/Lumberton jobs, placement pause, generation-checked portable identities, health-preserving Wrench packing and authoritative saved-link reconciliation.



- Replaced the single-worker totem with shared paginated rosters, independent homes/alerts and shared upgrades/storage. Preserved existing worker inventories, IDs and bindings.



- Added nearest-to-totem fair dispatch, adjacent collision-aware routes, transient path deferral, all eight normal Overworld tree families, natural attachment cleanup and compact grounded felling fallback.



- Kept cargo between trees while the next output fits. Required totem visits unload all accepted cargo across alternatives and restock empty axe slots; blockers recover independently.



- Added persistent timber processing progress, released-job recovery, positional work impacts and the corrected 20%/40% speed formula.



- Expanded server regression coverage to 46 tests, including generated-tree approach/felling, exact recipes, independent Magica, infusion transactions, assembly, shared dispatch, packing, migration, multi-chest recovery and waterlogged mangrove preservation.



## 0.1.1 - 22 October 2026



- Fixed creative-mode wand selection being lost between clicking a Lumberton and clicking its totem. Minecraft supplies a disposable item-stack copy to the entity callback in creative mode; the mod now saves the selection on the actual wand in the interacting hand.



- The same correction allows creative spawn-egg workers to be claimed and bound to a pedestal.



- Added game tests that exercise `Player.interactOn` followed by `ServerPlayerGameMode.useItemOn`, covering creative and survival assignment in both hands and creative worker claim/home/assignment. The creative tests reproduced the lost selection before the fix.



- Existing workers, wands, inventories, and worlds remain compatible. Restart Minecraft after installing the update, then select the worker again.



## 0.1.0 - 22 October 2026



First playable Lumberton with custom model and animation, pedestal creation, totem forestry, persistent inventories and bindings, tree protection, and upgrades.
