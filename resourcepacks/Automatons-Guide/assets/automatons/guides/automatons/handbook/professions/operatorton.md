---
navigation:
  title: "Operatorton"
  parent: "professions/index.md"
  position: 6
  icon: "automatons:operator_station"
---

# Operatorton

Operatortons drive [the Machine](../machine/index.md). They handle its work route and can return to unload before continuing.

<a name="generated-automaton-model-start" />

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:lumberton" rotationY="180" data="{Job:6,NoAI:1b,NoGravity:1b,ShowNames:0b,Energy:{LuminaUnits:2,Operating:400000},Outfits:{operatorton:{band:'denim',gloves:'tan',boots:'brown'}}}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

<a name="generated-automaton-model-end" />

## Assign a driver

Park the Machine and leave its seat empty. In the Wand's **Assign** mode, select an ordinary Automaton, then right-click the Machine. Both must belong to the same home network.

The worker becomes an Operatorton and walks over to board. They do not need a production Totem or use one of its six worker places.

## Keep both fueled

The Machine's engine fuel and the Operatorton's charge are separate. Supply Luminall for both. A low-charge operator stops and leaves the Machine to recharge.

Calling workers home also interrupts the operator's job. At dusk, the Operatorton stops the Machine, gets out and seeks shelter. The Machine pauses when its driver leaves or the area unloads.

[Machine controls](../machine/index.md) · [Programs and attachments](../machine/programs.md)

## Outfit colors

Goggle band, gloves and boots vary independently between workers. [Outfits are remembered for each profession.](index.md#personal-outfits)
