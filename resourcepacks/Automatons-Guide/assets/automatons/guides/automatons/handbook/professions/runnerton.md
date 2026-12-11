---
navigation:
  title: "Runnerton"
  parent: "professions/index.md"
  position: 3
  icon: "minecraft:chest"
categories:
  - "professions"
---

# Runnerton

Runnertons carry supplies between workplaces and bring finished goods to storage. Their backpacks have **eighteen cargo slots**, twice an ordinary worker's capacity.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:3,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{runnerton:{cap:'denim',backpack:'tan',straps:'tan',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

Powered Runnertons sprint while working, travelling 30% faster than their walking speed. Idle delivery and inventory checks are staggered about every two seconds between couriers; active trips keep moving continuously.

Runnertons use a dry route whenever they can reach a delivery that way. If water is the only way across, they can wade through currents or swim. They can also hand supplies to a worker from the water’s surface.

Runners deliver supplies to the Landscaper’s Shack and leave its stored materials for the Landscaper.

Assign one to a **Warehouse Totem**. All deliveries stay within the same owner's home network.

While waiting for a delivery, an assigned Runnerton returns inside its completed Warehouse and waits in a free floor space outside the entrance aisle. Multiple idle Runnertons choose separate spaces. New requests interrupt the wait. The main Pedestal is the network home: **Call All Home** explicitly recalls workers there. Reopening the world preserves the assigned workplace.

At a pickup chest, the Runner loads requested supplies first. Each request keeps its recipient. The Runner uses remaining slots in both rows for surplus output and can collect from another output chest at the same worksite. If another Runner is still on the way, its collection is reduced to the stock left behind.

Multiple Runnertons can collect separate loads or deliver different requests at the same building. They reserve quantities and destination space; they do not reserve the whole building. Each explicit request has one assigned courier.

## What they carry

Workers request the supplies they need: replacement tools, torches, arrows, Luminall Bottles, planting stock, ranch supplies and crafting ingredients. Runnertons collect available worksite stock and deliver it to the waiting site. **Filled Luminall Bottles come only from the Wizard's Tower.** Bottles already delivered to other workers or their storage stay there; Runnertons never gather them as surplus or take them back to supply someone else. Empty Glass Bottles can still be collected and delivered to the Wizard.

They also collect surplus output from production sites. Bulk collection leaves tools, torches, saplings and other reserved supplies at the site. Specific requests can move those supplies, except for the Builder's Workshop materials described below.

Runnertons use the storage positions provided by building plans, registered mine depots and construction chests. A nearby chest discovered by a Totem's range scan is **not** courier stock. They do not access your player inventory or personal base chests. Both halves of a double chest must belong to the worksite. Older warehouses can use the four extra double chests in the current three-tier layout when you add them; this does not reopen construction or require rebuilding the warehouse. The first Builder's Workshop can still use its designated entrance staging area.

Cancelled bottle deliveries return their carried bottles to Wizard storage. If that storage is unavailable, the courier keeps the bottles safely. Its own spare recharge bottle stays in its backpack.

Runnertons also replenish **building recharge reserves** from the Wizard. Each completed workplace supplied by the Wizard keeps **one full Luminall Bottle per assigned Automaton**, including assigned guards, in its designated storage. An eligible workplace without assigned workers keeps one bottle ready for its first arrival. This reserve is separate from each worker's personal recharge bottle. Workers whose chunks are unloaded still count; packed, dead or reassigned workers do not.

Deliveries replace bottles as workers drink them. They require available Wizard stock, accessible storage and enough empty slots. A courier can bring several reserve bottles in one trip. It rechecks the chest before depositing, so bottles you add yourself count toward the reserve. Full or unloaded storage makes it keep the shipment safely. A Runnerton can drink from its own building's reserve, but cannot redistribute that reserve to other buildings.

The Crafterton's display armor is left on its stand.

<a name="builder-stock" />
## Builder's Workshop stock

The Builder's Workshop keeps construction materials in reserve. Runnertons **never remove items on the construction master list**, even for another worker's request or while the Builder is idle. The list covers materials used by all building plans, including dirt for terrain, water buckets and display items. A chest shared with a Builder's Workshop has the same protection.

Other items can leave the Workshop **only to fill another Automaton's request**. Runnertons do not routinely collect surplus stock from Workshop chests.

Buildingtons request missing materials and equipment automatically. Runnertons bring available supplies and deliver to the construction chest when one is present. The Builder collects materials already stored in their Workshop.

## Separate requests

Loaded workers at zero charge create an emergency recharge request ahead of routine hauling. One Runnerton claims the rescue. It uses the stopped worker's full bottle if available; otherwise it collects one from eligible Wizard stock, keeping its own spare reserved. At the worker, it rechecks the request, consumes one full bottle, restores 250 operating charge and returns one Glass Bottle. A manual recharge cancels an obsolete rescue without consuming another bottle.

An uncharged worker remains still and shows **Waiting for a Runnerton**. The Runner must be able to reach it; forbidden quarry areas and unloaded routes still restrict access. The stopped worker remains vulnerable to hostile mobs.

One Runnerton reserves each request. Other Runnertons choose another building instead of duplicating that delivery or following the same collection trip. A collection visit covers the building's available mixed output. Shared warehouse storage can still serve separate deliveries.

## Keep deliveries moving

Leave doors, ladders and chest lids accessible. Runnertons can reach underground mine depots and the Wizard's raised workshop, but the route must remain loaded.

If a destination is blocked or full, the Runnerton keeps the items while waiting to deliver or return them. Make room in the chests or clear the route.

Routine collection waits for at least **two items**. Requested supplies can be delivered one item at a time.

Runnertons can help deliver construction supplies before their own warehouse is complete.

[Warehouse](../worksites/warehouse.md)

<a name="generated-building-link-start" />

[Building preview and material costs: Warehouse](../worksites/warehouse.md#building-materials)

<a name="generated-building-link-end" />

Routine collection now waits up to **15 seconds** for small loads, or dispatches once about **96 items** have accumulated with the default settings. A full source can be emptied sooner. Explicit supply requests still permit immediate single-item deliveries. These larger batches target roughly one-third fewer routine trips; actual trips depend on production and available storage. Construction deliveries use town worksite storage, not nearby personal chests.

Runnertons retain their running speed, but foot dust appears only during actual horizontal movement. Waiting, blocked movement and idle jitter do not create the effect.

## Outfit colors

Cap, backpack, straps and boots vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)

## Automatic production deliveries

At a Crafting Workshop, Runnertons collect goods made by the Crafterton. They take fuel and other supplies only to fill a matching request.

Open **Requests** on the Status page. **This Automaton** shows the Runner’s own requests. **Global Requests** shows requests across the village. Routine pickups stay out of both tabs. Select a request to see its Warehouse source, workshop destination, reserved and carried amounts, and delivery state. Crafterton requests keep their original recipient through ingredient delivery and finished-tool handoff. **Delete** cancels that request; the Runner keeps and returns any cargo already picked up. There are no player controls to create or edit orders.

Runnertons also stock completed [Guard Towers](../worksites/guard-tower.md) with requested healing potions and full Luminall bottles. Full bottles still come only from eligible Wizard stock. Supplies delivered to a Guard Tower stay reserved there.
