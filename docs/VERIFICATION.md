# Release verification - 0.21.16

The reobfuscated JAR has SHA-256 `394FE9FEC6A350B2A2EC20960D0FF2ACDEE329E6EF5C0264CAD1502C613B0167`. It contains all 60 handbook pages and matches all 516 authored resources. A Forge 47.4.10 dedicated server started with this JAR and GuideME 20.1.15, accepted a player-list command and shut down cleanly.

- `gradlew.bat --offline -Dnet.minecraftforge.gradle.check.certs=false -PgameTestNamespaces=automatons_village,automatons_hunting,automatons_housing build runGameTestServer` passed all 12 tests. Coverage includes shared wildlife deadlines, population limits, spawn vetoes, both resident positions in all eight house designs and four rotations, indoor charging and slot permissions, crafting batches, tool harvest limits and chooser layout.
- The broader run including `automatons_machine` passed 42 of 46 tests. The same four fuel-conversion assertions also failed in the archived 0.18.10 baseline. They are `hand_refueling_drains_partial_bottles_and_carried_tanks`, `partial_refueling_preserves_overflow_and_fraction_on_reload`, `drinking_partial_bottles_empties_creative_vessels_and_conserves_energy` and `drain_conserves_lumina_and_stops_when_full_or_incompatible`.
- `python tools/validate_handbook.py`, `python tools/validate_assets.py`, `python tools/validate_machine.py` and `python tools/verify_machine_package.py` passed. A bare Machine required 63 iron ingots, 16 copper ingots and 21 planks. With a Blade and a Bore it required 72 iron, 21 copper and 25 planks.
- `tools/test_embedded_install.ps1` installed the release twice in a disposable instance and verified the previous JAR backup, locally edited handbook and resource-pack selections.
- In the packaged client, standing and hanging lanterns were compared on the same stone surfaces. The violet tint disappeared when the Lumina Lanterns were removed. The five tools retained their alpha masks and grip pixels across resource reload. All 16 buildings fitted the chooser at GUI scales 2 and 3.

A clean packaged client with GuideME as the only dependency opened the embedded handbook, found Recharger as the first search result, and reopened the handbook after resource reload. Rackworks Tester's installed JAR hash matches the release. Its older external handbook remains enabled in the player's options and can override bundled pages.

# Release verification - 0.21.15

All 18 Forge GameTests in the update suite passed. Player harvests paid half the previous orb value across all eight plant categories. Collector tests covered low-yield plants, a crowded garden at the production cap, shared sources, full tanks and fractional output after breaking and restoring a Collector.

The handbook validator passed all 59 pages and the JAR matched all 482 authored resources. JAR SHA-256 is `ADBCDD2047B577741BFAA72D49F9A39672889BB96382DA58B37233678E50DAAD`.

# Release verification - 0.21.14

All 12 settlement GameTests passed. The same random seed produced a greeting for a player and a miss for a passing Automaton, exercising the 50% and 25% chances. The tests also verified one roll per encounter, a delayed return wave from another Automaton and the shared player greeting cooldown.

The handbook validator passed all 59 pages and the JAR matched all 482 authored resources. JAR SHA-256 is `994B34514DF5B2E282DE4B3837C8B134CD68BCD460E5569384DB4E5A52500D72`.

# Release verification - 0.21.13

All 49 Forge GameTests in the elevator, shelter, hostile targeting and Guard Tower suites passed. The elevator test recorded one opening sound at the lower dock, silence during a blocked departure, and one closing sound at the double gates when the lift started moving.

A Creeper pursuing another mob triggered a Builder's retreat before the Builder took damage. A second worker behind a solid wall received no alert. The Builder reached shelter and resumed its routine after the danger cleared. A healthy, armed Guardian entered its Guard Tower and returned outside after the Creeper was gone.

The handbook validator passed all 59 pages. The release JAR matched all 482 authored resources. The JAR and handbook were installed in Rackworks Tester. JAR SHA-256 is `7FE99E8C7FA8C25DEA79B90E58551A91B21D57F51784010F5095CC4CFF6586C2`.

# Release verification - 0.21.12

All three crafting recipe GameTests passed. The crafting table produced one Automaton Arm or Leg from the center column and two from the outer columns. The arm worked in both vertical positions. A single outer column and grids containing an extra ingredient were rejected. Both single recipes use the same ingredient tags and iron-ingot unlock as the paired recipes.

The handbook validator passed all 59 pages, including the two new recipe displays. The release JAR matched all 482 authored resources. JAR SHA-256 is `327FE4AFE3B7180D4A055F0E1569C10A7D68A0BEF9E412CA4B4110E332533E09`.

# Release verification - 0.21.11

All 42 Builder coordination GameTests passed. Three cover dirt foundations. A Builder working on a saved, unfinished Quarry collected five dirt from the shared chest, filled two gaps, and resumed with the correct balance after a save and reload. The cobblestone rim, elevator shaft, ground outside the footprint, water, and a cavity below intact ground all kept their original blocks. A completed Quarry with an excavated floor acquired no foundation work. A newly placed House kept its original survey after reload and credited dirt supplied by the player.

The handbook validator passed all 59 pages. The JAR matched all 478 authored resources. The 0.21.11 JAR and updated handbook were installed in Rackworks Tester. JAR SHA-256 is `E56B4EB2A85DFD291ABBBADC7F9C13458DFA9097696C6755954521BC59498AB2`.

# Release verification - 0.21.10

All 12 settlement GameTests passed. Four cover Pedestal Hall paths. The rotated landings matched both door leaves at each entrance in all four orientations. A Landscaper paved all four doorstep blocks during the initial village survey and build. A village with a completed front road kept that road while the Landscaper paved the rear branch. Both branches survived a save and reload. A newly added Hall connected its front doorway while the rear was blocked, then acquired its second branch after the obstruction was removed.

The landscaping suite passed 17 of 20 tests. The three previously documented failures covered the Guard burst energy reserve, same-tick Wizard infusion charges, and the Wizard refill cycle at a workshop ladder. All path tests passed.

The handbook validator passed all 59 pages. The release JAR matched all 478 authored resources.

# Release verification - 0.21.9

All eight settlement GameTests passed. Two cover greetings. Passing workers exchanged one wave and a delayed reply while staying on their route. A missed greeting had one chance per encounter. A second worker could greet the same player after 90 seconds, and the shared cooldown prevented it before 45 seconds. The handbook passed validation across all 59 pages, and all 478 packaged resources matched their sources.

# Release verification - 0.21.8

The settlement, dispatch and worksites GameTests passed 50 of 71 tests. All 21 failing tests also failed in a separate run of the same suites on 0.21.7 (49 of 70 passed). The Hall copper, paired-door, and workshop project-list checks passed, including paused and unloaded projects and exclusion of completed or foreign projects.

An isolated Rackworks Tester client opened **Settings → Build Lists** at a Builder’s Workshop, listed two houses by location, and opened a house’s material table. At a pair of cherry doors, the client received one positional cherry-door sound for each player open, player close, worker open and worker close. A second worker open call while the pair was already open produced no additional sound.

Comparing the two decoded Sponge schematics found exactly 20 material substitutions at the same coordinates. The four solid blocks and sixteen stairs became unwaxed Cut Copper with the same stair properties. The handbook validator checked all 59 pages and their previews. All 478 packaged resources matched their sources.

# Release verification - 0.21.7

All 49 Builder coordination and settlement map GameTests passed. A Builder carrying planks kept the missing-material status for two different shortages across repeated checks and a save and reload. Once new stock arrived, the Builder collected materials from two chests. A separate test redirected a solo Builder, checked the seven planks left in the original project's chest, restored the preferred project from saved data and verified automatic assignment after completion.

In an isolated Rackworks Tester client, the Builder's project selector was disabled with no available work. With two houses listed, selecting the second house by coordinates assigned the Builder to that house. The JourneyMap client check verified that showing the perimeter registered a yellow outline for both fullscreen and minimap views at the four outer chunk edges and that hiding it removed the outline. Clearing the mapping session also removed it.

The handbook validator passed all 59 pages. All 478 packaged resources matched their sources.

# Release verification - 0.21.6

All 36 placement and repair GameTests passed. The repair tests checked that a completed workshop retains the same footprint after loading an older save and finishing a repair. The handbook validator checked 59 pages. All 478 packaged resources matched their sources.

In an isolated Rackworks Tester instance, selecting a Totem showed the Pedestal perimeter and yellow footprints for a finished house and an unfinished house. Switching to an empty slot hid all three outlines. Placing a Totem from a retained stack hid them until the player selected the stack again.

# Release verification - 0.21.5

All 19 command and settlement map GameTests passed. A separate server loaded a copy of the old ore records, reloaded its data packs and saved the world. The regeneration command was absent after reload, and the saved ore records were unchanged. Twelve newly generated Overworld chunks contained 259 Lumite Ore and 469 Deepslate Lumite Ore blocks.

In an isolated Rackworks Tester instance, JourneyMap displayed the settlement markers, toggled worker labels and located a worker. The handbook validator passed, and all 478 packaged resources matched their sources.

# Release verification - 0.21.4

In an isolated Rackworks Tester instance, a player charged a shard, moved six blocks away and returned. The client reported the player, the supplying Collector and then the returning player as the source for the same shard. The screenshot taken outside donation range shows the particles between the Collector and the shard.

All 14 Forge update GameTests passed. Tests checked source synchronization for four corners sharing player, Wizard and Collector payments, and the origin of a Tank's fractional payment after a save and reload. The handbook validator passed and all 478 packaged resources matched their sources.

# Release verification - 0.21.3

The packaged mod rendered raw, half-charged, three-quarter-charged and full shards together in an isolated Rackworks Tester instance. The late-stage shards retained their purple texture. The client checked all 151 charge values at every combination of block and sky light, including monotonic brightness, valid packed light coordinates and full brightness at completion.

All 14 Forge update GameTests passed, including tests for existing partial shards, fluid-powered completion and mixed donors. The pedestal model validator found zero coplanar overlaps. All 478 packaged resources matched their sources. The handbook validator checked 59 pages, 43 recipes and 17 preview structures.

# Release verification - 0.21.2

All seven settlement Forge GameTests passed. The greeting checks covered a moving worker meeting a Guardian, the eight-tick reply delay, gaze direction, stationary neighbors, obstructed sight, one roll per encounter, a nearby player, and the shared player cooldown. The worker retained its movement and canceled its gesture on shutdown. The packaged character meshes were also rendered offline to review the raised arm and its return to the walking pose.

The asset and character validators passed. All 478 packaged resources matched their sources. The handbook validator checked 59 pages, 43 recipes and 17 preview structures. A live multiplayer visual check was outside this run.

# Release verification - 0.21.1

The Forge compatibility check read copied records from two Rackworks Tester villages. It exercised 36 saved workers, 41 ledger entries, three Guardians, four house assignments and four active deliveries. It checked worker identity, profession, name, charge, appearance, home links and stored inventory. The fixture has Minecraft and Automatons registries. Items provided by other mods were outside its comparison.

