# Automatons cumulative regression checklist

Feature history: **0.1.0 through 0.18.7**. Test target: **0.18.7**. Prepared: **2026-12-05**.

This is a cumulative feature-level checklist: it covers the original systems, subsequent additions, and reported regressions using the final expected behavior. It is not a request to install and replay every historical version. All cases start unchecked; this document is a test plan, not a record of passing results.

**342 checks: 337 gameplay/runtime checks and 5 automated-verification follow-ups.** The sections follow setup and progression, shared systems, professions, vehicles, funerals, interfaces, and combined stress tests.

Each case gives an action and its expected result. Record PASS, FAIL, BLOCKED, or N/A against its stable ID. P0 covers crashes, duplication/loss, progression blockers, and recent recurring failures; P1 covers ordinary functionality and recovery; P2 covers presentation and optional integrations. Run P0 first, then the remaining cases by system.

Use a disposable new world for construction, deaths, excavation, and ore regeneration, plus a separate copy of an established settlement for persistence and documented saved-state recovery. Use normal speed for baseline behavior; repeat the relevant stress cases at speed 5. Keep game rules, configuration, mod versions, worker equipment, and starting inventory recorded. Creative setup is useful, but perform material-consumption and loot checks in Survival.

For shared systems, repeat representative cases with two workers, two players, chunk unload/reload, and a full process restart. Test single-player first and a matching-version dedicated server or LAN session afterward. Optional integration cases are N/A when that integration is absent; also test starting without the optional mod.

Failure record: `Case ID | build/hash | world | dimension/coordinates | worker name/profession | speed/modules | steps | expected | actual | restart effect | log/screenshot`.

## Historical scope and replaced behavior

| History | Features carried into this checklist |
| --- | --- |
| 0.1.0–0.1.1 | Initial forestry, inventories, storage, ownership, protection, recall, persistence, Creative Wand selection |
| 0.2.0–0.2.4 | Six-part assembly, independent energy, infusion, shared worksites, names/identity foundations, connected tree felling, optional JEI |
| 0.3.0–0.4.2 | Mining, underground storage, personal names, Find, courier logistics, construction, access recovery |
| 0.5.0–0.6.0 | Network worksites, builders/farmers, Lumina/Lumite progression, retirement of old upgrades |
| 0.7.0–0.9.1 | Handbook, fuel pieces, construction staging, Collector/Tank, real fallen logs, Machine and Operatorton |
| 0.10.0–0.13.10 | Expanded professions, operating charge, shelter, Town UI, advancements, ghosts, storage ownership, worksite recovery |
| 0.14.0–0.16.2 | Landscapers, lights/Ashwisp, maps/testing commands, outfits/designer, Guard Tower, crafting dependencies, shared elevator and crews |
| 0.17.0–0.17.9 | Energy conversion, Loader/networks, elevator safety, guard/quarry corrections, speed/teleport commands, cave lining and cargo |
| 0.18.0–0.18.7 | Recharge rescue, modules, scooter, bridges, graves/funerals, bedrock completion, worker recovery, warehouse tier and bridge retirement |

| Historical behavior | Expected behavior in 0.18.7 |
| --- | --- |
| Direct ingredient-button creation; amethyst/core infusion | Six-part assembly and four-corner Lumite shard infusion |
| Magica-facing names and old point values | Lumina labels; current 1 mB = 1 Lumina accounting; preserved compatibility IDs |
| Installed Totem Range/Lumber/Mining/Speed/Efficiency upgrades | Retired inert items; current worker modules and commands are separate systems |
| One worker per Totem; freely chosen profession dropdown | Six production places, assignment-selected profession, separate guard roster |
| Minington quarry mode and Quarryton ladder access | Fixed Minington strip mines retain ladders; Quarrytons use their separate elevator |
| Automatic quarry void pause/acknowledgement | Active-layer cave floor/perimeter lining; manual pauses remain meaningful |
| Partly filled new bottles | Whole servings; legacy partial bottles preserve their actual paid contents |
| Axis-aligned, water-only bridges; permanently managed designated bridges | Arbitrary horizontal endpoints over water or dry terrain; completed designated bridges retire into landscape |
| Eight warehouse double chests only | Twelve in new warehouses; designated added tier usable in completed older warehouses |
| Quarry upgrade scan on every update | The special upgrade scan belonged to 0.17.0 only; current loading must not repeatedly recall workers or charge for gates |

Very old worlds are not promised a universal migration path. Use archived fixtures for explicitly supported compatibility cases below; do not interpret retired mechanics as features to restore.

## Release installation and runtime

- [ ] **REL-01 P0** Start a new world with the release JAR, Java 17, the supported Forge build, and GuideME — reach gameplay without an Automatons startup exception.
- [ ] **REL-02 P0** Open a copy of the current settlement, save, exit the JVM, and reopen — blocks, workers, jobs, inventories, and network identities remain usable.
- [ ] **REL-03 P1** Start a dedicated server without client-only integrations — no client renderer or optional-integration class loads on the server.
- [ ] **REL-04 P1** Join with a matching client and a second late-joining client — entities, menus, vehicle state, and appearances agree.
- [ ] **REL-05 P1** Install through the release installer while Minecraft is running — replacement is refused; repeat when closed and verify the installed JAR hash and backup.
- [ ] **REL-06 P1** Update an untouched handbook pack — current pages and assets install and enable correctly without leaving an active obsolete pack.
- [ ] **REL-07 P1** Update a handbook containing customized pages, extra files, and intentional deletions — preserve those edits according to the installer policy and retain backups.
- [ ] **REL-08 P2** Launch without JEI, JER, and JourneyMap, then with the supported integrations — gameplay works without them and integration pages/markers work with them.

## Survival progression and recipes

- [ ] **REC-01 P0** Complete the survival chain from Lumite and collected Lumina through shards, cores, body parts, Pedestal, Wand, Totem, and first Builder — no Creative-only ingredient or impossible dependency is required.
- [ ] **REC-02 P1** Craft every active registered recipe and compare its handbook/JEI display — ingredient alternatives, output counts, and remainders match the actual recipe.
- [ ] **REC-03 P1** Craft ordinary arms and legs — the paired recipes yield two matching parts; the torso remains distinct from a Lumina Core.
- [ ] **REC-04 P1** Craft a core with four completed infused shards and an Empty Core — partial/raw shards fail and no extra personal Lumina is charged.
- [ ] **REC-05 P0** Try ordinary, armored, incomplete, and mixed body-part sets — only valid complete matching sets yield their intended worker type.
- [ ] **REC-06 P1** Convert Coal and Charcoal to eight pieces and back — exact item conservation; pieces burn for one-eighth the parent duration and cannot replace whole coal in unrelated recipes.
- [ ] **REC-07 P1** Craft Hammer, Wrench, Guard Door, Loader, modules, Machine parts, and Scooter components — current recipe outputs and durability are correct.
- [ ] **REC-08 P0** Offer filled, fractional-content, bottle-containing, and Creative Tanks to recipes requiring an ordinary empty Tank — reject them without deleting contents.
- [ ] **REC-09 P1** Craft a Bore using damaged versus undamaged diamond pickaxes — only the required undamaged inputs qualify.
- [ ] **REC-10 P2** Inspect recipe availability — retired upgrade items/plate have no active acquisition or install path; the Creative Tank has no Survival recipe.

## Lumina rewards and Lumite ore

