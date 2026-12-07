---
navigation:
  title: "Healerton"
  parent: "professions/index.md"
  position: 15
  icon: "minecraft:brewing_stand"
---

# Healerton

Assign an ordinary automaton to a completed Infirmary with the Wand. Healertons treat workers and guards on their home Pedestal network during working hours.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:15,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{healerton:{shirt:'burgundy',pants:'dye_blue'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

## Field treatment

At 80% health or below, a worker qualifies for treatment. The lowest health percentage takes priority. A regular healing potion restores 4 HP, and Healing II restores 8 HP. Milk removes effects that vanilla milk can cure, including beneficial effects. A powered-down patient still needs a recharge from a Runnerton.

## Brewing and supplies

Stock glass bottles or water bottles, nether wart, glistering melon slices, blaze powder, glowstone dust and milk buckets. Each bottle drawn from the cauldron consumes one water level. A worker can also fill bottles at a nearby water source. A running batch finishes in its stand while the Healerton treats a patient.

Each Infirmary keeps nine finished potions of each strength for field use. Runnertons deliver surplus to Guard Towers. The Totem overview shows stock, surplus, stand progress, supply requests and patient beds.

## Patient beds

An idle worker can rest in an available bed and regain 1 HP every five seconds. A new assignment or higher-priority activity ends the visit.

<a name="generated-building-link-start" />

[Building preview and material costs: Infirmary](../worksites/infirmary.md#building-materials)

<a name="generated-building-link-end" />