Placement checks exercised the 17 × 17 whole-chunk territory, negative coordinates, touching and overlapping settlements, explicit Totem links, and Loader ticket reconciliation. The hall import matched the supplied Sponge file byte for byte and all 505 authored solid block states. Preview and material checks covered the four orientations, cancellation, obstruction, four doors, and the four pots and their flowers.

All 29 placement tests passed in a fresh Forge world. The first Builder completed its workshop, built the hall with the staged survival materials, and continued after the construction journal was serialized and reloaded. The test checked every template cell, the original live Pedestal, the registered worker and the stored item. This fixture moves the Builder to its working position. It does not exercise travel from a player-operated client.

All 47 settlement, supply routing and path regression tests in the worksite run passed. Asset validation checked 335 JSON files and 63 texture dimensions. The handbook validator checked all 59 pages, 43 recipes and 17 preview structures.

Forge exercised paired front and rear hall doors with two server-side player identities. Character checks covered the five retained eye styles and the three retired save values, original appearances, packed items and pending workers. Wizard tests covered carried and chest supplies, flower priority, normal grass growth constrained to permitted bed cells, and returning to flower planting after delivery.

All 31 settlement, designer and path tests passed together. A Landscaper built a complete post using two fences and a torch from cargo. The path checks exercised bends, overlapping routes, interrupted posts, rail and post shortages, and Runner extraction through shack chest aliases. All 14 command and ore-sweep tests passed in their own world, including the unloaded-chunk regression that timed out in a combined run.

The Gradle release build passed. All 478 packaged resources matched the source. Rackworks Tester has the release JAR with SHA-256 `4B9F80D449DBBE803EDF6527C4928EBC027D929874C918D690F33CB70D4BB153` and all 84 matching handbook files. The resource pack is enabled.

The client ghost, paired-door animation on two live clients, third-party claim mods, and a full process restart in the middle of a build were outside the automated checks.

# Release verification - 0.21.0

All 24 bridge and Runner navigation GameTests passed in a fresh Forge world. The bridge checks covered three widths, all four orientations, diagonal spans, uneven banks, material counts and physical construction. They checked that a torch sits on top of each outside post at both entrances and every sixth row. Completed bridges and saved construction plans retain their recorded geometry.

All 28 network order and testing-command GameTests passed in a separate fresh world. A Runner with an initial reservation for three logs collected the seven logs still needed for its Crafterton’s assigned doors and crafting tables. An unassigned order and another worker’s order added nothing to that Crafterton’s total. The furnace tests completed pickaxe orders with zero, one and three ingots already available, including a reload during production.

The 79-test village run passed. Earlier settlement checks still reported three failures previously documented for 0.20.14, covering the Guard emergency energy reserve, Wizard infusion charges and the Wizard’s combined service cycle.

The handbook passed validation on all 58 pages. All 476 packaged assets, data files and structures matched the source, including the 16×16 wrench texture. The installed JAR in Rackworks Tester matches the release SHA-256 `28BC962B26285A781388AF213396DDD3CCFE9E2A5A73A7405B70937FD5CF6DA4`. All 82 installed handbook files matched the source and the resource pack was enabled.

# Release verification - 0.20.16

A solo Builder collected 99 planks, an item frame and its stone pickaxe in one visit. A helper joining mid-build split the planks 50/49, and one Builder kept the frame and pickaxe together. The helper resumed with its own load after a save and reload. A Builder with one cargo slot took 64 planks and returned for the remaining 35. Two Builders with one slot each carried a mixed kit in one visit apiece. Unrelated diamonds stayed in the chest.

All 38 coordination GameTests and all 19 bridge and repair GameTests passed in fresh Forge worlds. They include solo and shared workshop construction, full chest recovery, and a bridge waiting for a stair delivery. The handbook validator checked 58 pages. Asset validation passed and all 476 packaged resources matched the source. The release JAR SHA-256 is `3E8BD9EBB10146CC99CC7B455781C92ACF551FC2C3C9718CC0AA351D226172B6`.

# Release verification - 0.20.15

Forge verified that a replacement Quarryton could reach a flooded shaft from the surface, seal the inlet with one Cobblestone and leave the external water source intact. In a separate dry cave, a Quarryton used sixteen Dirt blocks to close a two-block-high opening around the back and sides of the shaft. The restored wall blocked a zombie-sized body and left the deck and pit entrance clear. The extension test checked the wall and floor before the next stop opened.

All 35 quarry lining and dock GameTests and all 26 elevator, rider safety and recovery GameTests passed in fresh test worlds. A prior run in a reused world timed out on the two-rider dismount. Its saved entities showed six workers occupying the lower landing. The handbook validator checked 58 pages, and the release JAR matched all 476 authored assets, data and structures. The JAR SHA-256 is `8456ADC6018C93C5710111D8C7FC774B059E7D9088FD03DC484522B03438DF35`.

# Release verification - 0.20.14

Forge verified that the Lumina Campfire, Lantern, Lamp, Ember, Ashwisp and spawn egg are absent from the active registries. The Guard burst and mourning sounds still register. The release JAR contains the original implementation classes. Inspection found no retired models, recipes, loot tables, spawn modifiers or other references in its packaged assets and data. All 476 active resources matched the source, and the handbook validator passed all 58 pages. The JAR SHA-256 is `D83DBE2314741AC82E42CCE9D2589C4160CF307DE2ED65D7EE341AC9311C6247`.

The settlement run passed 34 of 37 tests, including the new registry check. The Guard emergency reserve check and two Wizard checks failed at the same assertions as in 0.20.13. Four tests specific to the paused content are retained with their GameTest annotations commented out.

A disposable copy of the 0.20.13 Forge test world loaded and saved under 0.20.14. Forge reported ten missing registry entries, all belonging to the disabled features, and skipped an old campfire block entity. Continuing an upgrade can remove these entries from a save. In that world, 12 of 13 Pedestal tests passed. The shift-click arm-slot test failed.

# Release verification - 0.20.13

The Forge settlement, paths, stairs and repairs run passed 35 of 40 tests. All Landscaper cases passed. The five guard, campfire and Wizard failures matched the 0.20.12 run.

Two Landscapers shared a single ten-row road and used exactly 20 points of shovel durability between them. A third hire left the finished plan intact through the next network check. The network test also checked that the first assignee retained the initial survey when a second worker ticked first, that two workers claimed separate saved branches, and that adding a fourth building preserved both original roads. The single-worker paving benchmark took 114 ticks.

An idle worker walked to a wild poppy nine blocks away and planted it on a completed road border. Player-planted flowers and existing decorations survived, and disabling Flowers prevented the trip. A full inventory left both halves of a rose bush intact. Making room allowed one harvest with one item and no loose drops.

All 61 handbook pages passed validation. The JAR matched all 507 authored resources. Its SHA-256 is `6E4371FC5FA4B902E8B02D20F2E169568384BBEF68352A1F0874097AB592D702`.

# Release verification - 0.20.12

The combined settlement, path, stair and repair Forge run passed 32 of 37 tests. All path-planning, construction and repair cases passed. The five guard, campfire and wizard failures also occurred in the 0.20.11 settlement run.

Three completed buildings produced two connected routes before the first paving job could be claimed. A fourth building received one branch to an existing route. The two original routes kept their saved rows and completion state. Regression cases covered draft plans across reloads, a missing legacy entrance, an omitted root entrance, an obstruction cleared after saving, and failed surveys waiting for relevant terrain or network changes. A Lumberton could claim an advance tree request. An idle Landscaper used one supplied flower on a finished path border, passing over a leaf stack and an old planting target away from the road. The 20-block paving benchmark finished in 114 ticks.

The JAR matched all 507 authored resources and all 61 handbook pages passed validation. The release JAR SHA-256 is `5AA4BCABD0BA5707847AEA46E24731A82A7CAD5B97A4EA43A2588E261EFC435C`.

# Release verification - 0.20.11

All 31 housing and placement Forge GameTests passed. Each of the eight house designs and five revised worksites has its Totem embedded in the rear wall in all four orientations. The tests checked preview and construction agreement, reloaded both unfinished and finished version 14 projects, built two houses, and exercised resident access. Comparing the old and new structures confirmed that house doors and rest spaces retained their positions relative to the house, and that the five worksite previews and native structures preserved their other blocks and displays.

All 16 focused paving and infrastructure GameTests passed. A Landscaper with an iron shovel paved the same ten two-block-wide grass rows in 114 ticks, down from 413 before the change, using 20 shovel durability. The three-building planning test started the first connection after surveying two entrances. In the wider settlement suite, 16 of 21 tests passed. The five guard, campfire and wizard failures matched the previous run.

All 61 handbook pages passed validation. The release JAR matched all 507 authored resources. Its SHA-256 is `C9E0996653BEDF966DC45652DD0B6BFADA8E8B766163240B5FEA4ABC70DAE4C2`.

# Release verification - 0.20.10

All 32 quarry lining, boundary, cargo and dock Forge GameTests passed. The new cave case timed out with the old pathfinder. With the fix, a Quarryton approached a corner opening from the uncut ledge two blocks above the missing floor, placed one carried cobblestone and then excavated and floored the next cell. The test checked that the worker stayed out of the cave and that the open space and water below the patch survived.

All 61 handbook pages passed validation. The JAR matched all 494 authored resources. Its SHA-256 is `4E51B9E4DACE388B93A546D36993447342852DF0FE0BA9B165ED973F8EE6B545`.

# Release verification - 0.20.9

All 15 focused stairs and infrastructure Forge GameTests passed. A Landscaper reproduced Tiago's saved stance at the 15/16 height of a Dirt Path and finished paving both lanes. The planner rejected an inline pair of downhill stairs and found a route with the two treads side by side. A saved-route repair recovered one obsolete tread, used one dirt, and preserved a player-placed stair. An occupied stair cell triggered replanning without consuming supplies.

The settlement suite passed 16 of 21 tests, including paving after a material delivery, planting shrubs, path detours, bridges, and entrance corridors. The five guard, campfire and wizard failures matched the 0.20.8 run.

The JAR matched all 494 authored resources. All 61 handbook pages passed validation. The release JAR SHA-256 is `3F1D6B80D41BD7EF31B27CE4BA713DA77E5AB619E0EC687644F3CDE96695A31C`.

# Release verification - 0.20.8

All six forestry Forge GameTests passed. A Lumberton climbed with borrowed birch logs, reloaded mid-climb, harvested three oak logs from the same pillar and recovered all 32 birch logs. A marked player-placed spruce log stayed in place. A second worker processed two reachable sections of fallen timber before descending for the remaining section lower down.

All three new Landscaper tests passed. They covered choosing a different approach to a junction, finding an exit on another side of a worksite, and replacing an accepted route around a brick wall while preserving its endpoints and the wall. The settlement suite passed 16 of 21 tests. The same five guard, campfire and wizard tests failed in an isolated run of the 0.20.7 source at `6f2f912`, where 13 of 18 passed.

The release JAR matched all 494 authored resources and the handbook validator passed all 61 pages. The JAR SHA-256 is `94B4E6DCDD1D8666E6591D050E52F7CC5DD704E3806A7AC7DD3472C9298E44BB`. Rackworks Tester was running when the installer checked.

# Release verification - 0.20.7