- [ ] **LUM-01 P1** Harvest eligible logs, mature crops, berries, flowers, leaves, grass, and stems — rewards follow current eligibility; immature/ineligible blocks do not receive mature-harvest rewards.
- [ ] **LUM-02 P0** Cancel a protected break, repeatedly place/break a block, and break both halves of a tall plant — no unpaid, duplicated, or repeat-placement reward.
- [ ] **LUM-03 P1** Compare player, worker, and Machine harvests — workers do not generate player Lumina; eligible Machine Blade rewards credit its engine once; Bore work grants none.
- [ ] **LUM-04 P0** Collect mixed small/large orbs, spend energy, save, and reload — exact fractional thirds survive with no rounding gain or loss; XP and Mending stay independent.
- [ ] **LUM-05 P2** Observe orb attraction, water behavior, merging, and the HUD — correct size/value distinctions, no fraction characters in the numeric label, readable XP/health/hotbar placement.
- [ ] **LUM-06 P1** Generate fresh stone/deepslate terrain — Lumite appears only under its configured generation rules; loading existing chunks does not silently regenerate ore.
- [ ] **LUM-07 P1** Mine both Lumite variants with wrong-tier tools, ordinary picks, Fortune, and Silk Touch — appropriate shards or matching ore blocks, no ore XP or extra Lumina.
- [ ] **LUM-08 P2** View ore in light and darkness — veins are emissive while surrounding rock remains normally lit; the block emits no world light.
- [ ] **LUM-09 P0** Load a documented pre-0.17 energy fixture twice — point values/settings convert once, physical fluid quantities stay unchanged, and the second load does not double anything again.

## Infusing Pedestal

- [ ] **INF-01 P1** Place raw shards in all four corners independently — each appears in its own socket; incorrect items do not occupy a corner.
- [ ] **INF-02 P0** Infuse one shard, then four together — each costs 50 Lumina; all corners share two points per four active ticks rather than multiplying throughput.
- [ ] **INF-03 P0** Retrieve a partial shard, reinsert it, and restart the world — paid progress and donor ownership persist without charging twice.
- [ ] **INF-04 P1** Move the donor beyond range, log out, or exhaust their balance — transfer pauses; returning restores progress without unloaded-time catch-up.
- [ ] **INF-05 P0** Use multiple players, Wizards, and fluid sources simultaneously — the shared scheduler spends each contribution once and never overfills a shard.
- [ ] **INF-06 P1** Supply loaded Collectors/Tanks at eight blocks and just beyond eight blocks — only in-range eligible sources fund infusion, including when players leave.
- [ ] **INF-07 P0** Break a partly occupied Infuser — every shard and paid remainder is recovered once; no phantom corner inventory remains.
- [ ] **INF-08 P1** Collect a finished shard with empty, matching, full, and mismatched hands — only valid pickup succeeds; a full destination leaves the shard intact.
- [ ] **INF-09 P1** Hold completed shards with an empty offhand — no unintended offhand retrieval/reinsertion loop.
- [ ] **INF-10 P2** Watch transfer, completion, and pickup — bottom-up fill, steady shard scale, bounded particles/runes, rate-limited transfer audio, and single completion/pickup feedback.

## Collectors, Tanks, bottles, and the Lumina Drain

- [ ] **FLD-01 P1** Place eligible producers inside and outside the Collector's 9×9 horizontal footprint and configured height — only in-range loaded sources contribute.
- [ ] **FLD-02 P0** Overlap several Collectors on the same plants — shared allocation does not multiply producer output; full/paused collectors do not consume reserves.
- [ ] **FLD-03 P1** Drain plants/crops through exhaustion, including a reload — saved reserves decrease; Dead Plants/Crops replace exhausted sources; trees do not exhaust.
- [ ] **FLD-04 P1** Break dead vegetation using hand, shears, Fortune, or Silk Touch; apply bone meal — no drops, Lumina, or renewed growth.
- [ ] **FLD-05 P0** Fill a bottle near the 250 mB threshold — filling is atomic and removes exactly one serving; insufficient fluid leaves it empty.
- [ ] **FLD-06 P0** Pick up floating bottles with occupied hands/full inventory — bottle contents survive insertion or a single dropped item; the Collector stays placed.
- [ ] **FLD-07 P0** Drink/pour a full bottle and process a legacy partial serving — preserve whole-serving rules, glass return, and exact legacy contents without repeated conversion.
- [ ] **FLD-08 P1** Fill bottles/buckets from Tanks, including water — require a full serving and retain untransferred fluid.
- [ ] **FLD-09 P0** Put a Tank above a Collector; fill it or use incompatible fluid — correct transfer direction/rate, no mixing, and overflow stays in the Collector.
- [ ] **FLD-10 P1** Connect Forge fluid handlers — supported side/bottom extraction works; Collector top piping remains unavailable.
- [ ] **FLD-11 P0** Wand-pack, place, and reload a filled Tank — type, amount, fractional state, and identity remain correct; ordinary breaking creates only the intended temporary uncollectable spill.
- [ ] **FLD-12 P0** Stand on a Lumina Drain, then leave or fill the receiving Tank — exchange personal points for equal mB, stop at real capacity, and preserve fractional remainders.
- [ ] **FLD-13 P1** Test the Creative Tank — unlimited valid extraction, no accepted incoming fluid, no survival recipe, and no spill or fuel duplication path.

## Assembly, identity, naming, and portability

- [ ] **ID-01 P0** Insert stacked parts by normal click and shift-click — each assembly slot accepts one; taking output consumes one of each required part once.
- [ ] **ID-02 P0** Inspect a result repeatedly, close the menu, or attempt pickup with full inventory — previews do not consume parts or create additional workers/names.
- [ ] **ID-03 P0** Have two viewers take the same result concurrently — exactly one assembly commits.
- [ ] **ID-04 P1** Create and rename workers using spaces and accented names — consistent names in entities, rosters, packed items, commands, and reloads.
- [ ] **ID-05 P0** Create/rename enough workers to exercise collisions using a fixture — identity/name reservations remain consistent; stale previews do not reserve permanent identities.
- [ ] **ID-06 P0** Pack and redeploy each worker type — preserve identity, name, health, charge, appearance, modules, and valid links; tools/cargo drop separately exactly once.
- [ ] **ID-07 P0** Redeploy a copied/stale portable identity in a fixture — it cannot create a second active copy of the same worker.
- [ ] **ID-08 P1** Destroy/recreate home or work anchors, then use Change Home — no accidental rebinding merely because a new block occupies the old coordinates.
- [ ] **ID-09 P0** Reassign with incompatible tools and full cargo — safely relocate equipment or reject the reassignment; never delete it.
- [ ] **ID-10 P1** Unload or change dimension while links exist — preserve valid unloaded links without teleporting or force-loading destinations.

## Pedestal networks, Totem placement, and Loader

- [ ] **NET-01 P1** Place a Totem with and without an owned same-dimension Pedestal within 128 horizontal blocks — only an eligible network can accept it.
- [ ] **NET-02 P0** Place or move a Pedestal at 256 blocks and beyond the separation threshold, including different heights/owners and unloaded neighbors — enforce persistent spacing correctly.
- [ ] **NET-03 P0** Pack and relocate a Pedestal with contents and links — restore one authoritative network; rejected placement retains contents and assignments.
- [ ] **NET-04 P0** Use a duplicated Pedestal token — it cannot activate the same network twice.
- [ ] **NET-05 P1** Preview every building in all four rotations — anchor, material bill, reserved courtyard/pasture, and ghost agree with construction.
- [ ] **NET-06 P0** Freeze, inspect, reposition, cancel, disconnect, die, or change dimension during placement — no premature reservation/construction; refund one Totem in Survival and no extra item in Creative.
- [ ] **NET-07 P1** Hold right-click or click a different ghost block — confirmation requires the intended separate released click on the ghost Totem.
- [ ] **NET-08 P1** Preview protected or overlapping plots at different elevations — reject the complete conflicting footprint and show a useful reason.
- [ ] **NET-09 P1** Assign six ordinary workers plus guards — six production slots, separate guards, correct automatic profession, and owner/network restrictions.
- [ ] **NET-10 P1** Change a site's profession after releasing workers — preserve the old physical building and start the new approved plan paused.
- [ ] **NET-11 P0** Break a Totem during construction or production — release jobs/reservations safely, preserve physical buildings/storage, and cancel affected deliveries without item loss.
- [ ] **NET-12 P1** Leave a valid site unloaded or paused — orphan cleanup must not delete it; a genuinely missing loaded anchor releases stale reservations.
- [ ] **NET-13 P1** Install/remove a Loader and unload/reload its Pedestal — loaded ticking follows the 128-block circle and releases tickets when removed or carried.
- [ ] **NET-14 P0** Use neighboring Loader coverage with a shared edge chunk — removing one Loader must not release the other's ticket or leave an orphan ticket.
- [ ] **NET-15 P2** Inspect Loader UI and Town — centered Loader label/slot, no old details block underneath, correct one-item slot and last-known unloaded records.

