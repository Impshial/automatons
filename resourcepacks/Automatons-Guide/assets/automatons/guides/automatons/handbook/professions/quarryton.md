---
navigation:
  title: "Quarry Miner"
  parent: "professions/index.md"
  position: 11
  icon: "minecraft:diamond_pickaxe"
---

# Quarry Miner

Quarry Miners excavate a **15Ã—15 pit**, one complete layer at a time. Use the Totem's **Settings** to choose a bottom height, or choose **Dig to Bottom**. The entire quarry stops above the highest bedrock beneath the pit or elevator shaft, preserving at least three intact block layers above it. All assigned Quarry Miners return to their Totem. This completion persists after reloading; it cannot be restarted by adding blocks to the pit.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:11,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{quarryton:{helmet:'rust',apron:'denim',band:'cream',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

Rows alternate direction, so each row starts at the end of the previous row. Colleagues reserve separate rows. If another worker occupies a mining position, they choose another available cell. When no alternative remains, they ask the colleague to move to safe footing; the occupied block is left intact. The fenced pit has a shared elevator beside the surface building.

## Before digging

Let a Builder finish the surface site. Supply a **usable pickaxe**, **torches** and filler blocks such as cobblestone or dirt.

Supplies can go in any of the shack's eight double chests, including the upper chests and either half. Materials may be split between chests. Workers skip spare tools of types they already carry and continue to the chests containing missing supplies.

A Quarry Miner will not start without a pickaxe. Workers collect both a pickaxe and a shovel when available, and return for replacements when either breaks. A supplied shovel is used for soil; pickaxes are used for pickaxe blocks. Without a shovel they may use their pickaxe on soil while requesting a shovel from the Network. A shovel cannot replace the required pickaxe. Harder blocks need the appropriate pickaxe tier; keep replacements available when tools break.

## Access and safety

**Only Quarry Miners may enter the fenced excavation or its access shaft.** Builders, Guards, Runners and every other profession stay outside, including during combat, emergencies, recalls and deliveries. This applies while construction is unfinished or paused too. The surface hut and storage remain accessible; Builders construct from their supply-chest position outside the site.

If an older save leaves another worker trapped inside, it is moved to safe, loaded ground outside the fence with its inventory, charge and assignment preserved. If no safe exit exists, clear supported ground with headroom outside the fence; recovery retries every five seconds.

The Builder constructs the elevator housing and its six-plank platform as part of the quarry. Up to four players and Quarry Miners share the platform. Workers board at the side entrance above ground and leave toward the pit below. Quarry Miners operate it automatically; players use the configurable **Quarry elevator** key (default **V**).

Workers inside the pit call the elevator from the lower waiting area to return for supplies or shelter. At night, a housed Quarry Miner already outside the pit walks home directly, even on ground below the upper dock or when excavation has paused. Arriving riders leave first. After drop-off the platform returns to the upper dock, taking waiting upward passengers when space is available. Overflow waits on solid ground.

If terrain has been cleared below the saved mining layer, a miner on a supported floor served by the elevator stays in the quarry. **Checking cleared quarry layer** means it is checking those unfinished cells before continuing to solid ground. It does not need another downward ride.

If recall or a storage trip interrupts mining just after the elevator entrance is lowered, available miners finish the required elevator excavation before boarding. Normal tools and drop accounting still apply.

A partially excavated layer can have floor cells one block apart in height. Workers already on that layer continue quarrying without taking an unnecessary elevator trip. To board for a return trip, they step onto a clear landing at the platform's walking height first. Unmined blocks are not valid waiting positions at the lower height. Workers walk around or step over remaining terrain to reach an actual entrance before boarding.

When a boarding approach reaches a lower floor, the closest eligible Quarry Miner clears any remaining block in the other entrance lane and the full six-cell platform footprint to that surface. Those blocks produce normal drops and use the worker's tools. The next stop becomes available only when all six cells and the walk-on landing are clear. Interrupted excavation resumes from the remaining cells. Travel and passenger positions are saved.

Keep both entrances and the shaft clear. **Elevator landing blocked** means the approach needs solid footing and headroom. **Elevator travel blocked** means something obstructs the moving deck or its passengers. A blocked extension leaves the previous stop available. Shaft excavation does not require the elevator to return to the top first. If the deck arrives one block above supported quarry ground, riders step down and the empty elevator returns to the top. Quarry Miners stop at dusk and retreat from attacks using the elevator; Guards remain outside the pit.

## Cave floors and walls

After clearing a cell, a Quarry Miner fills air immediately beneath it with one carried Cobblestone, or Dirt if no Cobblestone is available. It can stand on the uncut ledge beside the opening to lay the floor. Solid ground needs no filler. The cave and any water farther below stay in place until excavation reaches them.

When water, lava or another fluid is exposed in the pit or its floor, workers plug it with carried filler. Fluid beneath a solid floor waits until the covering layer is mined. Workers seal openings in the wall with Cobblestone or Dirt and leave the deposit beyond the wall in place. Quarries saved with the old outside-fluid warning resume automatically.

At the pit boundary, the worker also fills air directly outside that cell at the current layer height. Existing rock stays in place. The four diagonal corner blocks are omitted, and elevator entrances and access routes remain clear. The next layer can mine the temporary floor normally; the outside walls remain.