Both Hunter Forge GameTests passed. A Hunter rejected a nearby bee, cod, salmon, tropical fish and pufferfish. An adult cow remained eligible at 96 blocks and fell outside the hunting range at 97. Restoring saved bee and cod hunts released their claims and lowered the bow. On its next search, the Hunter passed over the nearer bee and cod and aimed at the cow.

All 61 handbook pages passed validation. The JAR matched all 494 authored resources. The Rackworks Tester installer backed up 0.20.6 and installed the updated handbook and 0.20.7 JAR. Its SHA-256 is `460365B92B4B49B47E3E58CA2FA33AB0139036AAAF014D7E1B17368E699BC5D2`.

# Release verification - 0.20.6

All 79 focused Forge GameTests passed. Hunter tests covered bees and all four vanilla fish at the 96-block range boundary. A bow-equipped Hunter claimed a cod in water and aimed from dry ground.

Quarry regression tests kept an external water source flowing against the elevator shaft and against a saved plug at the nearest pit corner. In both cases the worker sealed the inlet and the reopened cell stayed dry for 40 additional game ticks. The workshop test crafted four sticks, saved and reloaded the Crafterton and its double chest, and dispatched a Runner for an axe. It collected the axe and four sticks, leaving the player's 24 sticks and 64 coal in the workshop.

The release JAR contains the intended multiplication sign, arrow and separator in Network Requests. All 61 handbook pages passed validation, and the JAR matched all 494 authored resources. The Rackworks Tester installer backed up 0.20.5 and installed the handbook and the 0.20.6 JAR. Its SHA-256 is `51208F2449A55C5FCF9DBF114F2A1780753146EF809B2D84FFD032DDC8E75673`.

A broader 111-test run reported 13 failures. All 13 test names also failed in the archived 0.19.4 housing baseline. They cover Builder supplies, shared storage reports, bulk hauling, guard routes, shelter, landscaping and fountain construction.

# Release verification - 0.20.5

All 23 courier and maintenance Forge GameTests passed. A finished house generated no bottle order before or after a worker became a resident. The resident's Lumber Yard still requested its reserve. After loading a saved network containing an older house order, the next refresh removed both the order and the demand while the house chunk stayed unloaded.

All 61 handbook pages passed validation, and the JAR matched all 493 authored resources. The installer backed up 0.20.4 and installed the verified 0.20.5 JAR and updated handbook in Rackworks Tester.

# Release verification - 0.20.4

A disposable Rackworks client opened the Totem menu for each of the 16 building types during construction and again after completion. It checked that Build List disappeared in the open menu and that Show Range appeared only at the Farm, Lumber Yard, Mine and Quarry. Completing a House while its material list was open also closed the list. The House overview showed the design and resident count and had no Workers, Settings or Pause Work buttons.

The client renamed a finished House to **Bilal's House** through the menu. Its door icon and new title appeared together. The server regression checked the default House title, the building name after a save and reload, the unchanged Totem block name, edit ownership and rejection of a stale menu action.

The broader Forge expansion suite passed 36 of 44 tests. In a fresh world, the archived 0.20.3 source reproduced all eight failures with the same messages. They concern healing, energy, quarry fluid supplies, courier delivery, crafting and a mage route. The older version also failed a hostile-targeting test that passed on 0.20.4.

All 61 handbook pages passed validation. The packaged JAR matched all 493 authored resources. The project installer backed up the previous release, installed the handbook and verified the 0.20.4 JAR in Rackworks Tester.

# Release verification - 0.20.3

All 75 required Forge GameTests passed in the combined quarry, elevator, forestry, scooter and kit run. At night, a resident with a daytime path error walked from ground below the upper landing, outside a rotated quarry, into its assigned Oak Gable and began resting. The quarry stayed paused. The elevator tests also exercised underground returns and calls from both docks.

Quarry tests covered water beneath a solid cut, exposed fluid along the wall, lava, Luminall, waterlogged blocks and saved boundary warnings. The quarry kit supplied one item frame and one stone pickaxe. The frame sits above the pit-side door in all four building rotations. A Lumberton fetched logs to climb to an elevated harvest, then recovered its supports after a save and reload. A scooter rider completed a course with alternating obstacles without hitting the walls.

A disposable Rackworks client checked the yellow perimeter over still water, flowing water, lava and stepped terrain. It also checked the Creative Luminall Tank's filled inventory model. Release validation matched 493 packaged resources, checked 346 JSON assets and 69 texture dimensions, and verified all 61 handbook pages.

# Release verification - 0.20.2

All 12 quarry elevator Forge GameTests passed. In a rotated quarry, a player called the platform from the second row at the lower dock and then at the upper dock. The test checked all four call positions at each entrance, the third row, the side boundary and positions one block above and below. It also checked that the call prompt cleared when the platform arrived and that the saved surface call identified the correct dock. The two 2×2 footprints were checked against the schematic in all four rotations.

The packaged JAR matched all 493 authored resources. The handbook validator passed all 61 pages.

# Release verification - 0.20.1

The Pedestal network suite passed all 14 Forge GameTests. The building choosers use the same display order and send the original saved building IDs when a player selects a button.

The Builder's Workshop runtime blueprint differs from 0.20.0 at two local positions, (0, 1, 4) and (8, 1, 4). Both window sills are air. The exported Sponge schematic decodes to the same 567 cells, Totem anchor and Hammer frame as the in-game plan. Its 103 oak roof slabs match the in-game roof. The permanent material bill totals 255 items. The operator kit adds one temporary chest and one Totem. The kit test checked the items actually granted. The handbook scene, handbook material table and construction-material CSV were also verified.

The command and ore suite passed 12 of 13 tests in two fresh worlds. All construction-kit checks passed both times. The ore sweep test found a neighboring chunk where it expected none. The archived 0.19.4 baseline log records the same failure.

A disposable Rackworks client ran the build with the original two-second hold. Two distinct Pedestal networks each triggered the centered notice. Re-registering a network, relocating its Pedestal and rejecting an overlapping placement produced no additional notice. Screenshots captured the title at full opacity, during the fade and after it expired. The client checked all 16 buttons by screen position in both the fresh placement chooser and a placed Totem. Bridge and House occupied the final row.

All 493 authored resources matched the reviewed JAR. Asset validation, all 61 handbook pages and all six handbook installer tests passed before the timing adjustment. The release extends the hold to five seconds and keeps the half-second fade. The player will check the new timing in-game.

# Release verification - 0.20.0

The focused Forge run passed all 30 housing and placement tests. The server cycled all eight designs in both directions, checked all four rotations, rejected a larger locked design at the network boundary and refunded a cancelled Totem. Two Builders completed Oak Gable and Corner Nook using real supplies after a project save and reload. Four of five workers received distinct resident slots. A worker changing networks freed a slot for the fifth worker. Removing the house released its residents.

Two residents walked through the same Corner Nook door to separate resting places. The test measured 0.2 charge points over 40 resting ticks, advanced the clock to sunrise and checked that the skipped time earned no charge. A separate test attacked a worker near a fully occupied Oak Gable. It sheltered there, received no visitor charge and returned to its own house once the area was safe. The night skip was simulated by advancing the server clock.

All 13 tests in the isolated command and ore suite passed, including a Birch Porch construction kit using the confirmed house bill. The broader run passed 71 of 85 tests. All 14 failures reproduced in an isolated checkout of 0.19.4. They include courtyard construction and supply, guard service routes, the unregistered-house door check and an ore sweep. The ore sweep passed in isolation on 0.20.0. The logs and client screenshots are archived under `F:/Minecraft/Automatons/verification/0.20.0`.

Two isolated Rackworks clients ran the release JAR, one with Jade 11.13.3 and one without Jade. Both selected House, rotated and froze it, inspected all eight designs from another position, verified that off-selector scrolling did not switch designs and confirmed the selected variant. The Jade screenshot shows one charge line reading `123.5 / 800.0` with a capacity module installed. Oak Gable's exterior was visually checked for the door second from the left and window second from the right.

All eight original Sponge files match the attachment byte for byte. Every occupied block and its state matches the imported plan relative to the Totem. The packaged JAR matches all 493 authored resources. Asset validation, 61 handbook pages and all six handbook installer tests passed. Rackworks Tester has the only active Automatons JAR at version 0.20.0 and all 85 enabled handbook files match the release. JAR SHA-256 is `190b1a5a276160f1a13eeab97747841cb350f51bcea7519f22b61dacd510f39d`. The installer preserved 0.19.4 in `.automatons-release-backups/20261208-024639-851`.

# Release verification - 0.19.4

The packaged client opened Settings on each of the 15 building types during construction and after completion. All 30 checks passed. It also opened the initial building chooser, worker roster, assignment dialog, and rename dialog. Later in the broader visual review, a legacy check expected exactly 40 handbook pages and stopped when GuideME reported 61. The separate handbook validator passed all 61 pages.

All 32 placement, cleanup, and movement GameTests passed. The Totem menu regression exercised first-time selection, retired request and confirmation packets, both generations of numeric selection buttons, missing project records, chest contents, and rename permissions. [Placement tests](../build/totem-0194-placement.log) and [expansion tests](../build/totem-0194-expansion-final.log).

The full expansion suite passed 35 of 44 tests. The archived 0.19.3 source reproduced seven failures on its first run. Changing only the name of its old Totem test to match the new name reproduced all nine, including hostile targeting and the east-facing mage route. A separate five-test run on 0.19.4 passed the Totem regression, worker reassignment, unassignment, and the mage route. Hostile targeting still failed. [Original baseline](../build/totem-0193-baseline-expansion.log), [matched test name](../build/totem-0193-baseline-order.log), and [focused run](../build/totem-0194-focused.log).

Installed 0.19.4 in Rackworks Tester and verified the JAR and all 85 enabled handbook files. All 484 packaged resources match the source, and all six handbook installer tests passed. The installer backed up 0.19.3 in `.automatons-release-backups/20261208-012000-886`. JAR SHA-256 is `b678d3d931cb9c198adaa1069f367942548d090d3cb1416be8ac851a49e2edfa`.

# Release verification - 0.19.3

All 32 required Forge GameTests passed with `-PplacementTests`. Six new cases exercise the rotated 15×15 excavation and its one-block fence perimeter at template walking height and one block above and below. They cover water sources, flowing water and lava, waterlogged slabs, Luminall, full coverage, dry ground, unloaded chunks and fluids beyond the scan. Confirmation rejects lava added after freezing, and succeeds after draining the site. A saved Quarry can still reserve its site after flooding. A Fishing Dock still requires and accepts its source-water area. [Placement test log](../build/quarry-fluid-0193-release.log).

Installed 0.19.3 in Rackworks Tester. The JAR matches all 484 packaged resources, and all 85 installed handbook files match the release guide. The installer backed up 0.19.2 in `.automatons-release-backups/20261207-085933-983`. JAR SHA-256 is `38314a6bd4560de444f750cbc759d4ecb47eeb53deb92e7f4cdb0ab9ff920d1b`.

# Release verification - 0.19.2

