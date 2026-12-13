# Luminall and source reserves
The fixed conversion is **1 mB per Lumina point**: 250 mB bottle = 250 points, 1,000 mB bucket = 1,000, 8,000 mB Tank = 8,000. The Machine stores 20,000 points. Version 0.17.0 doubles saved old point values and point-denominated server settings once; physical fluid and elapsed time stay unchanged. Fractional accounting prevents rounding gains.

## Workers
Workers start with 400 operating points, spending two per 1,200 loaded ticks. Partial intervals persist; sleep and world-time changes do not advance the clock. At four points or less they seek refill. At zero they stop with unlit eyes and a depleted pose.

A worker drinks one full bottle over 32 ticks, restores 250 points up to capacity, wastes overflow and returns glass. It does not heal. Bottles are whole servings: drinking or pouring always empties one completely, and a Machine must have room for the entire serving. Bulk Tanks retain partial transfer. Old partial servings can be emptied once or returned to a Collector basin without loss.

Wizards have a separate 800-point service reserve, initially empty. Operating refill takes priority. Healing spends four service points per health point, up to one health point per second per eligible nearby same-network recipient, including self. Allocation prioritizes the lowest health fraction fairly. Service refill begins at 250 points or below. A bottle charges only one pool.

## Collector and Tank
Tank: eight Glass around an Empty Core. Collector: `SIS / .T. / SIS`, using four Stone, two Infused Lumite Shards and an empty Tank. Filled Tanks are rejected.

A Collector scans four blocks in each direction and stores 4,000 mB. A Tank stores 8,000 mB. The default cap averages **2.5 mB per 100 loaded ticks**. Each eligible log, mature crop or fruit produces an average of 0.375 mB per interval. Flowers and berries produce 0.25 mB each, and leaves, grass and stems produce 0.125 mB each. Fractional production carries over. A Collector running at the cap fills a 250 mB bottle in 8 minutes and 20 seconds at 20 TPS.

Overlapping Collectors share each source's output, rotating allocation among recipients with room. Full or paused collectors do not drain reserves. Collection never force-loads chunks.

## Eligibility and exhaustion
Existing Lumina tags, crop maturity and tree recognition define sources. Mature wheat, carrots, potatoes, beetroot and nether wart qualify through crop tags. Ripe berries and eligible fruit, flowers, grass, stems, leaves and tree logs retain their categories. Planted vegetation can feed Collectors; structural logs cannot. Tall flowers count once from the lower block.

By default, eligible non-tree plants have 400 reserve units and crops have 200. Every two collected units produce one mB, for lifetime yields of 200 mB and 100 mB respectively. Growth and reload do not replenish reserves. Exhaustion replaces the source with Dead Plant or Dead Crop without living-plant drops. Trees are immune to exhaustion.

Dead blocks have static artwork and supported placement items. **Breaking them drops nothing**, including with shears, Silk Touch or Fortune. They produce no Lumina, cannot grow and reject bone meal. Farmers and mages clear dead cells and replant using actual stock in managed areas. Mages do not plant or grow trees.

## Transfers
Tanks support registered fluids, including milk, and reject mixing. Wand packing
drops the Tank on the ground with its contents; ordinary breaking spills fluid.
Collectors expose extraction from sides/bottom, with no top pipe capability. A Tank
placed directly above a Collector fills from its stored Luminall at 5 mB per tick,
while bottles wait for 250 mB and fill all at once. Retrieve any bottle before placing the Tank. Full or
incompatible Tanks retain overflow in the Collector. Bottles retain actual partial contents.

The Lumina Drain transfers up to ten player points per second into a Tank below: 10 mB at the current conversion. It stops on stepping off, depleted energy or full/incompatible storage. Fractional remainders are conserved.
