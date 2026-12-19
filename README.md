# Automatons â€” Minecraft 1.20.1 / Forge
Automatons **0.23.4** is a Luminancy add-on for new worlds. Both client and server require Luminancy 0.5.0 or later for Minecraft 1.20.1 and GuideME 20.1.15. Luminancy provides Lumite, wand Lumina, infusion, Luminall storage and Lumina Lanterns. The Automaton Pedestal and Torso belong to Automatons.

To build with JDK 17, run `.\gradlew.bat clean build publishToMavenLocal` in Luminancy 0.5.0 first. Then run `.\gradlew.bat clean build` here. ForgeGradle resolves `dev.luminancy:luminancy:0.5.0` from local Maven and remaps it for development. Install both production JARs. A sibling `Luminancy` checkout supplies the build version automatically for the same Minecraft release. For every Luminancy release, publish the new build locally and run `.\gradlew.bat clean build -Pluminancy_version=<version>` here against that release. Check both mods together before delivery. Keep the dependency range open above the minimum supported version.

## Release history

Version 0.21.16 bundles the handbook, adds Hunterton wildlife replenishment, a building Recharger, a Lumina Lantern and five Polished Deepslate tools, reduces Machine costs and expands the Totem chooser to three columns.

Version 0.21.15 halves Lumina from all plant sources for Collectors and player harvesting.

Version 0.21.14 gives Automatons a 25% chance to wave to a passing Automaton and a 50% chance to wave to a nearby player.

Version 0.21.13 makes Automatons run for shelter when a Creeper spots them and restores the closing sound for the Quarry elevator gates.

Version 0.21.9 increases how often passing Automatons wave to each other and greet nearby players.

Version 0.21.8 adds network build lists to the Builder’s Workshop settings. The Pedestal Hall roof uses four Cut Copper blocks and sixteen Cut Copper Stairs. Players and nearby listeners hear one open or close sound when a player or worker operates paired wooden doors.

Version 0.21.7 lets you choose which project a Builder works on and fixes repeated return trips while waiting for materials. JourneyMap shows the visible Pedestal perimeter in yellow on the minimap and fullscreen map.

Version 0.21.6 shows nearby building footprints and the Pedestal perimeter in yellow while a Totem is selected in the hotbar. Switch slots or place the Totem to hide the lines.

Version 0.21.5 removes Ore Regen, its command and its JourneyMap coverage overlay. Lumite still generates in new Overworld terrain.

Version 0.21.4 made Infusing Pedestal particles travel from the player, Wizard, Collector or Tank supplying each shard.

Version 0.21.3 fixed shards turning black on the Infusing Pedestal as they approach full charge.

Version 0.21.2 added occasional waves between passing Automatons and greetings for nearby players.

Version 0.21.1 added the Pedestal Hall, 17 × 17 chunk territories, Landscaper path lights, paired wooden doors for players and Wizard garden bone meal. Worker screens use the new profession titles. Ordinary Automatons have five eye styles.

Each Crafter totals ingredients across its assigned jobs. Runners collect requested goods first, then use spare cargo slots for other eligible goods. Landscapers keep the supplies in their chests. The Requests screen has personal and global tabs.

Workers prefer dry routes and open and close paired wooden doors together. Crafters and Landscapers wait inside their workshops. Lumberjacks clear overhead foliage while climbing. Quarry Miners seal nearby water through walls and collect exposed perimeter ore. Guards collect equipment from their Guard Towers, pick up loose arrows and resume their patrol after leaving the tower. Use `/automatons tphere <name>` to bring a loaded worker to your position.

Version **0.20.16** lets Builders load their share of the available construction materials in one chest visit and use all cargo slots for large builds.

Version **0.20.15** adds cave and fluid lining around the quarry elevator shaft and beneath its bottom stop. Assigned Quarrytons also repair openings in existing shafts.

Version **0.20.14** temporarily disables the Lumina Campfire, Lumina Lantern, Lumina Lamp, Lumina Ember, Ashwisp and its spawn egg.

Version **0.20.13** lets additional Landscapers pave unfinished rows of the first Landscaper's saved plan. Between building connections, they gather wildflowers and plant them along completed paths.

Version **0.20.12** saves a village-wide path plan before Landscapers start paving. New buildings get a branch to a saved path. Idle Landscapers plant supplied flowers beside completed paths.