The saved Infirmary at (312, 66, 551) had an empty-handed Builder and its legacy build cursor on an unpaid bed head. The regression restores that cursor from a version 13 project journal. The Builder restocks from the construction chest and finishes the original footprint with its paid kit. A second Builder completes the redesigned layout from an empty inventory. Both tests verify the patient beds, paired chests and returned bucket.

All 19 Infirmary tests and 26 placement, cleanup and movement tests passed in disposable Forge worlds. The placement test rotates a live Infirmary preview in all four directions before freezing and confirming it. The front door is six blocks forward of the new rear-wall Totem. [Infirmary tests](../build/infirmary-redesign-0192-release.log) and [placement tests](../build/infirmary-placement-0192.log).

All 244 non-air blocks and the Totem origin match the uploaded schematic. The original layout is retained for older saves. The packaged JAR matches all 484 authored resources. Asset validation, all 61 handbook pages and six installer tests passed. The JAR SHA-256 is `819724f0c3dedb2521e61cd0f938d396e0d41b3ba815c4b74e1e3aa2dcc3bb35`.

Installed 0.19.2 in Rackworks Tester on December 7, 2026. The installed JAR and all 85 files in the enabled handbook match the release archive. The verified 0.19.1 JAR backup is in the instance's `.automatons-release-backups/20261207-084343-991` folder.

# Release verification - 0.19.1

All 25 required Forge GameTests passed with `-PplacementTests`. The new test uses the Totem item while facing each cardinal direction, checks the preview's orientation, freezes it, and confirms that the placed Totem and its construction plan face the same way. The run also covers rotation, repositioning, worksite cleanup, and movement. The run log is `build/totem-facing-0191.log`.

The release JAR matched all 483 authored resources. Asset validation, all 61 handbook pages, and all six handbook installer tests passed. The JAR's SHA-256 is `5465947d049898d7a86b0044143cdc36f4bf5db43ab19ed09ddca1d9b4833280`.

# Release verification – 0.19.0

All 18 Healerton Forge GameTests passed. The default suite passed 294 of 368 tests. All 74 failing scenarios also failed on the 0.18.10 comparison run. The packaged client verified the new handbook previews. Rackworks Tester has the verified 0.19.0 JAR and all 85 files of the enabled handbook. The installer backed up 0.18.10. [Healerton and Infirmary report](0.19.0-HEALERTON.md).

# Release verification - 0.18.10

All **49 required Forge GameTests passed** with `-PindoorTests` in the disposable `build/runner-access-final-01810` world. Seven new cases cover physical deliveries to all fourteen double chests in four rotations, idle Runners returning indoors from behind a legacy warehouse, overlapping Lumber Yard access restrictions, and phantom self-defense without recruiting unrelated guards. The existing forty-two movement, logistics, shelter, scooter and guard regressions also pass. Log: `build/runner-access-final-01810.log`.

The new floor-access test fails against the previous transit rules (`build/runner-access-floor-before.log`) and passes with the fix. Isolated movement tests can work around the overlap, so the failing test proves the invalid floor rejection; the actual modpack town still needs replay. Saved world data was read without editing it. The full legacy suite was not repeated. See [0.18.10-RUNNER-ACCESS.md](0.18.10-RUNNER-ACCESS.md).

The release build/reobfuscation passed. All **482 packaged authored resources** and **82 handbook files** match their sources. Installed into Rackworks Tester after confirming the game was closed; the previous release was backed up and the installed JAR hash was verified. SHA-256: `f00378a2a40cf5aba6f44dc052d919f05a4bf24e18f3b98a0244029ee6043430`.

# Release verification - 0.18.9

All **42 required Forge GameTests passed** with `-PindoorTests` in the disposable `build/indoor-behavior-20261205-final` world. Coverage includes indoor Runner waiting and departure; thunderstorm shelter and evacuation; guard retaliation and real damage against an unclassified Help attacker; owner/town isolation and reload; scooter obstacle recovery; all fourteen double chests, both halves and all four rotations; physical Runner pickup and delivery at every chest; old warehouse compatibility; arrow retention; guard equipment across towers; fresh terrain reads and reachability-cache expiry; reopened guard access; and overlapping Lumber Yard entrance corridors. Log: `build/indoor-behavior-20261205-final.log`.

The release build/reobfuscation, asset and handbook validation, six handbook installer tests, and whitespace checks passed. All **481 packaged authored resources** and **82 packaged handbook files** match their sources. JAR SHA-256: `07b91e01eee37dcf450bd035c9e21cd6aa1cf7f37a8615913ba78040f7154a51`.

A 45-second profile of the live 0.18.8 modpack found pathfinding in 75.8% of sampled server execution, including guard reachability in 38.2% and patrol code in 26.4%. These overlapping inclusive samples identify the optimization targets; they are not an updated-build speed measurement. The full legacy suite and updated packaged-client performance replay were not run. Live saves and the installed JAR were not changed. See [0.18.9-SHELTER-AND-SCOOTERS.md](0.18.9-SHELTER-AND-SCOOTERS.md).

# Release verification - 0.18.8

All **six required Forge GameTests passed** with `-PscooterTests` in the disposable `build/scooter-short-trips-20261205` world. Existing physical scooter trips, full-cargo parking and retrieval, save/reload, fuel, movement and recipe checks pass. These tests do not separately exercise the new 12-block deployment boundary. Log: `build/scooter-short-trips-20261205.log`.

The 0.18.8 release build and reobfuscation pass. All 477 packaged authored resources match their sources; asset validation, handbook validation (59 pages), and all six handbook installer tests pass. The full legacy suite and packaged client replay were not repeated. The cumulative regression checklist is an unchecked test plan, not evidence that its cases passed. See [0.18.8-SCOOTER-TRIPS.md](0.18.8-SCOOTER-TRIPS.md).

# Release verification - 0.18.7

All **26 required Forge GameTests passed** with `-PstorageBridgeTests` in the disposable `build/0187-tests-final` world. The new regressions verify real Runner pickup and delivery into the added tier of a completed blueprint-11 warehouse, long diagonal bridge supply-return movement with the original bounded search, and construction-chest recovery followed by bridge Totem/project/route/repair removal. A worker then crosses the finished bridge using ordinary navigation without registration. Existing construction, geometry, reservation and building-repair cases pass. Log: `build/0187-tests-final.log`.

The release build passes, all 477 packaged authored resources match their sources, and asset/handbook validation plus all six handbook installer tests pass. The full legacy suite and packaged modpack client replay were not repeated; the live Survival save and installed JAR were not changed. See [0.18.7-BRIDGE-AND-STORAGE.md](0.18.7-BRIDGE-AND-STORAGE.md).

# Release verification - 0.18.3

All **63 required Forge GameTests passed** with `-PmourningRegression` in `build/gametest-0183-queue`: 18 grave/mourning cases and 45 rescue, module, movement, and coordination regressions. Added cases preserve an inventory-bearing support block, select the nearest safe alternative beneath a low ceiling, retain powered-down appointments, and verify one funeral per town. The queue waits for both unfinished visits and the recording deadline, survives saved-data reload, releases on gravestone removal, and allows different towns to mourn independently. Log: `build/0183-queue.log`.

Two actual clients ran the final packaged JAR in an isolated LAN world: host `build/packaged-smoke/20261204-111049`, observer `build/packaged-smoke/20261204-111106`. Both recorded exactly one sound instance per grave across three graves, verified original pitch and positional attenuation, and confirmed playback continues after the worker's 500-tick silence. Removing one grave after its visitors finish stopped only its recording; another ended naturally after 40.5326/40.5355 seconds on the two clients. Removing the third gravestone during its final fade stopped playback on both clients. Both emitted `MOURNING_AUDIO_REVIEW_COMPLETE`. An earlier disposable test attempt queried pitch before sound-resource resolution; that test assertion was corrected before this successful run.

The supplied Ogg remains byte-identical (SHA-256 `debd8c7bc4f800aeec74d0ca2f1b521c94685ee01b1d58ca95221a757ac60ab8`), 40.000 seconds, mono 48 kHz. Decoded RMS confirms the supplied ending fade. Attribution ships in `META-INF/MOURNING_AUDIO_CREDITS.md`. The normal build passes, all 474 packaged authored resources match, handbook validation passes, and all six handbook installer tests pass. No player save was opened by these checks. The full legacy suite was not rerun. See [0.18.3-GRAVES-AND-MOURNING.md](0.18.3-GRAVES-AND-MOURNING.md).

# Release verification - 0.18.2

All **12 required Forge GameTests passed** with `-PinfrastructureRepairTests` in the disposable `build/repair-status-regression` world. Two new regressions use a missing wall from the actual completed workshop schematic: one verifies automatic observation and repair inside a recorded structure, the other verifies protected-chunk rejection, Forge placement-event cancellation, no material loss, and successful retry after the restriction clears. Existing saved-request, replacement-inventory, exclusive route-claim, stair and hostile-AI tests also pass. Log: `build/0182-repairs.log`.

All **six gravel tests passed** with `-PgravelTests`, including the new full-cargo elevator-access regression and nearest-worker dispatch before descent. The full-cargo worker clears six gravel cells, preserves its existing cargo, leaves exactly six overflow items, cuts at most one access block per tick, and returns to the surface. Existing full-layer and corner-gravel navigation tests also pass. Log: `build/0182-gravel-crash.log`.

The packaged client status review completed with nine screenshots and pairwise checks that visible buttons do not intersect. Builder status is checked at GUI scales 2 and 3, with and without a project, plus its Requests popup. Guard, Luminariton, Minington, Crafterton and Runnerton panels are visually checked. Evidence: `build/packaged-smoke/20261204-101238`. Subsequent changes affect mining and elevator behavior; the reviewed status classes are unchanged.

The packaged JAR was replayed against a disposable copy of the crashing Survival save with Rackworks Tester's installed mod set. The copied world opened, Paloma finished access excavation, boarded, rode from Y=-30 to Y=64, and began unloading at tick 1401. The client exited normally with `SURVIVAL_RECOVERY_COMPLETE` and no repeat stack overflow. Evidence: `build/packaged-smoke/20261204-103843`. All 79 files in both the preserved source snapshot and the live Survival world still match their SHA-256 hashes. No worker removal or live-world NBT repair was required. A subsequent test-fixture correction changes only `QuarryCoordinationGameTests.class` and JAR manifest metadata; final gameplay classes and resources are checked byte-for-byte against the replayed JAR.

The combined `-PquarryCrashRegression` run completed 108 tests: 107 passed, and the existing nearest-worker handoff fixture failed because its shaft was already clear. The replacement could now finish immediately instead of walking to an unnecessary landing, clearing the assignment the test expected to retain. The fixture now leaves actual stone in the six shaft cells; **all 16 coordination tests then passed** with `-PquarryCoordinationTests`. No gameplay code changed for that fixture correction. The combined run includes the full two-layer mining/return cycle, four-direction floor recovery, storage, Minington mining, movement, descent gating and all six gravel tests. Logs: `build/0182-mining-travel.log` and `build/0182-coordination-final.log`.

The normal build/reobfuscation succeeds; all 473 packaged authored resources match their sources, and all six handbook installer tests pass. The full legacy suite was not rerun. See [0.18.2-QUARRY-AND-REPAIRS.md](0.18.2-QUARRY-AND-REPAIRS.md).

