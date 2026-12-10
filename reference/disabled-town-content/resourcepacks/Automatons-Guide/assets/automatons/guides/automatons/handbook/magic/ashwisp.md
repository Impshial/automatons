---
navigation:
  title: "Ashwisp"
  parent: "magic/index.md"
  position: 10
  icon: "automatons:lumina_ember"
item_ids:
  - "automatons:lumina_ember"
  - "automatons:ashwisp_spawn_egg"
---

# Ashwisp

Ashwisps are rare hostile Nether creatures found near lava. A purple flame floats among orbiting fragments of blackened stone. Their flare brightens before a short magical attack, giving you time to move behind terrain.

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:ashwisp" data="{NoAI:1b,NoGravity:1b}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

Starting balance: **eight hearts**, **one and a half hearts of base flare damage**, **ten-block attack reach**, a **one-second warning**, and a **four-second attack cooldown**. Natural spawning has weight **3**, in groups of one, in suitable Nether locations near lava.

Flares do not destroy blocks or start fires. Guardingtons recognize Ashwisps as hostile. Each Ashwisp drops one **Lumina Ember**, used to craft the [Lumina Campfire](lumina-campfire.md). Its continuing fuel is Infused Lumite Shards, not more Embers.
