---
navigation:
  title: "Crafterton"
  parent: "professions/index.md"
  position: 8
  icon: "minecraft:crafting_table"
---

# Crafterton

Crafters wait inside their Crafting Workshop for ingredients. Their activity names the missing item, such as **Waiting for Raw Iron**. The wrench has an open jaw at one end and a hammer head at the other.

Craftertons make tools and supplies for the network. They use a crafting table, furnaces and blast furnaces, and already know the recipes those stations support.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:8,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{crafterton:{apron:'denim',band:'cream',gloves:'tan',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

Equip a **Wrench** in an equipment slot. It wears with crafting; Runnertons can deliver a replacement. New Crafting Workshops display a wrench in an item frame above the door.

Open **Ingredients** on the Crafterton's **Status** page to see totals across its assigned orders. **Available** includes its cargo and workshop supplies. Hover over a row to see items in transit. **Missing Only** shows shortages that still need delivery.

Supply ingredients and furnace fuel through network storage. Runnertons bring materials and collect finished items so the Crafterton can stay in the workshop. Ingredients and fuel from a Warehouse require a Runnerton; the Crafterton stays at the workshop and can use stock already there.

## What gets made first

1. Tools for workers.
2. Torches.
3. Construction materials.
4. Other orders.
5. Iron armor for the workshop's armor stand.

The stand is stocked a piece at a time as other work allows. When you take a piece, the Crafterton makes a replacement.

## Network requests

Open **Requests** from a worker’s Status page. **This Automaton** shows its requests and assigned work. **Global Requests** shows the network’s requests, with the selected worker’s own requests first. Both tabs show seven rows at a time and omit routine Runner pickups. Select a row to see deliveries and furnace progress.

Missing or broken tools generate requests automatically. An available suitable tool is delivered first. Otherwise a Crafterton plans the required materials and asks a Runnerton to bring shortages from a Warehouse. The original request remains open until its worker receives the finished tool. Multiple crafters can work on separate requests for the same item. Each Crafterton totals the ingredients for its own assigned orders. A Runner can pick up the combined shortage in one visit. Workshop supplies, carried ingredients and shipments already on the way count toward the total.

**Delete** is the only player action on an order. It stops unstarted work and cancels linked deliveries without deleting items. Carried supplies return through storage; loaded furnace batches finish and become available stock. Deletion survives reloads while the same shortage remains. Equipping a replacement and later losing it creates a new need. Existing saved stock targets still work, but players cannot create or edit targets.

One pickaxe needs two sticks and three iron ingots. With no ingots available, three raw iron or ore inputs are cooked; with one ingot, only two are cooked. Existing ingots, loaded furnace inputs and deliveries are counted once. Crafters service multiple compatible furnaces while earlier batches cook. Supply real fuel and leave room for results and recipe containers.

Runnertons leave workshop fuel and ingredients in storage unless another site requests them. Finished recipe results can be collected for the Warehouse.

If crafting stops, check for missing ingredients, fuel or output space. Recipes that need unsupported machines cannot be made here. [Wizards](luminariton.md) handle bottled Luminall and infused shards.

<a name="generated-building-link-start" />

[Building preview and material costs: Crafting Workshop](../worksites/crafting-workshop.md#building-materials)

<a name="generated-building-link-end" />

## Outfit colors

Apron and pocket, goggle band, gloves and boots vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)