# Release verification - 0.18.1

All **58 required Forge GameTests passed** in a fresh disposable world with `-PmourningRegression`: 13 grave/mourning tests plus 45 movement, coordination, Runner rescue and module tests. The normal Gradle build and reobfuscation succeed. Logs: `build/0181-final.log` and `build/0181-build.log`.

Actual deaths leave the original supporting block and surrounding terrain intact, preserve exact tool/cargo/module contents, and cannot duplicate recovery. Blocked placement retains the inventory through journal reload and retries only in empty, supported space. Four marker directions pass chest-opening and ordinary-stone mining-time checks with bare hand, wooden/diamond pickaxe and iron axe.

Real navigation tests exercise multiple visitors, a delayed visitor, an obstructing wall and a wide Guard. Each visitor completes exactly 500 ticks after its own arrival; crowd positions remain unchanged. Separate tests verify cancellation before morning departure, during travel, and during silence, including immediate pose/eye reset. Audience and countdown persistence, unloaded recipients and test-speed independence are covered.

The packaged-client review exercises visible head bowing and closed eyes on workers and Guards, a chest opening beneath the marker, marker removal, and four marker rotations. Final evidence and hashes are retained in the 0.18.1 release manifest. The initial camera review exposed a wide-entity endpoint mismatch; arrival now uses Minecraft's entity-width offset and has a dedicated regression test. Subsequent camera-only changes do not alter gameplay classes.

Asset validation, packaged-resource validation, handbook validation and all six installer tests pass. These are controlled temporary-world checks, not a manual settlement playthrough or dedicated-server multiplayer soak. The full legacy suite was not rerun. See [0.18.1-GRAVES-AND-MOURNING.md](0.18.1-GRAVES-AND-MOURNING.md) for behavior and search limits.

# Release verification - 0.18.0

All **136 required Forge GameTests passed**: 34 with `-PinfrastructureTests` and 102 with `-PinfrastructureRegression`, in fresh disposable worlds. The final runs include the corrected physical movement multiplier. Java 17, Forge 47.4.10 and the normal offline build/reobfuscation tasks are used.

Feature tests cover single-claim Runner rescue, personal-spare preservation, bottle/glass conservation, cancellation after manual recharge, zero-charge position/facing lock and wake-up. Monster tests cover conditional hostility, vanilla Witch potion damage, Slime attacks and Piglin Brain targeting. Custom nonstandard monster AI may require a separate integration.

Module checks exercise both slot orders, save/pack/reassignment, independent removal, overflow rejection, cargo repacking, and no free health or charge from repeated swaps. Physical walking displacement is measured at 1x, 1.5x, command-setting-2's 2x, and setting 1 restored with the module. Real quarry cuts are timed at the first three rates. This exposed Minecraft's compounded attribute/forward-input scaling; the final implementation applies the multiplier once while retaining the profession's normal pace.

Bridge tests cover frozen/released-click confirmation, bank heights, width/material geometry, clear water span, unique material counts and existing-block credit, plus real Builder completion on equal and unequal banks. Repair requests preserve saved progress, share claims and consume actual stock. Landscaper checks place supplied stairs across multiple lanes and consecutive changes. Recipe checks cover crafting-table and Crafterton planner outputs, empty-Tank constraints and the pair of Wheels.

Scooter tests cover persistent fuel, paint and identity, one-rider ownership/assignment, fixed vehicle speed, coasting/collision and physical worker deployment/parking/retrieval, including full cargo and reload. Scripted modpack client review captures the right-hand gauge at empty/half/full, ignition off/on, dye with partial fuel, seated/moving/coasting player, ordinary worker and Guard, both module examples, actual module swaps and full-cargo removal rejection, wide unequal-bank bridge, frozen preview and zero-charge pose. The release gate requires all 17 captures and completion from the exact packaged JAR hash.

Gravel checks cover two workers clearing a full gravel layer, a terrace, retreat selection and a fixture reconstructed from saved corner geometry. Workers retain normal reach, yield for falling blocks, conserve drops and avoid damage. The exact reported stall was not reproduced in that geometry fixture. Fixes unify retreat clearance, abandon a blocked cached route after 60 ticks, finish short clear approaches and accept an exposed upper gravel face. The wider suite covers quarry lining, storage, elevators, movement and Minington access. The missing-top-rung timeout was independently reproduced using the issued 0.17.9 source, then corrected using the ladder's actual collision shape.

Resources, packaged assets, handbook links/content and six handbook-installer tests pass. Versioned evidence includes final test logs, earlier diagnostic failures, 17 client captures, release hashes, source archive and installation state. The external guide includes the new systems and recipes.

These checks do not constitute a manual settlement playthrough or a dedicated-server multiplayer soak. Audio assets are packaged and the sound hooks exercised, but motor sound has not received a subjective listening review. Custom third-party rider renderers may require integration. The full legacy suite was not rerun; its previously reproduced failures remain documented in [0.17.8-LEGACY-TESTS.md](0.17.8-LEGACY-TESTS.md). See [0.18.0-TOWN-INFRASTRUCTURE.md](0.18.0-TOWN-INFRASTRUCTURE.md) for behavior and controls.

# Release verification - 0.17.9

All **94 required Forge GameTests passed**: 23 with `-PquarryLiningTests` and 71 with `-PquarryRevisionRegression`. Both ran in fresh disposable worlds using Java 17 and `./gradlew.bat --offline -Dnet.minecraftforge.gradle.check.certs=false runGameTestServer`, followed by the normal `build` task.

Actual workers mine and line active cells over two layers, preserve natural rock and use exact Cobblestone/Dirt costs. Four corner orientations retain the two adjacent side walls while omitting diagonal blocks. Tests cover safe footing, shortage after a cut, reload, shared claims, denied placement, unloaded boundaries, minimum build height, fluids and upper refills without old-floor construction. Legacy automatic void pauses clear without changing saved progress; deliberate pauses and unrelated warnings remain.

Cargo checks cover old nine-slot saves, default 18-slot and configured 12-slot inventories, slots 10 and 18, compatible partial stacks, packing/deployment and rejection of mining drops that cannot all fit. A real storage trip unloads both rows and resumes the intact target exactly once. Split Torch/Cobblestone chest supplies and the existing rotated shack-chest regressions pass.

Two riders disembark onto supported ground one block below the lower deck, and the empty elevator returns to the surface. Other checks excavate beneath a lower docked platform and change the lower stop during disembarking; the platform waits for the exit step to finish before adjusting. Four saved-floor recovery fixtures now provide enough filler for the newly required work and explicitly lower the entrance before testing recall, rather than depending on which cells were mined first.

The release gate requires successful compilation/reobfuscation, resource and handbook validation, exact packaged assets, and a successful isolated client review of the exact release JAR. The review checks two cargo rows, shift-clicking and reopening, all three quarry Settings actions, and the cleared Overview reason. Seven screenshots, command logs, artifact hashes and installation status are retained in the release evidence and manifest.

These are scripted checks, not a manual playthrough of the player's settlement. The full legacy suite was not rerun; its previously reproduced failures remain documented in [0.17.8-LEGACY-TESTS.md](0.17.8-LEGACY-TESTS.md). See [0.17.9-QUARRY-LINING.md](0.17.9-QUARRY-LINING.md).

# Release verification - 0.17.8

All **81 required Forge GameTests passed** with `-PquarryRevisionRegression`. Commands are exercised through Minecraft's dispatcher from a server source without a player: collective Quarryton/Lumberton/Minington speeds have no aim, distance or line-of-sight selection. Coverage includes all five rates, all professions for named commands, quoted/accented names, duplicate-name autocomplete, permissions, invalid values, individual/group override order, unloaded/new workers and entity/portable/world persistence.

Actual workers teleport into supported indoor totem space while preserving identity, inventory, charge and assignments. Tests reject missing and blocked destinations. A Quarryton climbs with carried Cobblestone, reloads its support journal, mines a high Deepslate refill and recovers the exact support count without falling damage. Torch variants are ignored in refill and current-layer cleanup. Faster fishing produces ordinary loot and actual rod wear; faster Wizard infusion preserves charge accounting; an operator cuts faster while retaining the falling-block wait. Existing quarry/elevator, floor, storage, tool and coordination regressions pass.

A broader worksite/forestry/courier/infusion run completed **174 tests: 153 passed, 21 failed**. Every failing scenario also reproduced against the released 0.17.7 source in an isolated baseline build. All 318 original Java files in that build match the release archive byte-for-byte. The failures are documented, not fixed or assumed harmless; see [the legacy comparison](0.17.8-LEGACY-TESTS.md). The final build also includes test-isolation cleanup and clearer teleport error text after the release suite.

Resource and handbook validation passed. The release gate requires successful build/reobfuscation, matching packaged resources, all 81 release tests, the complete legacy comparison, and unchanged client renderer/screen classes compared with 0.17.7. Hashes and installation status are recorded in the release manifest. No manual player-world or visual/audio playthrough is claimed. See [0.17.8-WORKER-COMMANDS.md](0.17.8-WORKER-COMMANDS.md).

# Release verification - 0.17.7

All **75 required Forge GameTests passed** with `-PquarryRevisionRegression`, including nine new refill, entrance and command scenarios. Upper restored blocks are mined top-down with exact item/tool accounting. Completed-cell and completed-plan rechecks survive reload without rewinding progress, and shared claims prevent duplicate work. A completed quarry also mines a refill at test speed 5 through the normal transaction path.

In each of four building orientations, two actual workers begin at unequal entrance heights, clear the remaining entrance block and six well blocks, then approach from opposite stone corners, board and return to the surface. The tests require all seven dirt drops, no health loss and no uncontrolled shaft entry. Explicit recall tests still route around other remaining terrain. Prior row-footing, pickaxe/shovel, storage, void-warning, saved-floor, occupancy, construction and elevator safety scenarios passed.

The real `/automatons quarryspeed` command was exercised for all five rates, one-worker targeting, reset, entity reload, portable identity, old-save defaults, profession changes, invalid integers, permissions and a blocked line of sight. The presets are 1x, 2x, 4x, 8x and 16x; default behavior is unchanged.

The release gate requires a successful build/reobfuscation, resource and handbook validation, matching packaged resources and unchanged client classes compared with 0.17.6. Output hashes and installation status are recorded in the release manifest. These are automated Forge scenarios, not a manual playthrough; no new visual/audio check or full legacy-suite run was performed. The player's save was inspected read-only. See [0.17.7-QUARRY-RECHECK.md](0.17.7-QUARRY-RECHECK.md).

# Release verification - 0.17.6

All **66 required Forge GameTests passed**. New regressions cover fresh Quarrytons mining player Cobblestone and Cobbled Deepslate after a plan reload, with exact drops and pickaxe wear. The existing standard fill list is accepted while registered structures, containers, protected chunks, reserved supports, above-quarry structures and Minington exclusions remain enforced.

Four movement scenarios reproduce the supplied video's isolated 15-block row. Workers begin on top of the first target, move beside the row and mine all 15 stone blocks from adjacent footing. Each orientation recorded **one turn greater than 120 degrees over the entire row**, with 15 actual cobblestone drops and no health loss. Mining also stops pending movement input. This is automated motion measurement, not a new manual client playthrough.