## Wand, ownership, and protected areas

- [ ] **PRO-01 P1** Select workers in Survival and Creative, including main/offhand use — selection works without unintended attacks or scrolling the hotbar in mode-change gestures.
- [ ] **PRO-02 P1** Cancel or allow an Assign selection to expire — no delayed assignment occurs; foreign or wrong-network targets are rejected.
- [ ] **PRO-03 P0** Confirm/cancel Protect and Revoke across negative and positive heights — only confirmed authorized changes apply to the whole chunk.
- [ ] **PRO-04 P0** Attempt harvesting, construction, lining, tree falling, vehicle cutting, and repairs across protection — denied world edits consume no items or energy for an edit that never happened.
- [ ] **PRO-05 P1** Walk through protected areas and service permitted storage — protection blocks destructive work rather than unnecessarily stopping ordinary travel.
- [ ] **PRO-06 P2** Show adjacent protected chunks and an unprotected hole — correct outer boundaries without interior duplicate walls; overlays clear appropriately.

## Appearance and wardrobe

- [ ] **ART-01 P1** Open a pending ordinary assembly — one reserved name and original Neutral appearance remain stable across previews, blocked pickup, and reload.
- [ ] **ART-02 P1** Edit all wood, silhouette/build/height, eye style/color/opening/spacing fields — preview and committed worker agree; fixed eye styles disable only the relevant controls.
- [ ] **ART-03 P0** Randomize, Save, Cancel, and Reset — Reset restores the complete individual original roll; Cancel leaves the saved appearance unchanged.
- [ ] **ART-04 P1** Change garment colors, sunglasses, and flowers, then change profession and back — separate per-profession wardrobe and accessories persist.
- [ ] **ART-05 P1** Close a live editor while work is enabled or manually paused — release only the temporary editing pause; no permanent NoAI or unexpected work resumption.
- [ ] **ART-06 P1** Attempt unauthorized/stale edits and body editing after assembly — reject invalid changes; Guards keep their fixed armored designer behavior.
- [ ] **ART-07 P2** Inspect all professions during walking, chopping, climbing, riding, and mourning — no overlapping faces, missing iron bands, eye bleed-through, or detached tools/clothes.
- [ ] **ART-08 P1** Use shortest/tallest and Slim/Stocky workers at doors; check another client — cosmetics do not alter physical clearance and observers see identical saved appearances.

## Shared worker inventory, movement, shelter, and charge

- [ ] **WRK-01 P1** Equip accepted/rejected tools and duplicates — one tool per kind, correct slot rules, and no automatic duplicate-tool restocking loop; old saved equipment is preserved.
- [ ] **WRK-02 P0** Collect nearby item drops while idle, working, and paused — obey ownership, delay, visibility, metadata, and real capacity; partial pickup leaves the correct remainder.
- [ ] **WRK-03 P1** Walk through doors, corners, lower path blocks, slabs, stairs, hills, and one-block rises — finish navigation nodes without nudging or repeated destination changes.
- [ ] **WRK-04 P1** Send multiple workers through doors and tower ladders — shared passage timing, no closure on occupants, and clear waiting positions.
- [ ] **WRK-05 P1** Trigger dusk and nearby threats — ordinary workers choose reachable enclosed shelter, including eligible player houses; tree canopies do not qualify.
- [ ] **WRK-06 P1** Keep a hostile outside the shelter, then remove it at dawn — doors stay secure while dangerous and jobs resume when safe.
- [ ] **WRK-07 P1** Recall and resume a mixed workforce — ordinary workers return home with progress retained; guards use their outdoor recall patrol.
- [ ] **WRK-08 P0** Measure loaded charge, sleep/time commands, unloads, and restart — two points per 1,200 loaded ticks, retained partial interval, no charge for skipped world time.
- [ ] **WRK-09 P0** Reach four charge, drink a bottle, or reach zero — correct service priority, 250-point serving/glass return, and stable shutdown pose/location until recharge.
- [ ] **WRK-10 P1** Expose workers to standard hostile goals and conditional vanilla special/Brain mobs — attacks retain the mob's applicable hostility and perception rules.
- [ ] **WRK-11 P1** Walk past ordinary flowers and protected Collector gardens — incidental gathering does not damage gardens or run during fighting, fleeing, or climbing.

## Buildington construction and repairs

- [ ] **BLD-01 P0** Bootstrap the first Workshop without a Runner — use the permitted doorway staging chests, real Hammer, construction chest, and actual materials.
- [ ] **BLD-02 P0** Place personal chests beside completed workshops and projects — builders use only authorized workshop storage and their own project chest.
- [ ] **BLD-03 P1** Begin with partial materials, then add the missing item later — stage the chest, clear/build feasible work, retain the project, and fetch the actual shortage.
- [ ] **BLD-04 P0** Fill all builder cargo slots before a needed-material trip — retain needed stock, unload safely, and avoid recycling unrelated site items indefinitely.
- [ ] **BLD-05 P1** Build every current schematic in all rotations — correct anchors, material quantities, foundations, courtyard/pasture, frame contents, and final readiness.
- [ ] **BLD-06 P1** Clear uneven ground and overhead natural foliage — preserve protected structures/fluids, use permitted supported work positions, and recover temporary supports where applicable.
- [ ] **BLD-07 P0** Build around matching blocks, extra interior workstations, and containers — credit correct blocks, preserve allowed additions, and conserve obstructing container contents.
- [ ] **BLD-08 P0** Place the first half of a double chest, add contents, then place the other half — first half renders singly and joining retains inventory; doors cost one item per complete door.
- [ ] **BLD-09 P1** Give multiple builders multiple projects — share claims/material demand, choose separate work positions, and return old-project supplies before reassignment.
- [ ] **BLD-10 P1** Finish while the temporary chest contains leftovers or workshop storage is full — recover all items exactly once and report useful storage details until space exists.
- [ ] **BLD-11 P1** Leave a builder idle far from its completed Workshop, then approve a project — return indoors and subsequently resume the new job.
- [ ] **BLD-12 P0** Replace a lost Totem at the original anchor/rotation — credit existing blocks and displays without replacing correctly located chests or demanding a duplicate full bill.
- [ ] **BLD-13 P0** Check repairs on an intact completed building — remain complete; no yellow construction outline or new material bill.
- [ ] **BLD-14 P1** Remove a recorded block, then separately replace one with a different player block — repair missing work once using supplies; preserve the player's replacement.
- [ ] **BLD-15 P0** Deny a repair through protection/placement events, reload, then remove the restriction — no supply loss and work can retry; unloaded cells are not reported as missing.

## Lumberton forestry