Version **0.20.11** speeds up Landscaper paving and gives assigned paths priority over new surveys. Newly placed houses and worksites embed their Totems in the rear wall. Existing projects keep their original layouts.

Version **0.20.10** lets Quarrytons fill an exposed cave floor from the uncut ledge above it.

Version **0.20.9** fixes Landscapers stalling on dirt paths and placing two stairs in line at downhill turns.

Version **0.20.8** keeps Lumbertons on a climbing pillar while they can reach more wood. Landscapers try another approach when a path is blocked.

Version **0.20.7** excludes bees and fish from Hunterton hunts and clears saved hunts for either.

Version **0.20.6** seals flowing fluid at quarry and elevator inlets. Runners collect finished workshop goods and take workshop supplies only for active requests. Hunters can hunt bees and fish within their usual range. Network Requests displays quantity signs and destination arrows correctly.

Version **0.20.5** removes automatic bottle orders from houses and clears old house orders when the delivery network refreshes.

Version **0.20.4** shows each building's name and icon at the top of its Totem menu. Houses show their design and residents. Build List closes when construction finishes. Farms, Lumber Yards, Mines and Quarries can show their work range.

Version **0.20.3** adds terrain-following yellow range outlines, a filled Creative Luminall Tank item, log climbing for Lumbertons, improved scooter steering, and quarry fluid lining. Quarry workers on the surface walk home at night, including from low ground outside the fence. The quarry kit includes a framed stone pickaxe.

Version **0.20.2** lets players call the quarry elevator from a 2×2 area outside either landing.

Version **0.20.1** shows a brief guide reminder when you create a Pedestal network. The building chooser reads A–Z across each row, with Bridge and House in the final row. The Builder’s Workshop no longer requires the two cobblestone window sills.

Version **0.20.0** adds eight Totem house designs. Each completed house accommodates two workers from its Pedestal network. Residents go home at sunset and recover 0.1 charge per second while resting there. With Jade installed, looking at an Automaton shows its current and maximum charge.

Version **0.19.4** makes the building choice permanent for each placed Totem. To give a worker a different job, assign it to another worksite.

Version **0.19.3** checks for fluids before placing a Quarry. The pit and its fence perimeter must be dry at ground level and one block above and below it.

Version **0.19.2** fixes Builders stalling on Infirmary beds when they need supplies. New Infirmaries pivot around the Totem in the center of the back wall. Existing projects keep their original layout.

Version **0.19.1** starts a new Totem's building preview facing away from the player. Press **R** to rotate it before confirming.

Version **0.19.0** adds the Healerton and Infirmary. Assign an ordinary worker to a completed Infirmary to treat patients and brew healing potions. The two double chests hold medical supplies. The Infirmary protects a reserve of nine finished potions per strength. See the [implementation and verification report](docs/0.19.0-HEALERTON.md).

Version **0.18.10** fixes warehouse access where a Lumber Yard work area overlaps the building. Guards ignore phantoms unless personally targeted or attacked. See [changes and verification](docs/0.18.10-RUNNER-ACCESS.md).

Version **0.18.9** adds indoor Runner waiting, storm shelter and evacuation, immediate guard Help response, complete guard loadouts, fourteen warehouse double chests, blocked-scooter recovery, overlapping entrance-corridor support and reduced guard pathfinding overhead. See [changes and verification](docs/0.18.9-SHELTER-AND-SCOOTERS.md).

Version **0.18.7** lets older warehouses use the added chest tier, fixes long bridge supply-return routes, and removes completed bridge Totems and construction records after supply cleanup. Finished bridges are ordinary world blocks.

Version **0.18.6** fixes funeral queues blocked by clock resets. Nighttime visits become eligible at daylight and retain that eligibility across later nights and reloads.

Version **0.18.5** restores patrol when no Guard Tower is reachable and fixes Lumberton access to elevated logs, blocked-tree retries, and acacia trunk recognition.

Version **0.18.4** fixes completed-building repair checks, concurrent Runner jobs, doorway navigation, stranded elevator passengers, and unreachable guard targets. Bridges follow endpoints in any horizontal direction and can cross water or dry terrain. New warehouses contain twelve double chests. Quarries stop above bedrock and recall their workers. Includes the 0.18.3 funeral queue and positional bagpipe recording.

