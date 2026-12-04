# Runnerton rescue, monster targeting and powered-down workers

## Runnerton rescue

Add emergency recharging to the Runnerton’s existing delivery jobs in Automatons.

- When a loaded worker in the same town reaches zero operating charge, let one available Runnerton claim the rescue ahead of routine hauling. Show “Waiting for a Runnerton” on the worker and “Recharging <name>” on the Runner.
- If the worker already carries a full Luminall Bottle, go straight to them and use their bottle. Otherwise, fetch one from eligible Wizard’s Tower stock. Keep the Runner’s personal spare reserved.
- Within interaction reach, recheck the worker’s charge and bottle supply. Apply one full bottle directly, restore 250 operating Lumina, and return one empty glass bottle. The worker can resume its normal duties. Preserve manual right-click recharging.
- If someone else recharges the worker first, release the claim without consuming a bottle. Handle any fetched bottle through the existing cancelled-delivery logic.

## Monster targeting

Make every automaton profession, including powered-down workers, a valid target for vanilla monsters. In Threats.java, replace the four-type targeting list with the shared classification already used by guards: MobCategory.MONSTER or the Enemy interface. Apply it to modded monsters using standard targeting AI without requiring per-mod IDs or dependencies. Make civilian danger detection use the same classification and account for whether the mob is aggressive.

Use the mob’s normal hostility toward a Survival player as the default: witches can attack workers day or night, while daylight spiders and other conditionally hostile mobs retain their usual triggers. Integrate with the appropriate vanilla targeting or attack logic for mobs that bypass ordinary target goals. Let each use its own attack and respect valid existing targets, allies, perception and range. Report any known custom-AI compatibility limits.

## Fully immobile at zero charge

At zero operating charge, stop navigation, movement and look controls, clear pending actions, and hold the worker’s position and facing. Lock head and body yaw and pitch. A nearby player, mob or arriving Runner must never make it turn, track, shuffle or play an idle, work or drinking animation. Prevent ordinary entity bumps from moving it. Apply the freeze on the server and in the client model, including for workers loaded from a save already powered down. Check vanilla AI ticks and client pose updates as well as WorkerEnergy.tick().

Keep the worker targetable, damageable and accessible for inventory and recharge interactions. Keep rescue requests active during shutdown. Once charge is restored, release the freeze automatically and let the worker resume according to its existing orders.