- [ ] **LOG-01 P1** Harvest oak, birch, spruce, jungle, dark oak, acacia, mangrove, and cherry, including supported 2×2 trunks — correctly recognize owned tree structure and deliver expected wood.
- [ ] **LOG-02 P1** Test hills, terraces, diagonal acacia branches, missing lower trunk logs, and floating crowns — reach available work instead of stopping after the first two logs.
- [ ] **LOG-03 P1** Place loose/sideways/stripped logs and separately tracked structural wood — harvest eligible loose timber while preserving player building logs and registered structures.
- [ ] **LOG-04 P1** Grow a new tree using bone meal — generated logs remain natural; pre-existing building wood is not reclassified. Old ambiguous protection records remain protected.
- [ ] **LOG-05 P1** Block one tree or its leaf approach while leaving another reachable — release/defer the stalled job and select other work rather than monopolizing it.
- [ ] **LOG-06 P0** Let overlapping worksites target the same tree/fallen timber — one active claim and one set of drops, including after recall or reload.
- [ ] **LOG-07 P1** Compare axe tiers, enchantments, breakage, and replacement stock — actual tool timing/wear, no duplicate-tool loop, and real replacement pickup.
- [ ] **LOG-08 P1** Fell from the lowest three rooted log levels as player and worker — connected upper tree falls; uncut lower stump remains harvestable; initiating drops/wear occur once.
- [ ] **LOG-09 P0** Fall across grass, natural leaves, waterlogged attachments, and another canopy — conserve eligible drops, fluids, neighboring trees, and protected/placed foliage.
- [ ] **LOG-10 P0** Interrupt a fall or manually replace/remove landed logs — persistent ledger/recovery cannot duplicate wood or overwrite replacement blocks.
- [ ] **LOG-11 P1** Harvest high logs using real climbing supplies and reload mid-climb — reachable safe footing and recovery of paid supports afterward.
- [ ] **LOG-12 P1** Require a pickaxe obstacle to be removed — Lumberton requests capable Minington help, works elsewhere, and resumes after assistance without breaking stone with an axe.
- [ ] **LOG-13 P1** Finish trees with carried saplings, including dark oak — consume actual stock, use valid planting spaces, and preserve path/garden exclusions.
- [ ] **LOG-14 P1** Gather dropped logs and partial harvest loads, then fill storage — unload according to batching, retry available alternatives, and clear false storage alerts when service resumes.

## Minington strip mines

- [ ] **MIN-01 P1** Build a new Mine — construct the physical twenty-block access, first landing, and four double-chest depot from actual supplied materials.
- [ ] **MIN-02 P1** Excavate fixed corridors/side passages and a later level — correct rotations and saved geometry, with subsequent levels four blocks lower.
- [ ] **MIN-03 P0** Run multiple miners, recall during ladder travel, and reload at a landing — exclusive passage/work claims and no duplicate cuts or lost progress.
- [ ] **MIN-04 P1** Remove the top or an intermediate ladder rung — a miner replaces it with real stock and completes travel without climbing into the roof.
- [ ] **MIN-05 P1** Fill one underground depot then all depots — use alternatives, wait with intact cargo when full, and resume when space returns.
- [ ] **MIN-06 P1** Test tool tiers, Efficiency, durability, ore loot/XP, and torch replacement — match actual tools and conserve replacement lighting/items.
- [ ] **MIN-07 P0** Encounter gravel, a side cave/fluid boundary, or central-access hazard — safe settling/branch termination or explicit central pause, no flooding or uncontrolled drops.
- [ ] **MIN-08 P1** Pause, unload, restock, recall, and provide forestry assistance — preserve exact mine progress and return to its workload afterward.
- [ ] **MIN-09 P1** Supply supported modded natural stone — valid excavation obeys material/tool tags; unrelated protected structures remain excluded.

## Quarry excavation, lining, and supplies

- [ ] **QUA-01 P0** Create a new Quarryton at an existing working quarry — recognize actual excavation, avoid stale void/structure warnings, and begin available work.
- [ ] **QUA-02 P1** Excavate the fixed 15×15 pit with several workers — complete layers using separate claims/rows without duplicate cuts or constant stand-turn-mine-turn movement.
- [ ] **QUA-03 P1** Occupy a selected work position — defer/select other work or let an eligible colleague move aside rather than wait permanently.
- [ ] **QUA-04 P1** Supply pickaxe and shovel in different registered shack chests — collect both; use shovel on soil and pickaxe on pickaxe materials.
- [ ] **QUA-05 P1** Break either tool — fetch a real replacement; absent shovel permits pickaxe soil work plus a request, absent/insufficient-tier pickaxe prevents invalid mining.
- [ ] **QUA-06 P0** Put Torches and filler in different chest pairs/halves, including rotated quarries — both needs are recognized and satisfied without manual relocation.
- [ ] **QUA-07 P0** Fill both cargo rows and partial stacks, then pack/reload/unload — all default eighteen slots participate with exact contents and no silent overflow.
- [ ] **QUA-08 P1** Place Cobblestone/Deepslate or another breakable block in a cleared level — revisit upper refill before progressing underneath it; use real climbing supports when needed.
- [ ] **QUA-09 P1** Add floor/wall torch variants — cleanup skips torches as targets; ordinary support removal may still drop them.
- [ ] **QUA-10 P0** Mine gravel layers, columns, and corners with multiple workers/full cargo — retreat progresses, falling material settles, and sound/drop counts do not explode or crash the client.
- [ ] **QUA-11 P1** Open cave air below an active cell and along each perimeter side — use carried Cobblestone then Dirt, preserve existing rock, and omit diagonal corner fill.
- [ ] **QUA-12 P0** Run out of filler after mining, restock, reload, or change workers — finish that cell's required lining once without rebuilding old upper floors.
- [ ] **QUA-13 P1** Exercise Pause Excavation, Resume Excavation, and Clear Warning & Resume — clear only the intended stale warning, retaining independent work/manual pauses.
- [ ] **QUA-14 P0** Approach bedrock in any pit or elevator column — stop with the three-intact-layer buffer below the deepest cut, complete the quarry, and recall every assigned Quarryton.
- [ ] **QUA-15 P0** Reload completion or a previously over-excavated bedrock approach — preserve completion and available safe exit; no attempt to cut bedrock or reopen for refill blocks.
- [ ] **QUA-16 P0** Encounter water/lava, a denied filler placement, or an unloaded boundary while lining — preserve fluid containment, charge only successful placements, and never treat unknown cells as safe air/ground.
- [ ] **QUA-17 P1** Reach the configured stopping depth and dimension minimum, then add an upper refill at an ordinary depth-completed quarry — honor depth bounds, clean eligible upper refill without reopening deeper excavation, and retain the separate bedrock-completion rule.

## Quarry elevator

- [ ] **ELV-01 P0** Build all four quarry orientations — six paid deck planks become one platform, with correct gates, collision, approaches, and lower docking height.
- [ ] **ELV-02 P1** Use the single configurable activation key from the deck and lower approach — correct opposite-dock travel/call behavior and prompt matching the binding.
- [ ] **ELV-03 P0** Ride as a player alone and alongside workers — smooth continuous motion, standing worker pose, no shaking, clipping, reversed corrections, or falling through.
- [ ] **ELV-04 P1** Board four workers and queue a fifth — distinct rider positions, safe overflow waiting, and no pushing into the shaft.
- [ ] **ELV-05 P0** Approach from shaft corners and uneven one-block terrain — use supported entrance routing without needing a player nudge or manually placed bridge blocks.
- [ ] **ELV-06 P0** Call an absent deck while miners walk/work nearby — ordinary navigation never enters the open shaft; only valid platform boarding crosses its boundary.
- [ ] **ELV-07 P0** Request descent before required lower excavation is finished — nearest eligible Quarryton claims preparation; descent waits for actual clearance.
- [ ] **ELV-08 P0** Excavate shaft gravel with full cargo — at most one access block cut per tick, exact overflow drops, no recursive task/crash/sound burst.
- [ ] **ELV-09 P1** Stop with supported ground one block below the deck — riders can step down; the empty elevator subsequently returns to the top.
- [ ] **ELV-10 P0** Change lower-stop depth with exiting passengers — finish any active crossing; riders still wholly aboard an unusable old landing can continue to the current cleared stop.
- [ ] **ELV-11 P0** Save/reload during travel, partial excavation, boarding, and disembarking — preserve platform identity, passengers, stop depth, and recoverable progress.
- [ ] **ELV-12 P1** Send competing calls from both docks; occupy a gate threshold — no mid-trip reversal, gate closure through a rider, or repeated opening sound every tick.
- [ ] **ELV-13 P0** Send builders, guards, Runners, and vehicle passengers toward the pit — retain non-Quarryton exclusion while surface hut storage remains accessible.

## Farmington fields

