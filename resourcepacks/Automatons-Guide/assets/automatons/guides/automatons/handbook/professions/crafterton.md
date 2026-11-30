---
navigation:
  title: "Crafterton"
  parent: "professions/index.md"
  position: 8
  icon: "minecraft:crafting_table"
---

# Crafterton

Craftertons make tools and supplies for the network. They use a crafting table, furnaces and blast furnaces, and already know the recipes those stations support.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:8,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{Operating:200000},Outfits:{crafterton:{apron:'denim',band:'cream',gloves:'tan',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

Equip a **Wrench** in an equipment slot. It wears with crafting; Runnertons can deliver a replacement. New Crafting Workshops display a wrench in an item frame above the door.

Open the Crafterton's **Status** and click **Ingredients** to see the active order's required, carried and missing ingredients. **Missing Only** filters the list. Unsupported recipes name the requested output; **Details** explains the limitation and where work stopped.

Supply ingredients and furnace fuel through network storage. Runnertons bring materials and collect finished items so the Crafterton can stay in the workshop. Without couriers, the Crafterton makes those trips.

## What gets made first

1. Tools for workers.
2. Torches.
3. Construction materials.
4. Other orders.
5. Iron armor for the workshop's armor stand.

The stand is stocked a piece at a time as other work allows. When you take a piece, the Crafterton makes a replacement.

## Setting stock targets

In the Totem's **Settings**, pick up an item stack from your inventory so it is on your cursor, then click **Add held item to orders**. The stack size sets the target amount. For example, a stack of 32 torches sets a target of 32 torches. The sample stack is not consumed.

To cancel an order, pick up that item on your cursor and click **Remove held item order**.

If crafting stops, check for missing ingredients, fuel or output space. Recipes that need unsupported machines cannot be made here. [Wizards](luminariton.md) handle bottled Luminall and infused shards.

<a name="generated-building-link-start" />

[Building preview and material costs: Crafting Workshop](../worksites/crafting-workshop.md#building-materials)

<a name="generated-building-link-end" />

## Outfit colors

Apron and pocket, goggle band, gloves and boots vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)