Previous void revalidation, saved-floor recovery, chest supply, pickaxe/shovel replacement, nearest elevator excavation, occupied-cell coordination, shaft exclusion, shared elevator trips, full construction, full-layer drop accounting and Guard Tower checks passed in the same run. The release gate requires compilation/reobfuscation, resource and handbook validation, exact packaged-resource agreement and unchanged client classes compared with 0.17.5.

The user's video was inspected. No player save was changed. No new visual/audio playthrough or full legacy-suite run was performed. Artifact hashes and installation status are recorded in the release manifest. See [0.17.6-QUARRY-FILL.md](0.17.6-QUARRY-FILL.md).

# Release verification - 0.17.5

All **43 required Forge GameTests passed**. Four new scenarios reproduce a worker and quarry plan reload with the physical lower landing two layers ahead of saved mining progress. At each building rotation, the worker rides down, checks the two cleared layers without another descent request, mines three actual stone blocks, then answers recall. Recall completes the six real shaft cuts needed for the lowered entrance and the worker physically rides back up. Health stays at 30; exactly three cobblestone and six dirt drops are retained; mining uses real tools; ordinary walking stays outside the shaft. The tests also verify the **Checking cleared quarry layer** activity.

The run includes prior chest-location, initial supply, partial-landing, shared elevator, reload, shaft-boundary, void-warning, full-construction and two-complete-layer accounting regressions. Compilation, release packaging and resource checks are recorded in the release evidence. These tests use disposable worlds, not a manual playthrough of the player's settlement.

Read-only inspection of the reported save found Paloma at feet Y 56, an elevator lower deck at Y 55, and unfinished saved mining cells at Y 57. The intervening cells were already air. The travel check had rejected that supported lower floor and directed her toward the surface queue. No player save files were edited.

The release gate requires successful compilation/reobfuscation, resource and handbook validation, exact authored JAR-resource agreement and byte-identical packaged client classes compared with 0.17.4. No new visual/audio playthrough or full legacy-suite run was performed. The manifest records artifact hashes and installation status. See [0.17.5-QUARRY-FLOOR.md](0.17.5-QUARRY-FLOOR.md).

# Release verification - 0.17.4

All **29 required Forge GameTests passed**. Seven new regressions cover repaired saved warnings without progress changes; a newly assigned worker entering the normal mining tick; shared 20-tick checking and a two-block remainder; a remaining different void with updated coordinates; stable bounded checks over a deep void; unloaded records without chunk loading; and actual player pause/resume controls across reload. Existing threshold, sky/recorded-excavation, acknowledgement, claim-recovery, shared-elevator, shaft-boundary, full-construction and two-layer drop-accounting checks also passed.

Read-only inspection of the reported player save confirmed cobblestone at `-319, 57, 189` while the shared quarry plan retained that old void warning. The saved warning was the source of the newly assigned worker's status. Player save files were not edited; tests use disposable worlds.

The release gate requires successful compilation/reobfuscation, resource and handbook validation, exact authored JAR-resource agreement and byte-identical packaged client classes compared with 0.17.3. No new visual/audio playthrough or full legacy-suite run was performed. These automated checks are not a manual playthrough of the player's settlement. The release manifest records verified artifacts and installation status. See [0.17.4-QUARRY-VOID.md](0.17.4-QUARRY-VOID.md).

# Release verification - 0.17.3

All **75 required Forge GameTests passed**: 55 guard/quarry regression checks and 20 additional quarry-boundary/navigation checks. The latter fixture now addresses the current elevator columns and fenced approach rather than obsolete ladder coordinates. Every profession and rotation retains its applicable boundary; direct movement, knockback and emergency Guard movement remain restricted.

The new checks exercise actual pickaxe/shovel acquisition and break replacement, missing-shovel Runner/Crafter demand with pickaxe fallback, nearest eligible elevator excavation, alternate occupied cells and a colleague physically moving aside. Three miners board past raised terrain at each of four rotations without losing health. Existing shared trips, overflow/opposing calls, reload, controlled shaft access, full Builder construction and two quarry layers with 462 accounted drops also passed.

Guard checks cover one paid chest becoming a single chest and joining its second half without losing contents in every rotation; broken sword/bow replacement after reload; actual arrow impact and no ammo spent out of range; healing cost, partial charge, the 20-point reserve, cancelled healing events, cadence and reload. A Guard leaves a shallow two-by-two hole, enters its tower, heals, recharges and returns to duty. The diagonal movement fixture reaches its target in 184 ticks with zero sharp alternating turns; separate tests retain blocked-corner safety. These are scripted measurements, not observations from the player's settlement.

Java 17 compilation and reobfuscation, **319 JSON assets, 69 texture dimensions, 56 handbook pages and 442 exact packaged resource matches** passed. The tower validator confirms the 64-Stone floor, exact material bill and all six open/closed door parts without overlapping solids or coplanar faces. Release packaging verifies that the 431 runtime classes from the 55-test build remain byte-identical; only test fixtures changed afterward.

The final packaged JAR also completed a scripted client review. Four screenshots were inspected: closed door, open door, first single chest and joined double chest, including the Stone floor. No malformed chest or overlapping door faces were visible. The first attempted review stopped on a malformed historical lab configuration; the successful run used regenerated configuration only in its disposable copy. The client exited normally.

These automated tests use disposable worlds. No new subjective audio review, multiplayer soak test or full legacy-suite run was performed. See [0.17.3-GUARD-QUARRY.md](0.17.3-GUARD-QUARRY.md); the release manifest records output hashes and installation status.

# Release verification - 0.17.2

All **25 required Forge GameTests passed** in the final quarry startup regression run. The restocking tests cycle through all eight shack double chests at all four rotations, including upper chests and the second inventory half: **32 chest cases** with exact supply and spare-tool accounting. Duplicate pickaxes and shovels no longer attract a restocking trip when the worker already carries that tool kind.

Four additional tests exercise a partially excavated floor and one-block ledges at every rotation. Each requires all four miners to board, ride and return to the surface without losing health or walking into an uncontrolled shaft. Existing checks cover shared trips, overflow and opposing calls, passenger reload, shaft boundaries, trapped-occupant recovery, full Builder construction, and two mining layers with exact drop accounting.

Java 17 compilation, reobfuscation, **319 JSON assets, 69 texture dimensions, 56 handbook pages and 441 exact packaged resource matches** passed. The release packaging gate also checks that every packaged client class from 0.17.1 is byte-identical, preserving its verified Loader layout and camera synchronization.

These are automated tests in disposable worlds, not a new manual playthrough of the player's settlement. No new visual/audio playthrough or full legacy-suite run was performed. See [0.17.2-QUARRY-STARTUP.md](0.17.2-QUARRY-STARTUP.md); the release manifest records output hashes and installation status.

# Release verification - 0.17.1

The 62-check regression run completed with **61 required passes and the existing optional Minington top-rung repair failure**. After the rider-attachment correction, **all 15 elevator and shaft-safety checks passed again**. The retained Minington ladder implementation was not changed.

The new regressions reproduce and prevent direct shaft entry in all four rotations, cached routes and pushes entering the well, movement commands surviving an elevator wait, and two miners trapped below a returning deck. They check recovery without cargo or health loss and require the returning platform to stop for an unmounted occupant. Existing checks cover shared trips, capacity and opposing calls, mid-ride reload, partial extension, exact construction materials, and two mining layers with 462 dirt drops followed by return to the surface. Builder/Runner coordination, unit migration, Loader inventory/tickets and pending 0.17.0 upgrades also passed. The upgrade discovery test now explicitly verifies that new world-wide discovery does not run in 0.17.1.

The original rendering behavior reproduced **0.3168 blocks of camera/deck mismatch** between rendered frames while tick positions matched. The correction advances deck and passengers together, anchors riders immediately, and aligns their prior-frame positions before camera rendering, including updates between ticks. Scripted fixture teleports wait for server acknowledgement before boarding; return boarding occurs after unloading workers have cleared the gate. Server contact is sampled at the end of the complete server tick, rather than from queued fixture callbacks that may execute during a managed chunk wait.

The exact final JAR passed in two disposable full-modpack clients with two players and two Quarrytons sharing both directions. The host recorded **298 ascending and 244 descending rendered frames**; the remote client recorded **151 ascending and 99 descending frames**, all with **zero camera/deck mismatch**. The shared server check recorded 240 player samples with zero foot error, and the remote client recorded 115 moving samples with zero foot error. The host recorded 566 deck samples with zero error and no reverse steps, plus 360 server player samples with zero error. Both players retained full health; each client played one gate-opening sound. The solo ride used the rebound K activation key. Logs, screenshots and launch manifests are retained under `verification/0.17.1`.

Compilation, reobfuscation, resource validation, **56 handbook pages and 440 exact packaged resource matches** passed. The centered Loader label and slot and removal of the Pedestal details panel were inspected in the packaged client. Charge bars use the current 400/800 capacities.

These are automated GameTests and scripted clients, not a manual playthrough of the player's settlement. No subjective listening or dedicated-server soak test was performed. See [0.17.1-ELEVATOR-SAFETY.md](0.17.1-ELEVATOR-SAFETY.md) for changes and the release manifest for output hashes and installation status.

# Release verification - 0.17.0

The focused Forge suite completed **75 checks: 74 required passes and one known optional Minington top-rung repair failure**. The final update-specific rerun passed **all 14 checks**, including the added once-per-world scan marker and saved pending recalls. Minington ladder/shaft code remains unchanged. The earlier broad-suite limitations below still apply.

Coverage includes exact saved point/config/fraction conversion; passive operating cost; old bottle tags; partial shards and Machine fuel; server-side Totem placement with no escrow on rejection; circular radius boundaries, exclusive Pedestal regions, unloaded records, explicit overlapping-network choice and zero-worker Guard Tower membership; authoritative carried Pedestal identity and contents; actual Loader menu insertion, removal, shared edge tickets and unattended infusion; fluid radius/type checks; and combined player, Wizard and Collector payments with fair corner progress.

Quarry checks cover all rotations, shallow/deep shared trips, partial excavation and passenger reload, two complete mining layers with 462 accounted dirt drops, paid gate construction, and the Builder upgrade resuming after its first gate without charging again. The upgrade excavates exactly six cells to the lower floor and recalls each Quarryton once. Existing Builder sharing, Runner exclusivity and door coordination regressions passed.

Compilation, reobfuscated packaging, **319 JSON assets, 69 texture dimensions, 56 handbook pages and 439 exact packaged resource matches** passed. The Loader texture matches the approved source bytes. The final schematic, material table, runtime structure and handbook preview contain exactly two oak fence gates. The single activation prompt resolves the player's actual key binding.

The exact final JAR completed a two-client Survival scenario with two real players and two Quarrytons sharing both directions. Server measurements recorded 242 shared player samples with zero foot error; the remote client recorded 118 moving samples with zero foot error. The host recorded 558 deck samples with zero foot error and zero reverse steps, and 212 player samples with zero error while using the rebound K key. Each client started one gate-opening sound. Screenshots of the Loader slot, complete quarry, moving deck/gates and the single activation prompt were inspected. Both clients exited normally. This was a scripted in-game check, not a manual playthrough.