- [ ] **FAR-01 P1** Supply hoe, water bucket, glass, and planting stock — create/adopt the 9×9 field with eighty crop cells and protected center water.
- [ ] **FAR-02 P1** Choose all three strips with wheat, carrot, potato, and beetroot samples — correct crop assignments; selector samples are not consumed.
- [ ] **FAR-03 P1** Change a crop selection or clear it with an empty cursor — finish existing mature harvest appropriately, replace with the chosen crop, or disable planting in that strip.
- [ ] **FAR-04 P0** Use several farmers and a Runner collecting outputs — exclusive harvest claims and sufficient retained replant stock, including after field expansion.
- [ ] **FAR-05 P1** Enable/disable bone meal and exhaust a crop source — real stock use; dead crops clear and replant without free harvest.
- [ ] **FAR-06 P1** Add farmland after initial discovery — bounded rescan adopts eligible cells without resetting old selectors or taking another farm's plots.
- [ ] **FAR-07 P0** Break a soil cell, reload, then hoe it again — old claims/replant memory disappear; later rediscovery is possible; harvesting only the crop preserves the soil record.
- [ ] **FAR-08 P1** Exhaust seeds, break the hoe, fill storage, and restart — actionable requests and recovery with saved field progress.

## Runnerton logistics and rescue

- [ ] **RUN-01 P1** Collect output from each producer and underground mine depot, then deliver requested tools/materials — physically travel and transfer real inventory.
- [ ] **RUN-02 P0** Give two Runners separate requests at one site and one large shared backlog — permit concurrent disjoint work while retaining one courier per explicit request.
- [ ] **RUN-03 P0** Overlap worksite ranges on the same chest/double chest — canonical stock/space reservations prevent duplicate collection and overdelivery, including across reload.
- [ ] **RUN-04 P1** Offer a small routine batch, a mature batch, a full source, and a one-item explicit request — applicable batching/relief rules work without delaying urgent requests unnecessarily.
- [ ] **RUN-05 P0** Move or remove source stock after reservation; fill or unload the destination — revalidate, retain in-transit cargo, and retry/return it without duplication or disappearance.
- [ ] **RUN-06 P0** Put valuables in nearby personal chests and reserve supplies at worksites — use registered storage only; leave protected construction stock, replant stock, tools, and local bottle reserves.
- [ ] **RUN-07 P1** Request bottles for staffed, unstaffed, and unloaded-worker buildings — correct building reserve, minimum one, with filled delivery stock sourced from eligible Wizard storage.
- [ ] **RUN-08 P0** Place new/legacy filled-bottle cargo on a cancelled route — preserve/return it appropriately; do not redistribute another building's recharge reserve.
- [ ] **RUN-09 P1** Deliver near a recipient at a door or inside the Wizard courtyard — complete the handoff before unnecessary exit routing and finish physical travel without nudging.
- [ ] **RUN-10 P0** Strand a worker at zero charge with two Runners available — one rescue claim, legitimate fuel source, conserved bottle/glass, and Runner personal spare retained.
- [ ] **RUN-11 P0** Manually recharge the stranded worker before rescue arrives — cancel redundant service without consuming a second bottle; worker wakes normally.
- [ ] **RUN-12 P1** Remove or pause a courier mid-job, then reload — release/adopt only valid claims while preserving loaded and carried items.

## Warehouse storage

- [ ] **WAR-01 P1** Construct a new Warehouse — four stacks of three double chests, twelve inventories/648 slots, usable lids, and clear central aisle.
- [ ] **WAR-02 P0** Complete an older eight-pair warehouse and add the designated middle tier — Runners recognize the four added pairs without reopening construction or rebilling the old project.
- [ ] **WAR-03 P0** Fill the original eight pairs, leave the added tier free, and deliver output — use the new tier; restart and repeat pickup from that tier.
- [ ] **WAR-04 P1** Remove one half, block a lid, and restore a pair — exclude unusable inventory, conserve contents, and rediscover service when repaired.
- [ ] **WAR-05 P0** Put arbitrary personal chests nearby or straddling an authorized boundary — the added-tier allowance does not become unrestricted personal-storage access.

## Crafterton production

- [ ] **CRA-01 P1** Break a worker tool with a suitable replacement already in stock — deliver the existing item before producing another.
- [ ] **CRA-02 P0** Request an iron pickaxe with zero, one, and three ingots available — smelt only the deficit, consume two sticks/three ingots, and deliver to the original requester.
- [ ] **CRA-03 P1** Exercise crafting, furnace, and blast-furnace recipes with alternatives and multi-output recipes — use compatible stations and real ingredients/fuel/remainders.
- [ ] **CRA-04 P0** Use two crafters, multiple recipients, and several furnaces — disjoint quantity claims and no duplicate credit for stock, incoming deliveries, or committed furnace inputs.
- [ ] **CRA-05 P0** Reload during ingredient transit, cooking, and output collection — adopt existing commitments rather than issue duplicate batches.
- [ ] **CRA-06 P0** Delete an order from either Requests screen while supplies are in transit or cooking — cancel unstarted work, conserve items/ongoing furnace outputs, and persist dismissal of the same unmet need.
- [ ] **CRA-07 P1** Supply no Wrench, break it, fill output space, or request an unsupported recipe — useful shortage/Details information and recovery after correction.
- [ ] **CRA-08 P1** Let higher-priority requests finish, then take armor from the display — correctly replenish display pieces without starving urgent tool orders.

## Hunterton hunting

- [ ] **HUN-01 P1** Hunt eligible adult wild animals around the 96-block home range — valid prey selection, physical pursuit, actual weapon wear, drops, and storage delivery.
- [ ] **HUN-02 P0** Place babies, equines, pets, and managed/escaped ranch animals among prey — exclude them from hunting.
- [ ] **HUN-03 P1** Use swords, bows, arrows, and enchanted weapons — correct damage/ammunition, no shots through friendly creatures, and replacement requests when needed.
- [ ] **HUN-04 P1** Carry partial cargo far from home, then move within twenty blocks or fill cargo — unload under the proper conditions without forced tiny trips after every animal.
- [ ] **HUN-05 P1** Trigger hostile detection, dusk, and safe dawn — camouflage affects initial detection only; shelter preserves cargo and resumes hunting safely.

## Fisherton docks

- [ ] **FIS-01 P1** Place the dock at shallow/deep source water in each rotation — correct raised foundation and land-side access; submerged decks/insufficient or flowing-only water are rejected.
- [ ] **FIS-02 P1** Assign six Fishertons — separate side positions, open central aisle, appropriate sitting/standing poses, and no entering the water to fish.
- [ ] **FIS-03 P1** Fish with different rods/enchantments/weather — ordinary fishing loot rules, actual rod wear, and one catch per completed attempt.
- [ ] **FIS-04 P1** Drop fish beside/below the dock — nearby eligible fish are collected while watching the lure, without wall pickup or swimming after distant items.
- [ ] **FIS-05 P0** Fill six cargo slots and begin unloading — unload accepted catch while keeping personal fuel; restart without duplicating lure/catch state.
- [ ] **FIS-06 P1** Break a rod, supply its replacement, and resume — clear the resolved tool warning while retaining unrelated shortages.

## Rancherton livestock

- [ ] **RAN-01 P1** Stock sheep/cows/chickens/pigs in an intact pasture — manage only appropriate animals and stop ranch work when the boundary is broken.
- [ ] **RAN-02 P1** Adjust each species target from two to sixty-four and toggle management — breeding/culling follows each setting; shearing, eggs, and milk can continue independently.
- [ ] **RAN-03 P0** Breed with supplied food — consume real stock and honor normal breeding conditions without duplicate children after reload.
- [ ] **RAN-04 P0** Exceed target adults — lead surplus animals into the shed and close the gate before culling; spare babies and the last two adults.
- [ ] **RAN-05 P1** Shear sheep, gather eggs, and milk cows into a compatible Tank — actual tool/container accounting, bucket reuse, and per-cow twenty-minute milking cooldown.
- [ ] **RAN-06 P0** Let livestock escape or unassign/reassign the ranch worker — retain managed-animal protection from Hunters and safely release active leads/jobs.
- [ ] **RAN-07 P1** Fill storage, exhaust supplies, unload animals, and reload mid-task — no lost animal/drop state and normal recovery when service becomes possible.

## Wizard service

