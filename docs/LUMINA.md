# Lumina and Lumite

Automatons 0.23.0 requires Luminancy 0.3.x on both client and server. Start a new world. Luminancy tracks player Lumina in thirds and manages vegetation reserves in each dimension. Harvest eligible vegetation and collect its orbs to fill your Lumina bar.

## Mine, infuse, craft

Mine Lumite in the Overworld with a stone pickaxe or better. Stone and deepslate variants drop 1–3 raw shards with normal Fortune bonuses. Silk Touch gives the corresponding block.

Craft the Infusing Pedestal with two iron ingots, two polished diorite, three polished deepslate and one diamond. Right-click a raised corner with a raw shard. Each corner holds one shard and records its donor. Stand within four blocks to spend your Lumina. An eligible worker can pay for a shard it placed. If the donor cannot pay, the pedestal can draw Luminall from accessible Tanks or Collectors within eight blocks at 1 mB per Lumina.

Each shard costs 50 Lumina. By default, the four corners share two points every four ticks. At 20 TPS with sufficient energy, one shard takes five seconds and four take twenty.

Right-click the corner with an empty hand to retrieve your shard or one placed by your worker. Operators can retrieve another donor's shard. Partial charge stays on the shard. Completed shards can go straight into a matching stack in your hand.

Craft an Empty Core by placing four glass blocks around an uncharged shard in a cross. Use four infused shards in a cross around the Empty Core to craft a Lumina Core. Two Lumina Cores go into an Automaton Torso.

## Registry and settings

The base registers `luminancy:lumite_shard`, `luminancy:infused_lumite_shard`, `luminancy:empty_core`, `luminancy:lumina_core` and `luminancy:lumina_orb`. The Infusing Pedestal is `luminancy:infusing_pedestal`. The Automaton Pedestal and Torso are `automatons:pedestal` and `automatons:automaton_core`.

In each world's `serverconfig/luminancy-server.toml`, use `retainLuminaOnDeath` for player retention and `luminaYields` for harvest rewards. The corresponding block tags use `luminancy:lumina/<category>`.

## Generation

Stone Lumite generates from Y −32 to 64 and peaks at Y 16. Deepslate Lumite generates from Y −64 to 0 and peaks at Y −32. Each feature makes eight attempts per chunk with a vein size of eight in eligible Overworld biomes.

JER 1.4.0.247 is optional client integration. Its separate stone and deepslate entries use deterministic candidate-placement estimates from the bundled feature JSON and actual cluster algorithm. It is explicitly not a measured-world histogram. JER loads this registration before a world is available and its public API does not synchronize remote worldgen overrides; the handbook explains that data packs can differ. Actual drops remain in loot tables.

## Hammer

The native 16×16 iron mallet has 2,000 durability and keeps its original recipe and builder timing. Player-held mining uses normal positive crack progress at speed 0.5, slower than a wooden pickaxe. It harvests only wooden-pickaxe-tier blocks; higher-tier ores can be broken but yield no drops or mining XP. It is not accepted as a Minington tool.

