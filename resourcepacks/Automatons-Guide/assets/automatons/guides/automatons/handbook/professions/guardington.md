---
navigation:
  title: "Guardian"
  parent: "professions/index.md"
  position: 13
  icon: "minecraft:iron_chestplate"
---

# Guardian

Guardians protect your workers. Assemble one at the home Pedestal using a complete set of [armored body parts](../items/components.md).

<a name="generated-automaton-model-start" />

<GameScene zoom="2.7" interactive={true}>
  <Entity id="automatons:guardington" rotationY="180" data="{Job:13,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{guardington:{cloth:'cream',markings:'cream',trim:'cream'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

They have **40 hearts (80 HP)**, **six armor shields** and a body **2.5 blocks tall and 1.4 blocks wide**. Allow room for them to patrol; they cannot use ordinary doorways like smaller workers.

## Equipment

Guards seek **one sword, one bow and up to 32 arrows**, along with full Luminall Bottles. They check every eligible Guard Tower in their own Network and physically collect missing equipment, including replacements after breakage or ammunition use. The sword and bow are checked independently; owning one does not suppress a request for the other. Runners leave arrows in Guard Tower storage. Guards pick up dropped arrows and recoverable arrows stuck in blocks. They leave other drops and wildflowers in place and keep what they carry while on duty.

Their armored body supplies their base protection. A guard without a usable weapon can fight with its fists. Missing equipment does not stop ordinary patrols when no stocked tower is available.

Guards shoot only within **16 blocks**, with a clear predicted arrow trajectory. If the arrow would fall short or hit terrain first, they approach the target instead of spending ammunition.

## Patrols

Use the Guardian's controls to protect one Totem or patrol a circuit between sites. After a tower visit, guards leave through the tower door and resume their assigned patrol. Guards have their own roster and do not use a Totem's six worker places.

If a Creeper spots a Guardian, the Guardian breaks off combat and runs to a Guard Tower. If no tower is accessible, the Guardian tries to put distance between itself and the Creeper.

Guardians fight hostile mobs, including supported modded hostiles. They also defend against mobs targeting players or Automatons and mobs that recently hurt a player. When a mob attacks a guard, the guard immediately switches its target to that attacker, even if the mob is absent from the hostile categories. Self-defense takes priority over a previous opponent or a recovery visit, subject to charge, attack range and weapon cooldowns.

When any Automaton is attacked by a mob, it immediately calls every available, loaded guard in the same owner's Network to help. Guards already fighting keep their opponent; guards in emergency recovery, without charge, packed, or paused do not join. Responders pursue the attacker using the usual safe outdoor routes and quarry restrictions, including attackers from mods that are not classified as hostile. Calls survive reloads while the attacker remains available, expire after a minute without renewal, and end when the attacker dies or unloads.

Guards ignore enemies they cannot reach with a complete walking route or attack from their current position. They choose another reachable threat or resume patrol. Blocked routes are checked again, so opening access allows a guard to engage.

Their eyes turn **red during combat** and return to normal afterward. Black eyes mean they have run out of charge.

**Guardians normally stay outdoors**, including at dusk. A completed [Guard Tower](../worksites/guard-tower.md) on their own Pedestal Network is the exception during recovery. Patrols avoid indoor spaces, underground mines, quarry pits and the Wizard's raised workshop.

When you **Call All Home**, guards patrol outside around the Pedestal and defend the area within **ten blocks**. **Resume Work** returns them to their previous patrol. Multiple guards spread out along their route.

If a route is blocked, a guard tries another way and may clear natural obstacles outside protected land and buildings. Leave wide openings along patrol routes so they have room to pass. Clear, level travel is smoothed between path nodes to avoid repeated left/right zigzags; full-body collision, floor support and restricted-area checks still apply. Idle glances pause while guards travel or fight. Guards can step onto a one-block rise, including when leaving a shallow hole.
## Emergency Lumina burst