A cell is complete when its floor and required wall blocks are ready. After restocking or reloading, the worker checks those blocks and finishes any missing placement. **Needs cobblestone or dirt** means the next patch needs material. Supplies may be split between any of the quarry chests. Other workers can continue on their own cells.

Old automatic **Void detected** pauses clear when the quarry loads, preserving its layer and completed cells. Deliberate pauses stay paused. Water, lava, protected blocks and unsafe access still use their existing safety checks.

The Settings button shows **Pause Excavation** while active, **Resume Excavation** after a player pause, or **Clear Warning & Resume** after a warning stops excavation. Resuming clears the old reason; any unresolved problem is reported again. The Overview work toggle is separate.

## Cargo

Quarry Miners have twice the configured base cargo capacity: **18 slots** at the default of nine, separate from their three equipment slots. A base of six gives 12 cargo slots. Existing workers gain the added space when loaded. Workers use both rows before unloading, and compatible partial stacks remain usable even when every slot is occupied.

If all drops from the next block will not fit, the worker leaves it intact, unloads output from both rows, and returns to finish the cut. Reassignment to a smaller inventory cannot discard overflow.

They place spaced torches on permanent outside walls as they descend, instead of covering temporary floors with lights. Old floor torches are recovered when they obstruct excavation. Keep torches stocked.

Supply messages name the missing pickaxe or materials and quantities. When a Runner belongs to the network, Quarry Miners request supplies and use their own storage instead of visiting another building. **Details** explains a blocking shortage.

[Mining problems](../troubleshooting.md#mine) Â· [Tunnel Miner strip mines](minington.md)

<a name="generated-building-link-start" />

[Building preview and material costs: Quarry](../worksites/quarry.md#building-materials)

<a name="generated-building-link-end" />

## Outfit colors

Helmet paint, apron, goggle band and boots vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)

## Riding the elevator

To call the platform, stand in the **2×2 area** just outside either entrance and press **V** (default). The upper entrance opens to the side of the building. The lower entrance opens into the pit. Both call areas are two blocks wide and extend two blocks out from the shaft. On the platform, the same key starts a trip to the other dock after a short boarding window. The prompt shows your current key binding. You can ride while Quarry Miners continue mining or when no worker is present.

The two oak gates are included in the Builder's material bill. They travel with the deck, stay closed above and during travel, and open at the flush lower landing. Keep the threshold clear before ascending. The gate-opening sound plays once per opening.

## Existing quarry upgrade in 0.17.0

On the first world opening in this version, existing completed elevator quarries receive a saved Builder upgrade job. Their Quarry Miners return once to safe space beside the linked Pedestal, retaining tools, cargo, charge and assignment. Supply **two Oak Fence Gates** in Builder storage. A Builder visits the quarry, installs the gates and clears the necessary six-cell shaft footprint so the bottom deck is flush with the actual pit floor. Existing matching gates are reused.

The world-wide discovery runs once. Unfinished work survives saves and resumes without repeating the recall or charging again for installed gates. Missing materials, protected ground, blocked approaches and unloaded areas report a waiting reason. Tunnel Miner ladders are unchanged.

Quarry Miners can mine ordinary fill placed by the player inside the pit or elevator excavation: Cobblestone, Dirt, Cobbled Deepslate, Deepslate, Tuff, Andesite, Diorite, Granite and Stone. Registered building structures, containers, protected areas and reserved access supports remain excluded. Tunnel Miner rules are unchanged.

When clearing a row, workers prefer supported footing beside it. They use the existing walking routes and move aside if the next block is under their feet, rather than repeatedly advancing along the top of the row and turning back.

Workers trace incoming water, lava and other fluids to their source inside the excavation or seal the inlet where it enters the pit or elevator shaft. Once the flow is contained, they clear temporary plugs from the shaft.

Quarry Miners check the two sides, back wall and underside of the elevator shaft for cave air and fluids. Each opening takes one Cobblestone, or one Dirt when Cobblestone runs out. The walls stay in place as the elevator descends. Quarry Miners can repair an older shaft from the landing or while riding the elevator.

## Blocks added to cleared levels

Quarry Miners recheck the pit once per second and before advancing to another layer. Blocks added to already cleared levels are mined from the highest level down before deeper work resumes. This includes blocks placed by players, commands, falling material or other mods, and works after reloading or reaching the selected bottom height, unless the quarry has completed at its bedrock safety limit. Workers retain their layer progress.

Ordinary placed blocks inside the pit, including stone, planks and logs, can be mined. Registered buildings, containers, machines, protected areas and reserved access supports remain protected; bedrock remains unbreakable. Normal tool requirements, access, mining time and drops still apply.

## Temporary climbing blocks

Quarry Miners can use carried Cobblestone to reach high blocks inside the quarry pit. They jump and place real blocks beneath themselves, then recover those supports after mining. Climbing requires enough Cobblestone and a pickaxe for recovery. Temporary supports remain reserved while in use, including after a reload. Ordinary walking still cannot enter an empty elevator shaft.

Quarry cleanup ignores standing and wall torches, including Soul and Redstone Torches. Torches can still drop if their supporting block is mined.

See [Testing Commands](../testing.md) for collective and named speed controls and teleporting a worker to its totem.