These checks use disposable worlds. The player's settlement has not been opened or modified for testing. Subjective listening, a public dedicated-server soak test and a separate two-launch Loader restart acceptance run were not performed; saved-data and restart reconciliation logic were checked. See [0.17.0-LUMINA-NETWORKS.md](0.17.0-LUMINA-NETWORKS.md) for the exact recipe, values and upgrade instructions. Installation status and final JAR hashes are recorded in the release manifest.

# Release verification - 0.16.2

The focused Forge run completed **44 checks: 43 passed and one optional historical Minington top-rung repair fixture failed**. Normal Minington mid-descent recall passed. Minington's ladder/shaft implementation remains in place; only Quarryton access uses the new elevator. See [0.16.2-WORKER-COORDINATION.md](0.16.2-WORKER-COORDINATION.md) for exact material costs, movement defaults, coverage and limitations.

Passing cases cover all four quarry rotations, short/deep trips, four riders plus an overflow worker, calls at opposite ends, trip/passenger reload, partial excavation reload, blocked extension, exact Builder material accounting and a normal worker completing two 225-cell layers plus two six-cell extensions. The latter fixture replenishes operating energy to isolate navigation/excavation and accounts for all 462 dirt drops. Builder sharing and retasking, exclusive Runner visits, bottle delivery rules and shared door leases also passed.

Java 17 compilation and reobfuscated build passed. Resource validation covers 317 JSON assets, 68 texture dimensions, all profession meshes, 56 handbook pages and exact agreement with 435 authored JAR resources. The quarry handbook preview and bill are derived from the supplied final schematic.

The full-modset packaged elevator review completed all four ride cases with **218 moving samples, zero entity foot-position error and zero reverse steps**. Screenshots of the complete quarry, standing riders, loaded/empty ascent and descent were inspected. The final JAR preserves every reviewed elevator/runtime byte; only the later opt-in Runner review fixture and manifest differ. These are scripted in-game checks, not a manual playthrough. Two-client multiplayer and a user settlement were not tested. No old-quarry migration is included, as requested.

The exact final packaged JAR also passed the Runner client scenario: a real oak door, a narrow corridor with a corner and physical delivery of an iron axe. Three screenshots record the passage and handoff. This is an isolated test layout, not the player settlement.

An earlier broad legacy suite recorded 116 passes and 30 failures; this release does not claim the entire repository test suite passes. Logs are retained in the release evidence directory. Installation status is recorded in the release manifest, and the installer requires Rackworks Tester closed before replacing its JAR.

Installed in Rackworks Tester after the closed-game check. Exactly one Automatons JAR is installed; SHA256 `8483D1376C9165ECD355FF65E232D10D307900432076F4625C9DBBF125C2A59D` matches the release. All 79 handbook files match, with ten changed files and no local-edit conflicts. Previous files are backed up under `.automatons-release-backups/20261201-210622-063`.

# Release verification - 0.14.13

All **52 focused Forge GameTests passed**. Java 17 compilation, reobfuscated build, 298 JSON assets, 67 texture dimensions, all profession meshes, 54 handbook pages and exact packaged/source resource agreement passed. See [0.14.13-WORKER-FIXES.md](0.14.13-WORKER-FIXES.md) for coverage and limitations. The packaged client loaded the existing disposable lab save, compiled all 54 handbook pages, checked all 12 runtime material bills and captured the building/worker catalog. The revised fishing foundation and table were visually inspected. Player saves were not edited.

# Release verification - 0.14.12

On November 29, 2026, all **62 focused Forge GameTests passed** (nine outfit checks plus 53 Machine/bottle/tank regressions). Java 17.0.20.1 compilation, reobfuscated packaging, 297 JSON assets, 67 texture dimensions, 53 independently colored garment groups, all profession geometry/UV audits, 54 handbook pages, and packaged/source agreement passed.

The final JAR completed a scripted in-game review in disposable copies of Rackworks Tester. Six workers were assigned to one farm; the actual assignment path was used to change farms, change to Lumberton, and return. Front and back renders of all 14 professions and the six farmers were visually inspected. Neutral garment masks preserved wooden bodies, eyes, hardware, lamps, and exposed armor. A second real Minecraft client joined the local test server after assignment. Both clients agreed with the server for all 21 workers, through profession changes and restoration. Both exited normally.

A separate client/server process then reopened that saved world and verified all 21 outfits against the prior snapshot. The test moved outside their chunks, confirmed all 21 entities actually unloaded, returned, and verified identical saved outfits on both server and client after chunk reload. This was an automated in-game harness, not a manual playthrough. Extended public/dedicated-server play and exhaustive movement-animation review were not performed.

The final JAR has identical gameplay classes and resources to the 62-test build. Only the opt-in review harness and manifest differ. Evidence is under `F:/Minecraft/Automatons/verification/0.14.12`; the full garment list and implementation notes are in `docs/0.14.12-OUTFITS.md`.

A broader legacy worksite run completed **59 tests, 42 passed and 17 failed**. Its failures cover outdated exact material bills, fixture supply capacity, range/courier assumptions, and builder access. These failures remain unresolved in that older suite; the release does not claim that the entire repository suite is green. The corresponding legacy test class and building/project data match 0.14.11. The outfit checks themselves passed.

Earlier review attempts found and fixed a renderer null-unboxing error and test-harness issues with shared native DLLs, offline LAN authentication, and review-camera framing. The successful final host, observer, and reload runs are the release evidence. The user's installed world was not used for these tests.

Installed in Rackworks Tester after the installer confirmed Minecraft was closed. Installed JAR SHA-256: `808FC103567986F4CBC0B0CE452CFBD926230916558CCABA31A6F4A8836B9923`. All 76 handbook files match the packaged guide. Prior JAR and handbook changes are backed up under `.automatons-release-backups/20261129-030520-730`.

# Previous release verification - 0.14.11

All **53 focused Forge GameTests passed** on November 8, 2026. Compilation and reobfuscated JAR packaging passed using Java 17.0.20.1. Validation passed for **296 JSON assets**, 66 textures, all profession meshes, and **54 handbook pages** with 38 live recipes, 49 item associations and 14 building previews. The packaged JAR matches all 404 authored assets/data/structures and keeps the handbook external.

Bore checks cover twenty breakable materials, correct drops and fuel charges, the unchanged floor, all four headings, unbreakable/protected blocks, chest and packed Shulker contents, cargo/fuel shortages, real falling sand and gravel, a sand block falling from 60 blocks overhead, the full 20-tick delay after the last batch, and pause/reload without repeated paid cuts. Existing Machine, Blade, operator, program, unloading, refueling and packing checks also passed. An additional regression preserves the Blade's existing shovel-material drops.

Creative tank checks cover repeated simulated/executed extraction on every face, rejection of incoming/mismatched fluids, repeated whole-bottle and bucket filling, mutable-copy safety, reload, keeping ordinary tanks finite, Wand pickup and replacement retaining the creative item, normal breaking without a spill, not draining a Collector underneath, and carried-tank Machine refueling without depletion or overfilling. Existing bottle/tank regressions also passed.

The first Bore run identified a misleading obstruction message when a failed descent check replaced the current-level protection diagnosis, and an older test's incorrectly encoded completion string. Both were corrected before the passing final run. The creative tank inherits the existing tank model with an amethyst frame texture; asset validation now resolves and validates local model inheritance with cycle detection.

These are automated server checks, not a manual playthrough. The new tank's appearance in a running client, the user settlement, third-party custom block removal hooks and extended multiplayer were not checked. This focused run does not supersede the unrelated broad-suite findings from 0.14.5. Evidence and installation status are recorded under `F:/Minecraft/Automatons/verification/0.14.11` and the release manifest. The installer always checks that Rackworks Tester is closed before replacing its JAR.

Installed in Rackworks Tester after the closed-game check. Exactly one Automatons JAR is installed; its SHA256 matches `106B8A5E6C24DFA53101881B93880BE53D42B0ABAC6B114C9C35D6A102ABEE24`. All 76 handbook files match the release, with three updated files and no preserved-edit conflicts. The preceding JAR and changed handbook files are backed up under `.automatons-release-backups/20261108-160713-049`.

# Previous release verification - 0.14.10

All **34 focused GameTests passed** on October 30, 2026. The final build has byte-identical copies of all **675 server classes and data resources** from the tested JAR; subsequent edits only refine client effects, sound, the review harness and documentation. Final compilation, 292 JSON assets, 65 texture dimensions and all 54 handbook pages passed validation.

The exact final JAR completed a scripted review in an isolated copy of the installed mod set and an existing Automatons Lab save. Seven screenshots cover the 384-mote particle ball and twelve runes, the expanding white energy ring at its 48-block markers, the earlier fade, remaining runes, normal night lighting after expiry, and both quarry approaches. The sphere's particle cloud starts fading at eight ticks and disappears at 24. The ring reaches 48 blocks at 18 ticks and ends at 26. The audio engine started one burst event at volume 4 and pitch 1. The client exited normally with no ERROR entries.

The final 1.8-second mono sound uses independent low noise bands and irregular crackle, with no pitched oscillators or repeated echoes. Decoded peak is 0.8456, first-second RMS -11.84 dBFS and power-weighted spectral centroid 170.9 Hz. These are objective measurements, not a subjective listening verdict. User feedback on earlier candidates informed the lower, non-tonal revision.

An earlier visual review was interrupted by the world-time-driven effect clock. The final animation uses a monotonic client tick clock, pauses with the game, clears on world changes, and completed all expected phases. Rendering remains capped at eight bursts, 384 cached mote directions and twelve runes per burst, plus at most 24 new trail particles per tick across all bursts. No light blocks or world debris are created.

Evidence, the exact reviewed JAR hash, gameplay-identity check, seven screenshots and installation receipt are kept under `F:/Minecraft/Automatons/verification/0.14.10`. Subjective final listening, extended multiplayer, full quarry excavation, live runner dust and guard-help traversal in the user's settlement remain untested. The final focused run does not supersede the unrelated broad-suite failures recorded with 0.14.5. This package includes all pending 0.14.7-0.14.9 changes; installation state is recorded separately in the manifest.

Installed in Rackworks Tester with a fresh closed-game check. Exactly one Automatons JAR is installed, matching the reviewed SHA256 `570ACC3E9EDB9AAF1689CBB56DD6A5033E4819B38F28B95F4302147EF4B38093`. The installer updated 13 handbook files with no preserved-edit conflicts; all 76 released guide files match their installed copies. The prior JAR and guide files are backed up under `C:/Users/impsh/curseforge/minecraft/Instances/Rackworks Tester/.automatons-release-backups/20261030-185550-913`.

# Previous release verification - 0.14.9

All **34 focused GameTests passed** on October 30, 2026. Compilation and reobfuscated packaging finished successfully. Coverage includes the 25 quarry-access, recovery, void and navigation regressions plus nine tests for floor-aligned ladder depth, legacy rung escape and item-preserving repairs across reload, the revised layout and old blueprint compatibility, rear-door routing and neighboring-field protection in all rotations, actual-motion courier dust, spherical 16-block burst damage and reserve accounting, and guard help calls with active-fight/recovery/ownership filtering and persistence.