- [ ] **WIZ-01 P1** Navigate from gardens through courtyard/ladder to the raised workshop — no entrance loops or competing workers blocking the landing indefinitely.
- [ ] **WIZ-02 P1** Supply flowers and dead garden cells — plant eligible non-tree stock in managed spaces while leaving paths, fountain, and healing approaches clear.
- [ ] **WIZ-03 P0** Bottle from Collectors and tower Tanks — consume real glass/fluid, preserve operating/service reserves, and leave permitted spare bottles for Runners.
- [ ] **WIZ-04 P1** Keep gardening, infusion, and bottling continuously available — duties rotate without indefinitely starving another feasible service.
- [ ] **WIZ-05 P0** Exhaust operating charge separately from the 800-point service reserve — refill the correct pool; one bottle cannot fund both.
- [ ] **WIZ-06 P1** Bring multiple injured same-network workers within four blocks — prioritize low health fairly, heal actual HP at four service points each, and respect per-recipient timing.
- [ ] **WIZ-07 P1** Pause, recall, or leave the tower incomplete — unavailable service is not advertised; player healing and direct worker recharging remain separate systems.

## Guardington combat and recovery

- [ ] **GRD-01 P1** Assemble armored Guards and assign site/circuit duty — correct eighty-HP baseline, armor, permanent profession, separate roster, and full-size collision.
- [ ] **GRD-02 P1** Patrol level ground, slopes, shallow holes, and multiple sites — smooth movement, spaced guards, no endless left/right turning, and outdoor restrictions retained.
- [ ] **GRD-03 P0** Put a hostile in an unreachable cave or behind a sealed barrier — ignore it, choose another reachable target or patrol, then reconsider after access opens.
- [ ] **GRD-04 P1** Fight melee/ranged targets, including Creepers and supported modded hostiles — correct targeting, real damage/durability, and no friendly-fire attacks.
- [ ] **GRD-05 P0** Place bow targets beyond sixteen blocks, behind terrain, and at trajectories that fall short — spend no arrow/durability on invalid shots; move closer when safely possible.
- [ ] **GRD-06 P1** Break a sword or bow while the other still works — retrieve the missing kind from tower storage and retain the request across reload.
- [ ] **GRD-07 P1** Attack one Guard with idle, busy, paused, and depleted colleagues nearby — eligible same-network guards help; existing fights/recovery keep priority and stale calls expire.
- [ ] **GRD-08 P0** Cross down through six HP in a surviving hit — burst once, spend only allowed charge, retain five-percent reserve, and spare players/friendlies/blocks/items.
- [ ] **GRD-09 P1** Heal/recharge after a burst and reload — rearm only after both fifty-percent thresholds; no automatic second burst without another damage crossing.
- [ ] **GRD-10 P1** Reach low health/charge with a usable tower — physically enter, use real healing potions/bottles, return glass, and leave after required recovery thresholds.
- [ ] **GRD-11 P0** Heal using operating charge — five points per actual HP, at most one HP/second toward sixty HP, never spend below twenty through healing.
- [ ] **GRD-12 P1** Remove/block all towers — after immediate retreat and available healing, resume safe patrol rather than wait forever for a tower.
- [ ] **GRD-13 P1** Recall multiple guards — patrol/defend outside the home Pedestal, then restore previous patrols on Resume.
- [ ] **GRD-14 P1** Build the Guard Tower with one chest initially; operate all Guard Door rotations with simultaneous traffic — Stone floor, valid single-to-double chest, full doorway clearance, one door drop, no overlapping faces.
- [ ] **GRD-15 P2** Observe combat eyes, injury tint, burst particles/audio, reduced particles, and disabled lightning flashes — correct state transitions with bounded effects.

## Landscaper paths

- [ ] **LAN-01 P1** Finish several same-owner/network buildings — plan shared outdoor connections rather than duplicate whole routes or connect foreign towns.
- [ ] **LAN-02 P1** Cross consecutive one-block slopes in both directions — supplied matching stairs cover every walking lane with usable headroom.
- [ ] **LAN-03 P1** Encounter natural trees, buildings, gardens, and protected land — request eligible Lumberton help and preserve allowed entrance corridors/exclusions.
- [ ] **LAN-04 P0** Build an automatic short crossing over a gap — consume actual supplies and keep incomplete crossing unavailable to ordinary traffic.
- [ ] **LAN-05 P1** Damage a managed path/automatic crossing and reload — shared repair work persists without duplicate workers/material charges.
- [ ] **LAN-06 P1** Toggle flowers/shrubs and exhaust supplies — honor settings, consume real items, and retain functional walking space.
- [ ] **LAN-07 P1** Compare useful routes, excessive detours, combat, and emergency escape — route preference does not override more urgent or clearly better safe movement.

## Player-designated bridges

- [ ] **BRG-01 P0** Move the end anchor through all horizontal directions, including shallow/steep diagonals — preview connects exact endpoints with continuous usable lanes/railings.
- [ ] **BRG-02 P1** Span water, ravines, ditches, and dry ground with higher/lower end banks — valid supported approaches work; actual deck/headroom obstruction is reported accurately.
- [ ] **BRG-03 P1** Change Wood/Cobblestone and widths three through five — geometry, ghost, material count, and actual construction remain consistent.
- [ ] **BRG-04 P0** Freeze/confirm/cancel and reload an approved diagonal plan — preserve exact endpoints, one Totem cost, and existing matching-block credit.
- [ ] **BRG-05 P0** Build a raised span with missing stair supplies — entrance treads and continuous walking surface come first; restock rather than skip a necessary step.
- [ ] **BRG-06 P0** Resume an older partly fenced bridge — builder can reach remaining work and recover from its own construction layout without repeated player demolition.
- [ ] **BRG-07 P0** Restock from over thirty-two blocks away with harmless grass at the supply chest — verified route segments return to storage without a false obstruction.
- [ ] **BRG-08 P1** Add a real obstruction/gap/headroom problem — do not walk through blocks or unsupported air; Details identifies the actual failed destination/reason.
- [ ] **BRG-09 P0** Finish with leftover supplies and full builder cargo — recover construction chest/items exactly once before final project retirement.
- [ ] **BRG-10 P0** Complete and reload — remove Totem, outline/status, reservations, route/repair metadata, and assignment eligibility; preserve physical bridge blocks.
- [ ] **BRG-11 P0** Load an already completed older bridge with stored items — retire obsolete records without deleting inventories or issuing replacement construction.
- [ ] **BRG-12 P1** Send ordinary workers across the retired bridge, then remove a block — normal pathfinding uses valid terrain; no automatic designated-bridge repair resumes.

## Machine and Operatorton

- [ ] **MAC-01 P0** Form the exact twenty-four-component assembly in each cardinal orientation — one chassis, correct component consumption, and retained assembly-Tank fuel.
- [ ] **MAC-02 P1** Try incomplete/incorrect patterns or obstructed formation — original components/contents remain intact with a useful rejection.
- [ ] **MAC-03 P1** Board, start, stop, steer, reverse, and dismount — one authorized rider; edge-triggered engine control; no job resumes merely because the engine starts.
- [ ] **MAC-04 P0** Refuel near capacity with bottles, buckets, and Tanks — whole-bottle fit rules, actual bulk remainder, and exact current energy conversion without duplication.
- [ ] **MAC-05 P1** Drive full-width rises/descents, narrow steps, gaps, cliffs, and turns — safe footprint/swept-space checks without unsupported travel or cutting during turns.
- [ ] **MAC-06 P0** Approach the forty-eight-block home radius, unloaded ground, protection, or fluid — whole body/attachment stays within permitted loaded space.
- [ ] **MAC-07 P1** Cut vegetation/trees with Blade and stone with Bore — Blade refuses pickaxe blocks; Bore uses appropriate diamond-tier harvest and grants no Lumina.
- [ ] **MAC-08 P0** Bore gravel/sand columns, pause/reload during settling, and encounter bedrock — wait at least twenty ticks and clear the same face before advancing; never repeat paid cuts or break unbreakables.
- [ ] **MAC-09 P0** Cut containers including Shulker Boxes — normal contents/packed-container behavior, no silent deletion or duplicate loot.
- [ ] **MAC-10 P0** Fill the 108-slot cargo and attempt a cut producing multiple stacks — refuse an unfittable cut atomically; reverse/unloading remain available.
- [ ] **MAC-11 P1** Run valid/invalid Program instructions, waits, and DROPOFF — accurate line errors before work; recorded route returns to the start and subsequent instructions begin there.
- [ ] **MAC-12 P0** Pause, exhaust fuel, restart, manually relocate, and Resume a Program — retain cursor/waits and paid progress; require a valid saved pose rather than replaying completed actions.
- [ ] **MAC-13 P1** Clear one selected chunk with Blade — bounded coverage, no neighboring block harvest, and explicit blocked boundary-tree/turn behavior.
- [ ] **MAC-14 P0** Assign/release/reassign an Operatorton or lose its driver — physical boarding, exclusive assignment, safe pause, and exact unload-return-to-work behavior.
- [ ] **MAC-15 P0** Pack/reform and separately dismantle a parked empty-seat Machine — preserve cargo, Program, attachment, and fuel once; relocation clears obsolete physical route.
- [ ] **MAC-16 P1** Let a same-network Runner service an unattended full Machine — actual inventory transfer with normal reserved-supply exclusions.