Version **0.10.0** expands the existing six professions to thirteen. It adds Hunterton, Crafterton, Fisherton, Rancherton, Quarryton, Luminariton and the armored Guardington, using the supplied building schematics. Runnerton is the courier's current name.

This is a fresh-world prerelease. Use Java 17, Forge 47.4.10 and GuideME 20.1.15, with matching mod versions on client and server. JEI 15.56.0.205 and JER 1.4.0.247 are optional client integrations.

The handbook is included in the mod JAR. If an enabled older Automatons-Guide pack masks new pages, back up the pack and disable it in Resource Packs.

## Getting started
1. Craft the Handbook from a book and any plank. Mine Lumite, collect Lumina from eligible vegetation, and infuse shards at the Infusing Pedestal. Each shard costs 50 Lumina; four infused shards around an Empty Core make a Lumina Core.
2. Craft a home Automaton Pedestal, Wand, Totem and six ordinary body components. Preview and approve the Pedestal Hall, then assemble one head, one torso, two arms and two legs at the home Pedestal.
3. Deploy the worker. Place a Totem inside your Pedestal’s 17 × 17 chunk territory and configure it as **Builder**, then assign the worker with the Wand. Assignment automatically makes it a Builder. Equip its Hammer.
4. Supply reachable chests outside the planned footprint. **Build List** shows actual material requirements. Builders can start with partial stock. They finish the first Builder’s Workshop before starting the Pedestal Hall.
5. Configure additional Totems and assign ordinary workers. Each site accepts six production workers and automatically selects their profession. Supply appropriate tools and consumables. Direct Machine assignment selects Operator.
6. Keep Luminall bottles available. Workers start with 400 operating points and spend two per 1,200 loaded ticks. At four points they seek a refill; at zero they stop. One full 250 mB bottle restores 250 points and returns glass.

Guardians require six matching armored components. They have a permanent profession and a separate assignment roster.

## Professions
| Profession | Work |
| --- | --- |
| Lumberjack | Shared forestry, fallen timber and replanting |
| Tunnel Miner | Fixed strip-mine levels and underground depots |
| Farmer | Shared fields with three crop selectors |
| Runner | Physical network deliveries and output collection |
| Builder | Supplied blueprints, repairs and construction |
| Operator | Physically boards and operates a Machine |
| Hunter | Hunts eligible adult wild animals |
| Crafter | Crafting dependencies and actual furnace processing |
| Fisher | Reserved dock positions and ordinary fishing loot |
| Rancher | Protected livestock, breeding, shearing, eggs and milk |
| Quarry Miner | 15Ã—15 excavation with a shared elevator |
| Wizard | Non-tree planting, bottles, infusion and healing |
| Guardian | Surface patrols with an armored body |
| Healer | Field treatment and healing potions |
| Landscaper | Village path planning, bridges and roadside flowers |

## Guides and development
See [network setup](docs/THE_NETWORK.md), [mining and quarrying](docs/MININGTON.md), [couriers](docs/RUNNERTON.md), [Luminall](docs/LUMINALL.md), [Machine controls](docs/MACHINE.md), [limits](docs/LIMITS.md), [balance](docs/BALANCE.md) and [verification](docs/VERIFICATION.md).

The complete handbook ships in the Automatons JAR. GuideME 20.1.15 is required. See [handbook authoring and older packs](docs/HANDBOOK-AUTHORING.md).

`tools/test_release.ps1` builds and runs the full Forge GameTest suite; `-Expansion` selects expansion tests and `-Village` includes the village equipment, hunting, housing and Machine suites. Tests use disposable worlds under `build/gametest-redesign`. Also run `validate_assets.py`, `validate_handbook.py` and `verify_machine_package.py` from `tools`.

The build output is `build/libs/automatons-0.21.16.jar`. Close Minecraft before installation. `tools/install_test_instance.ps1` targets Rackworks Tester, backs up the previous JAR, and verifies the copied hash. Versioned distributions use `F:/Minecraft/Automatons/releases`. Consult verification for the actual release status.

The original schematic bundle is preserved under `reference/schematics-2026-10-27/Automatons-Schematics`. `tools/import_expansion.py` verifies and imports its ten native layouts, matching exports, metadata and material bills.

See `docs/0.18.4-SETTLEMENT-FIXES.md` for changes and verification. Earlier versioned releases and evidence remain available separately.