Resource validation passed **292 JSON assets**, 65 texture dimensions, every profession mesh, and the **54-page handbook**, including 38 recipes, 48 item associations and 14 structure previews. The quarry materials and handbook preview come from the final schematic. The generated burst sound is 2.6 seconds, mono 48 kHz; decoded peak 0.9422, with no digital clipping.

The exact final packaged JAR was launched in a disposable copy of the installed mod set and an old Automatons Lab save. The night-time burst, full-radius sphere, held flash, fade, restored lighting, fence returns and rear door were captured. The audio engine started exactly one `guard_burst` event at volume 4 and pitch 1. The release packager requires a clean exit, no client ERROR entries, and an identical reviewed/released JAR hash. This scripted client check is not a manual settlement playthrough or a subjective listening check.

An earlier review-only sound listener queried volume before sound resolution and was corrected to observe the started audio source. Earlier test iterations corrected missing fixture metadata, an assertion about an outdoor navigation fixture, and the distinction between a building footprint and its reserved doorway. Final logs, seven screenshots, audio measurements and hashes are preserved under `F:/Minecraft/Automatons/verification/0.14.9`. No user save was edited by these checks.

Still untested: subjective loudness, live guard help traversal and runner foot animation in the user's settlement, full quarry construction/excavation, and extended multiplayer. This focused run does not supersede unrelated broader-suite failures recorded with 0.14.5. Installation status and backups are recorded separately in the release manifest and receipt.

# Previous release verification - 0.14.8

All **25 focused GameTests passed** on October 30, 2026: ten quarry-access tests plus fifteen quarry recovery, void detection and movement regressions. The tests exercise all professions and rotations, paused/foreign/saved/deleted projects, immediate registry replacement, full-body movement and pushes, actual bounded route segments around the pit, navigation probe destination retention, cached paths, emergency movement, shared roads, Machine passengers, loaded-worker recovery and item/charge/assignment preservation, and unloaded/no-exit behavior.

Compilation, packaging, 291 JSON assets and the 54-page handbook are validated by the versioned manifest and logs in `F:/Minecraft/Automatons/verification/0.14.8`. No manual playthrough, packaged-client visual movement, full quarry build/excavation or extended multiplayer check was performed for this patch. The 0.14.7 JourneyMap changes and their earlier verification are retained. Installation status and hashes are recorded separately in the release manifest; a successful build is not evidence of installation.

Earlier failed diagnostic runs exposed and resolved same-tick cache replacement and test fixture/partial-navigation assumptions; those logs remain under `build/`. These focused checks do not supersede the unrelated broader-suite failures documented with 0.14.5.

## Previous release verification - 0.11.2

On October 27, 2026, all **42 focused Courtyard/Shelter GameTests passed**. The disposable server saved every dimension and exited cleanly: `BUILD SUCCESSFUL in 3m 20s`. This was a focused regression run, not a new full-suite run. The earlier 0.10.1 full-suite result below remains historical.

Coverage includes every non-guard profession entering a house at dusk, holding shelter and resuming at dawn; recalled guards remaining outdoors; injured guard retaliation; entry/exit door closure and occupied doorways; Hunter cargo retention; live town grouping and ownership; Builder Shed master-list protection including saved courier orders; coordinated construction deliveries and late stock; physical routes in all courtyard rotations; generated dark-oak access; terrain, tank transfer/drop conservation and lower path surfaces. The new Lumber Yard is enclosed, reachable and has accessible storage in all four orientations. Existing saved Lumber Yard layouts retain their previous blueprint.

The test run caught and resolved two shelter problems: route searches performed before a newly spawned worker had ground navigation available could skip its nearest house, and top-half slab roofs were incorrectly treated as open sky. Earlier failed diagnostic logs remain under `build/`.

The master list contains **45 item types across all 18 packaged blueprints**, including preserved layouts. Its generated entries exactly match the runtime construction-cost union. The edited Lumber Yard Sponge schematic round-trips to the runtime JSON and changes only empty cells to existing oak planks plus one oak door. It adds 28 planks and one door.

The packaged client review `build/packaged-smoke/20261027-200031` completed **75 captures** and exited 0. Town Buildings, Guards and Errors were visually checked at small and normal window sizes. The final JAR's client classes and visual assets are byte-identical to the reviewed JAR; subsequent changes affect shelter search/roof recognition, diagnostics and a logistics comment. The package check confirms all **320 authored assets/data/structures** match the final JAR. All **five handbook installer tests** pass; `git diff --check` passes.

Installed in Rackworks Tester after the user confirmed Minecraft was closed, with a fresh process check. The installer updated 12 handbook files with no conflicting local edits. Exactly one Automatons JAR is installed. Its SHA256 is `9C5894805617D3ED1365093E0F98DCDA5A62239457CEF13974A693F1C9E83988`. The prior JAR and changed handbook files are backed up under `.automatons-release-backups/20261027-201517-462`. Player worlds were not modified. GitHub was deferred at the user's request.

Final logs: `build/release-0.11.2-tests.log`, `build/release-0.11.2-visual.log`, `build/release-0.11.2-install.log`. Runtime-only, extended multiplayer and broad third-party compatibility remain outside this focused verification.

## Previous release: 0.10.1

All **289 full regression tests passed** on October 27, 2026. The test server saved all dimensions and exited cleanly (BUILD SUCCESSFUL in 15m 54s). The focused worksite suite also passed **46/46 tests** with clean shutdown.

The added cases cover late delivery of materials into a Builder Shed, material stock split across multiple chests, full construction chests preserving incoming and returned cargo, assignment-only build lists, clearing the whole footprint before placement, physical clearing to 16 blocks with paid and recovered climbing blocks, preservation of existing structure and containers, usable Quarryton pickaxes and harvest tiers, recalled quarry workers reaching and staying at home, precise protected/reserved regions, and overlapping perimeters at different elevations. Existing mining, forestry, farming, crafting, ranching, logistics, combat, energy and machine regressions also pass.

Resource checks pass 232 JSON assets, 51 texture dimensions, 40 authored handbook pages, 34 live recipes, 42 item associations and seven structure previews. Five handbook installer tests pass. All ten supplied layouts remain unchanged and match their native cells and manifests.

The final model audit covers unassigned workers and all 13 professions: 1,735 exposed quads, no overlapping coplanar faces within an animated bone, no intersecting solids across articulated groups in the standing pose, retained base boots, and unchanged native atlas density. Guardington now has a one-unit neck gap, a 16-unit torso and an 11-by-11-by-10 head, retaining its 40-unit overall height. Packaged client review `build/packaged-smoke/20261027-133646` completed all 50 captures, passed the Builder GUI and current handbook checks, saved all dimensions and exited 0. Standing, angled and powered-down model views were inspected, along with the shared build list, full-chest Details dialog, green conflict outline and yellow perimeter after camera turns.

The final JAR matches all 304 authored resources. Its SHA256 is `1899AF6612516100FC3A6EDEF6C165D9A317DC73EE2E1A5DE8F54A81AB2B0C76`. Compared with the full server-tested JAR, every gameplay class and data resource is identical. Only the final client model class, its geometry/textures and the build timestamp changed. The exact final JAR was used in the completed client review; the comparison is recorded in `expansion-artifact-identity.log`.

Installed in Rackworks Tester at 13:42 on October 27, 2026, after the player saved and closed Minecraft. Exactly one Automatons JAR is installed, with the final reviewed SHA256 above. The installer updated three handbook files and found no conflicting local edits. The previous 0.10.0 JAR and changed guide files are preserved in `.automatons-release-backups/20261027-134238-765`. Player worlds were not modified.

Versioned release files are `F:/Minecraft/Automatons/releases/automatons-0.10.1.jar`, `automatons-0.10.1-source.zip` and `0.10.1-manifest.json`. Matching schematics, material bills and editable handbook are under `releases/0.10.1`; verification logs, installation receipt and all 50 client captures are under `verification/0.10.1`. The Git branch remains `codex/full-expansion`; master retains the pre-expansion checkpoint.

Multiplayer, long-duration and broad third-party compatibility testing remain manual. Use a fresh test world.

## Previous release: 0.10.0

All **277 full regression tests passed** at 10:48 on October 27, 2026. The focused expansion suite also passed all **44 tests**, including clean shutdown. The full server saved all dimensions and exited cleanly (BUILD SUCCESSFUL in 10m 50s).

Coverage includes physical ranch leading/gate closure/dispatch and real lead recovery after reload, guard spacing/recall/restoration, mage tower service in all four rotations, remote crafting with conserved fuel containers, linked-storage reassignment, fixed mining/quarrying, death recovery, resource conservation, existing professions, construction and machine behavior. Tests run in disposable worlds under build/gametest-redesign.

Resource checks pass 231 JSON assets, 51 texture dimensions, native geometry/UV validation, 40 authored handbook pages, 34 live recipes, 42 item associations and seven structure previews. Five handbook installer tests pass. All ten supplied layouts match their native cells and manifests. The JAR matches all 303 authored resource files.

Packaged client review build/packaged-smoke/20261027-103656 completed all 39 captures and compiled the current guide (41 runtime pages including its generated page). The Forge client exited 0 and saved all dimensions. The old wrapper subsequently returned 1 because Windows locked the disposable JAR during cleanup. Review evidence and the reviewed JAR remained intact; the wrapper now retains isolated review copies. No live instance or player worlds were changed by the review.

Earlier diagnostic failures are retained rather than hidden. The last broad run's two failures were fixed: an oversized rotated-layout test gallery exposed neighboring wood to the five-log forestry fixture; the gallery now stays within its own bounds and the exact five-log assertion remains. The rancher now physically collects real dispatched loot and its reusable lead beyond passive pickup range. The complete 277-test rerun passes both cases.

The client-reviewed and final server-tested JARs have identical classes and resources. Their only difference is Gradle's build timestamp in META-INF/MANIFEST.MF. Installation and archiving use the exact client-reviewed JAR; the comparison is recorded in expansion-artifact-identity.log.

Multiplayer, long-duration and broad third-party compatibility testing remain manual. Use a fresh test world.

Installed in Rackworks Tester at 10:50 on October 27. Exactly one Automatons JAR is installed, with SHA256 50FC9D48A292C3443211DF564E875E85178D8CBCA484021C46E9F877F872890A. The installer updated 33 handbook files, enabled the pack and reported no conflicting local edits. The previous 0.9.1 JAR and changed guide files are preserved in .automatons-release-backups/20261027-105036-474. Player worlds were not modified.

Versioned release files are under F:/Minecraft/Automatons/releases: automatons-0.10.0.jar, automatons-0.10.0-source.zip and 0.10.0-manifest.json. Matching schematics, material bills and the editable guide are in releases/0.10.0. Logs, artifact identity checks, installation receipt and all 39 client captures are retained in verification/0.10.0. Source and final documentation are on GitHub branch codex/full-expansion; master remains the pre-expansion checkpoint a70c39c.