## Utility Scooter

- [ ] **SCO-01 P1** Craft, place, dye, fuel, pack, and reload a Scooter — paint, assignment, identity, and actual fuel persist.
- [ ] **SCO-02 P1** Mount, use engine control, accelerate, brake, steer, and dismount — single rider, correct ignition lamp, and no unintended screen/fuel HUD.
- [ ] **SCO-03 P0** Check empty/partial/full gauge and fuel usage — consumption matches moving/idling state and stops appropriately; no refueling duplication.
- [ ] **SCO-04 P1** Coast on level ground, hit walls, and approach one-block rises/headroom limits — intended coasting, supported step-up, no jumping or phasing.
- [ ] **SCO-05 P1** Give an assigned worker an eligible long trip — deploy fueled scooter, park outside destination, walk final approach, and retrieve/stow physically.
- [ ] **SCO-06 P0** Fill worker cargo before retrieval or interrupt/reload a ride — leave an intact recoverable vehicle rather than delete/duplicate it; no automatic refueling from nowhere.
- [ ] **SCO-07 P1** Change rider speed commands/modules — fixed scooter speed remains unchanged; unauthorized or conflicting assignments fail.

## Worker modules

- [ ] **MOD-01 P1** Equip each of the four module types in either slot — correct effect; duplicate module types and invalid items rejected.
- [ ] **MOD-02 P0** Add/remove Health and Charge modules near maximum values — change capacity without granting free current health/charge; removal clamps correctly.
- [ ] **MOD-03 P0** Remove Inventory with mergeable stacks, then genuinely excessive cargo — repack without loss or refuse removal atomically.
- [ ] **MOD-04 P1** Compare Speed at command setting one and settings two through five — 1.5× at one, explicit command rate overrides at higher settings, never compounded twice.
- [ ] **MOD-05 P0** Pack, change profession, reload, and die with modules — effects/items persist or recover once through the appropriate lifecycle.

## Graves, independent mourning, and funeral queues

- [ ] **GRV-01 P0** Kill a worker on a worksite, above a container, and near a low ceiling — choose stable support plus two empty blocks; preserve support and all surrounding contents.
- [ ] **GRV-02 P0** Remove all safe placement spots, reload, then create one — preserve belongings in recovery until safe placement is possible; no duplicate chest or drops.
- [ ] **GRV-03 P0** Inspect recovery contents — real tools, cargo, modules, and allowed body-part recovery exactly once, including guaranteed torso recovery.
- [ ] **GRV-04 P1** Test all four chest/headstone orientations — chest-width centered stone headstone, matching broad face/latch, usable lid, and stone-equivalent mining behavior.
- [ ] **GRV-05 P1** Trigger a daytime death with mixed professions — eligible same-town survivors interrupt and visit while other towns remain independent.
- [ ] **GRV-06 P1** Crowd or block approaches and delay one visitor — reachable positions, no pushing, and independent five-hundred-tick silence beginning on each arrival.
- [ ] **GRV-07 P1** Finish mourning at command speed five — exactly the normal silence duration, bowed/closed-eye pose reset, and return to prior tasks without waiting for the group.
- [ ] **GRV-08 P0** Queue several deaths in one town — one active funeral; next waits for all eligible visits and the recording window; a separate town can proceed independently.
- [ ] **GRV-09 P0** Cause nighttime deaths, sleep to dawn, use `/time set 1000`, and restart — daylight releases pending visits without an old absolute timestamp blocking the queue.
- [ ] **GRV-10 P0** Remove a marker before morning, during travel, and during silence — cancel all associated visits immediately and release the queue; heads/eyes reset.
- [ ] **GRV-11 P1** Hear the first bow with staggered visitors and two clients — one positional forty-second bagpipe recording at original pitch, no restarts per visitor, natural final fade.
- [ ] **GRV-12 P0** Remove the marker after visitors finish or during the fade — stop only that grave's sound on every client; another town's recording continues.
- [ ] **GRV-13 P0** Reload mid-funeral or unload/deplete an eligible worker — retain appointment/queue state; already-started audio does not replay as a new full recording.

## Lumina lights, Campfire, and Ashwisp

- [ ] **MAG-01 P2** Craft/place Lamp, standing/hanging Lantern, and Campfire — correct recipes, models, particles, and level-fifteen ordinary light without continuous light fuel.
- [ ] **MAG-02 P0** Fuel Campfire in fifty-point increments to two hundred, then break/re-place — consume only a fully fitting shard and retain reserve once.
- [ ] **MAG-03 P1** Heal near one/multiple Campfires after damage, behind a wall, or with empty/extinguished fire — five-block/visibility/safe-rest rules, shared cooldown, and four points per actual HP.
- [ ] **MAG-04 P1** Cook/ignite/extinguish the Campfire with no magical reserve — ordinary campfire functions remain independent of healing fuel.
- [ ] **MAG-05 P1** Encounter/spawn an Ashwisp near Nether lava — telegraphed attack, range/cooldown, hostile recognition, Ember drop, and no terrain destruction or fires.

## Commands and optional maps

- [ ] **CMD-01 P1** Use every current `/automatons kit` choice, including Guard Tower — autocomplete and exact live schematic bill plus Totem/construction chest; no operating supplies invented.
- [ ] **CMD-02 P0** Give kits with a full Survival/Creative inventory — valid stack sizes and preserved owned overflow drops.
- [ ] **CMD-03 P0** Use `/automatons setquarryspeed`, its `quarryspeed` alias, `setlumberspeed`, and `setminingspeed` with one through five from elsewhere or console — all dimensions/future workers covered without aiming or line of sight.
- [ ] **CMD-04 P1** Use `/automatons setspeed <name> <1-5>` with spaced/accented/duplicate names — smart loaded-worker suggestions, unambiguous selection, correct profession-wide versus named override order.
- [ ] **CMD-05 P0** Restart with speed settings and measure walking plus representative work — persisted 1×/2×/4×/8×/16× rates and conserved work costs; safety waits, furnaces, growth, and vehicles are not multiplied.
- [ ] **CMD-06 P0** Use `/automatons tp <name>` for each profession — loaded target and safe indoor space required; preserve identity/inventory/charge/links; guard uses protection Totem.
- [ ] **CMD-07 P1** Try invalid names, values, permissions, missing buildings, and blocked destinations — clear rejection with no partial mutation.
- [ ] **CMD-08 P0** On a disposable world only, start/status/cancel/resume/repeat ore regeneration — process existing generated chunks incrementally; preserve per-chunk progress and require explicit resume after reload.
- [ ] **CMD-09 P0** Regenerate around protected/placed/container/infrastructure cells and region edges — skip forbidden changes, avoid new terrain generation, and release temporary loading tickets.
- [ ] **MAP-01 P1** Enable JourneyMap markers/outlines — owner/dimension filtering, current worker/building state, and labeled last-known unloaded data.
- [ ] **MAP-02 P2** Toggle Automaton labels and Ore Regen coverage independently — persist preferences; ordinary world nameplates remain independent and unfinished/skipped chunks are not shown as complete.
- [ ] **MAP-03 P1** Find a worker, pack/remove it, close the map, and change world — temporary highlighting expires correctly, stale markers disappear, and resources clean up.