Armor becomes more purple as health falls and returns toward its normal color as the guard heals. After surviving a hit that crosses down to **three hearts or less**, an armed emergency ability releases a sphere of light up to **16 blocks** away (32 blocks across).

The guard spends operating charge above a **5% reserve**: with a 400-point capacity, it retains twenty Lumina. Every Lumina actually spent gives **0.15 health points of base damage** before normal damage reduction. Spending 380 Lumina gives 57 health points (28.5 hearts); spending 80 gives 12 health points (six hearts). Hostile targets inside the sphere are hit once and pushed outward. Players, friendly workers and friendly animals are excluded; blocks and dropped items are unaffected.

A spherical cloud of 384 glowing white-purple motes and twelve runes reaches full size in six ticks, starts fading after eight ticks (0.4 seconds), and disappears at 24 ticks (1.2 seconds). A luminous white ring expands three chunks (48 blocks) outward in 0.9 seconds and fades away by 1.3 seconds. This ring is visual; damage still reaches 16 blocks. Twelve glowing runes drift outward and fade by 36 ticks; short-lived purple sparks follow the expanding wave. The nearby scene flash lasts two seconds and respects Minecraft's lightning-flash setting. A deep magical rush with low irregular crackle plays once at volume 4 with normal distance attenuation; the Hostile Creatures and Master volume controls apply. Particle settings are respected, with a shared cap of 24 new sparks per tick and eight simultaneous bursts.

The guard immediately retreats toward an available Guard Tower, or uses outdoor safety, bottles and Wizard healing when no tower is available. Retreat overrides routine pursuit, patrol and recall. A fresh direct attack interrupts recovery while the guard has enough charge to fight. If it has no charge above the reserve it retreats without a burst. A fatal hit remains fatal.

If no Guard Tower can be reached, guards resume patrol after immediate retreat and available healing. They do not wait indefinitely for a tower. Emergency recovery remains active until its rearm thresholds are met.

Recovery survives reloads. Both health and operating charge must reach **50%** before the ability rearms. Rearming does not fire another burst: another downward crossing caused by damage is required.

## Outfit colors

Cloth panels, shoulder markings and helmet trim vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)

Guards ignore phantoms unless a phantom targets or attacks that guard. Help calls about a phantom do not recruit other guards.

During normal combat, Guards keep their target and take a direct safe route toward it. Aiming or striking cancels leftover movement from patrols or supply trips. Emergency burst still triggers on qualifying hits; guards continue to stay out of quarry pits and ordinary buildings.

<a name="generated-building-link-start" />

[Building preview and material costs: Guard Tower](../worksites/guard-tower.md#building-materials)

<a name="generated-building-link-end" />

## Guard Tower recovery

At **20 HP or below**, a guard stops fighting and seeks a reachable completed Guard Tower on its own Network. A surviving hit crossing **6 HP** can still trigger its emergency burst while retreating. The ability rearms at **40 HP and 200 Lumina**; the tower visit continues until **60 HP and 200 Lumina** are both reached.

Routine visits also cover low operating charge and out-of-combat health at half maximum or below. Guards enter through the two-wide, three-high Guard Door, withdraw real supplies from the double chest and drink them. Healing restores four HP; Strong Healing restores eight. A full Luminall bottle restores up to 250 Lumina. Each drink takes 32 ticks and returns one glass bottle. Interrupted visits and drinking progress survive reloads.

Multiple towers and guards can share the Network. Keep healing potions and full Luminall bottles in tower storage. Runners request **ten healing potions and one full Luminall bottle per deployed Network guard**, with a minimum of one guardÃ¢â‚¬â„¢s stock. During recovery, guards can also heal automatically from their operating charge: **five Lumina per health point**, up to **one HP every second**, stopping at **60 HP**. Healing never spends the last **20 Lumina**. Partial healing spends only the corresponding charge; cancelled healing costs nothing. An available tower takes priority over outdoor recovery. Without an available tower, safe recovery may use carried supplies, charge or Wizard healing. Guard assignments, patrol circuits and recall orders remain unchanged.
