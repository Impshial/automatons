---
navigation:
  title: "Worker Care and Inventory"
  parent: "network/index.md"
  position: 3
  icon: "automatons:automaton"
item_ids:
  - "automatons:automaton"
  - "automatons:gravestone"
---

# Looking After Your Automatons

Opening one leaf of a matching wooden double door opens both. Workers hold both leaves until the doorway is clear.

Right-click one of your Automatons to open **Status** and **Inventory**. Status shows a small worker preview, their profession, **Home worksite**, health, **Charge** and current task. A Builder’s **Project** is shown separately from their home worksite. **Build List** is available only while a construction project is assigned. Use **Rename…** to change their name or **Change Home…** to bind them to an eligible nearby home Pedestal. To check the whole network, open **Town** at the home Pedestal.

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:0,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

When ready to greet, an Automaton has a 25% chance to wave to a passing Automaton and a 50% chance to wave to a nearby player. Other Automatons wave back. After a wave, each Automaton waits 45–90 seconds before greeting again.

## Equipment and cargo

Ordinary Automatons have **three equipment slots** and **nine cargo slots**. Runners have **eighteen cargo slots**. The **Equipment** and **Cargo** headings sit above their slots; **Your Inventory** is separate below. Put tools in equipment slots and supplies in cargo or the worksite's chests.

To change a worker's profession, assign them to a different configured Totem. If their old equipment will not fit in cargo or nearby storage, make room before reassigning them. Guardians always remain guards; Operators are assigned to Machines.

Workers assigned to unfinished workplaces wait beside their construction site, clear of the building footprint, rather than returning to the home Pedestal. Night shelter and danger still take priority.

## Recharging

An Automaton starts with **400 charge points** and uses **two points per minute** while loaded. That's 40 points over a full Minecraft day. Sleeping through the night does not charge them for the skipped time.

At **four points or less**, they stop work and return for a full Luminall Bottle. A bottle restores **250 points**; any excess is wasted.

At zero charge, they stop moving and their eyes go dark. Right-click them with a full Luminall Bottle to restart them.

A resident resting inside their own completed house recovers **0.1 charge per second** at normal server speed, up to their current capacity. Walking home, taking shelter in another building and skipping the night add no charge. With Jade installed, look at a worker to see current and maximum charge.

**Charge and health are separate.** Bottles restore energy. A [Wizard](../professions/luminariton.md) heals damage.

<a name="shelter" />
## Night and storm shelter

At dusk or during a thunderstorm, workers stop their jobs and head into an enclosed building. They resume once it is daytime, the thunderstorm has ended and the area is safe. Ordinary rain does not stop work. They do not need beds.

Provide a roof, walls, an accessible wooden door and room to stand inside. Workers can use completed worksite buildings or nearby player-built houses. A tree canopy is not a shelter.

At sunset, residents return to their assigned [house](totems.md). Each uses a separate resting spot and resumes their ordinary schedule at sunrise. An attacked worker first seeks the nearest reachable completed building on their network. A house can shelter a visitor even when both resident places are filled.

They close doors after entering and leaving, allowing nearby Automatons through before closing the doorway. While sheltering, they keep doors closed when hostile mobs are waiting outside. If a hostile gets inside, workers leave for another reachable shelter and avoid the invaded house while it remains unsafe.

**Guardians stay outdoors**, including at dusk, during storms and when called home. Keep outdoor routes wide enough for them to patrol.

## Danger and recovery

When a Creeper spots an Automaton, the Automaton calls for help and sprints for shelter, even if the Creeper is pursuing someone else. Workers use nearby buildings. Guardians use a Guard Tower. If a shelter is unavailable, the Automaton tries to move away.

Zombies, Skeletons, Spiders and Cave Spiders can attack workers during the day too. Workers can take shelter when threatened. Taking damage from a mob immediately sends a Help call to available [Guardians](../professions/guardington.md) on the same Pedestal Network, including when the attacker comes from another mod.

When an Automaton dies, look for a gravestone and recovery chest. The chest contains their tools, cargo, installed upgrade modules and **three to five body parts**, with a small chance of recovering all six. The torso always survives. Use the surviving parts to help assemble a replacement.

To move a worker safely, use the Wand's **Wrench** mode to [pack them](wand.md). Their name, home, profession and charge are preserved, but their tools and cargo drop separately. Pick those up before leaving.

Automatons prefer a dry route, including bridges and longer routes along the bank. They consider crossing water when the pathfinder cannot reach the destination on dry ground.

## Things they pick up along the way

Most workers collect nearby dropped items when they have room. Guardians collect only arrows and never unload cargo on patrol. Workers that gather flowers pick them within two blocks of their route, except flowers in protected Collector gardens. They leave flowers alone while fighting, fleeing or climbing.

Automatons share door access. A used door stays open for at least two seconds after the most recent worker passes, and closes only when the doorway and approaching route are clear.

## Appearance

Use [Character Designer](character-designer.md) for pending body and eye choices at the Pedestal, or uniform colors and accessories on an assigned ordinary worker.

The recovery chest is placed in two empty blocks above stable ground, with the gravestone on its lid. Existing terrain is preserved. If no safe space is available nearby, the belongings remain in recovery storage until placement can be retried. The chest opens with the gravestone in place, and the gravestone mines like ordinary stone.

After a daytime death, the surviving Automatons from that home pedestal visit the grave. After a nighttime death, they visit the next morning. Each chooses a reachable place near the grave, faces it, bows its head and closes its eyes for 500 game ticks (about 25 real seconds at normal speed). Each resumes work independently. Test speed settings do not shorten this wait. Breaking the gravestone cancels all pending and active visits immediately.

Only one funeral runs at a time per town. Later deaths queue until the current visitors have finished and the bagpipes have ended. The first bow starts one positional 40-second bagpipe recording at the grave. Later arrivals do not restart it. The recording continues after workers finish their own silence and fades during its last five seconds. Removing the gravestone stops its recording and releases the next queued funeral.