## Screens, handbook, and advancements

- [ ] **UI-01 P2** Open every worker/site screen at small windows and multiple GUI scales — readable previews, slots, controls, tooltips, and no overlapping Requests/project text.
- [ ] **UI-02 P1** Exercise Overview/Workers/Settings, rename, Change Home, assignment, and Find — correct server state, full rosters, ownership checks, and thirty-second highlight.
- [ ] **UI-03 P1** Open Build List, Ingredients, Requests, and Details — current quantities/coordinates/dimension/reasons; independent scrolling and working missing-only filters.
- [ ] **UI-04 P2** Use keyboard navigation, inventory key, Escape, disabled controls, and reverse cycling — intended close/input behavior and one click sound per accepted action.
- [ ] **UI-05 P2** Show/hide ranges across terrain and rotations — no physical blocks, correct bounds, bounded refresh, persistence after closing the dialog, and cleanup on removal/logout.
- [ ] **UI-06 P1** Open every handbook page, live recipe, item link, profession model, and structure preview — current text and bills, no missing assets/links, and edits reload via F3+T.
- [ ] **UI-07 P1** Earn all twenty visible advancements through their actual triggers — proper owner attribution, persisted milestones, offline replay, and twelve distinct profession requirements for Many Hands.
- [ ] **UI-08 P0** Repeat advancement triggers and reconnect — no duplicate gameplay rewards/unlocks; these advancements provide no items or XP.

## Cross-system persistence, multiplayer, and performance

- [ ] **SYS-01 P0** Save/restart during each material-consuming action: mine, place, craft, drink, refill, repair, and harvest — no duplicated commitment or lost paid state.
- [ ] **SYS-02 P0** Interrupt work by recall, manual pause, night, danger, mourning, packing, death, and reassignment — priority changes release only the appropriate claims and preserve recoverable work/items.
- [ ] **SYS-03 P0** Run two owners' neighboring towns — no foreign inventory use, unauthorized edits, worker assignment, funeral membership, or private map data leakage.
- [ ] **SYS-04 P0** Have two clients concurrently use assembly, inventory, editor, request deletion, and vehicle controls — authoritative atomic changes with matching observer state.
- [ ] **SYS-05 P1** Unload active and idle worksites without a Loader, then return — no force-loaded ordinary work, false destruction, missing claims, or unloaded-time resource generation.
- [ ] **SYS-06 P0** Run a busy settlement for thirty to sixty minutes with multiple professions and vehicles — no growing path-search storm, repeated exception spam, explosive sounds/entities, or steadily growing memory usage.
- [ ] **SYS-07 P0** Run a deep quarry stress test at speed five, including gravel, caves, restocking, elevator calls, and bedrock completion — stable progress and accounting; repeat failures at normal speed to isolate timing sensitivity.
- [ ] **SYS-08 P1** Compare idle versus working town profiles, loading boundaries, and absent destinations — bounded scans/pathfinding/retries and no per-worker full-world searches.
- [ ] **SYS-09 P1** Change supported configuration values and restart — valid custom values persist, capacity changes conserve existing items, and invalid ranges are handled without corruption.
- [ ] **SYS-10 P0** Check the documented legacy fixtures: inert upgrades, partial infusion credit, names/wardrobes, energy units, old warehouses, pending funerals, and completed bridges — each supported conversion/reconciliation happens once.
- [ ] **SYS-11 P0** Reopen current worlds repeatedly — the special 0.17.0 quarry-upgrade scan does not newly teleport workers, rebill gates, or rewrite player structures.

## Automated verification follow-up

This checklist does not replace Forge GameTests or certify the full suite. The release history contains focused passing suites alongside unresolved broader-suite failures. Preserve the distinction when recording results.

- [ ] **AUTO-01 P0** Run the current full Forge regression suite in a disposable world and retain every failure, including timeouts; a passing feature subset is not a full-suite pass.
- [ ] **AUTO-02 P1** Reconcile the twenty-one scenarios documented in [0.17.8 legacy comparison](0.17.8-LEGACY-TESTS.md) against the current requirements. Separate obsolete assertions, broken fixtures, and actual behavior failures; do not waive failures merely because they predate this build.
- [ ] **AUTO-03 P1** Run resource/model/handbook and installer validation, plus source-to-JAR asset agreement — published artifacts match the tested source and guide.
- [ ] **AUTO-04 P1** Keep actual path traversal tests alongside inventory/state fixtures — direct placement of a worker at a destination does not establish that it can navigate there.
- [ ] **AUTO-05 P1** Retain a reproducible saved-state fixture for each confirmed report, especially bridge return, added warehouse tier, shaft gravel crash, obsolete elevator stop, and funeral clock reset.

The legacy comparison specifically includes builder late/partial supplies, interior-container preservation, builder/courier reservations, field replant reserves, exact material bills, idle/distant builder navigation, infusion throughput/partial credit, range boundaries, quarry tool replacement/recall, spare-tool handling, and obsolete construction-wait locations. Use the current requirements above when diagnosing them.

## Reference index

- [Current project overview](../README.md), [Changelog from 0.1.0](CHANGELOG.md), and [early redesign history](HISTORY-SINCE-REDESIGN.md).
- [Release verification and its limits](VERIFICATION.md), [legacy comparison](0.17.8-LEGACY-TESTS.md), [current balance](BALANCE.md), [Luminall](LUMINALL.md), and [Machine](MACHINE.md).
- [Current editable handbook](../resourcepacks/Automatons-Guide/assets/automatons/guides/automatons/handbook/index.md), including all profession, magic, worksite, vehicle, and network pages.
- [0.12.0 integration](0.12.0-INTEGRATION.md), [0.13.9 bottle/slot rules](0.13.9-ORE-AND-PEDESTAL.md), [0.13.10 bottle pickup](0.13.10-BOTTLE-PICKUP.md), [0.14.0 town features](0.14.0-TOWN-EXPANSION.md), and [0.14.13 worker fixes](0.14.13-WORKER-FIXES.md).
- [0.15.0 tower/crafting](0.15.0-GUARD-NETWORK.md), [0.16.0 designer](0.16.0-CHARACTER-DESIGNER.md), [0.16.1 designer revisions](0.16.1-DESIGNER-REVISION.md), and [0.16.2 coordination/elevator](0.16.2-WORKER-COORDINATION.md).
- [0.17.0 units/networks](0.17.0-LUMINA-NETWORKS.md), [0.17.3 guard/quarry](0.17.3-GUARD-QUARRY.md), [0.17.8 commands](0.17.8-WORKER-COMMANDS.md), and [0.17.9 lining](0.17.9-QUARRY-LINING.md).
- [0.18.0 infrastructure](0.18.0-TOWN-INFRASTRUCTURE.md), [0.18.1 graves](0.18.1-GRAVES-AND-MOURNING.md), [0.18.2 crash/repairs](0.18.2-QUARRY-AND-REPAIRS.md), and [0.18.3 funeral queues](0.18.3-GRAVES-AND-MOURNING.md).
- [0.18.4 settlement fixes](0.18.4-SETTLEMENT-FIXES.md), [0.18.5 worker recovery](0.18.5-WORKER-RECOVERY.md), [0.18.6 funeral clock](0.18.6-FUNERAL-CLOCK.md), and [0.18.7 bridge/storage](0.18.7-BRIDGE-AND-STORAGE.md).

When older documentation conflicts with an explicit later change, this checklist uses the later behavior. In particular, the older mining guide's void acknowledgement and the older Machine guide's partial-bottle wording are not the current expected behavior.
