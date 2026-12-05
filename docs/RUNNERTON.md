# Runnerton
Assign an ordinary worker to a Warehouse Totem. Its profession changes automatically and its backpack has eighteen slots. It serves sites on the same owned home network.

Explicit requests support tools, rods, weapons, arrows, torches, filler, breeding food, shears, buckets, leads, flowers, planting stock, bottles, Luminall containers, fuel, shards and construction materials. Bulk output collection preserves tools, armor, Hammers, torches, saplings, field planting reserves and working supplies. Equipped items and display armor are not loose output.

Multiple Runnertons can collect different loads or deliver different requests at the same building. Claims reserve item quantities and destination capacity, not the entire worksite. A single explicit request still has one courier.

Every extraction/insertion occurs at a real reachable loaded inventory. Ownership, current demand, storage access and reservations are rechecked. Underground depots and the Wizard's Tower use physical access routes. Full destinations preserve cargo; cancelled requests return or reroute real items.

Routine collection waits for at least two eligible items at the source. About 96-item
batches leave promptly; smaller batches wait fifteen seconds unless storage has no free
slots. Explicit requests can still fetch one item immediately. At pickup, Runnertons
load other eligible mixed output that fits their cargo and destination, preserving
local reserves and other couriers' claims. The whole freight manifest persists across
reload, so a trip need not contain only one item type.

Reassignment to a smaller inventory consolidates cargo and incompatible equipment into cargo and available linked chests. If all items cannot fit, the change is rejected without loss. Recall suspends deliveries while preserving reservations.

A Crafterton stays in the workshop while a deployed same-network Runnerton exists. Without one, it can fetch ingredients and deliver completed products itself.

Filled Luminall Bottles are requested from Wizard storage only; no bulk collection or collection from recipient workplaces/backpacks. Empty Glass Bottles remain ordinary transferable stock. Cancelled/legacy bottle freight returns to Wizard storage, keeping real cargo if storage is unavailable. A courier can drink its own workplace's recharge reserve; emergency refills from elsewhere come only from the Wizard.

Completed non-Wizard buildings request a storage reserve of one full bottle per assigned worker or guard, with a minimum of one for an unstaffed building. Unloaded deployed workers still count through their saved assignment; dead, packed and reassigned workers do not. Personal worker bottles are supplied independently of building stock. The Wizard remains the source, with its existing local supply reservations preserved.

Building requests use a stable site identity and the ordinary persistent parcel/claim system. Multiple bottles are batched when capacity permits. Routine stock checks use bounded cached inventory reports; pickup and delivery verify the current inventory and workforce. Full or unavailable destination storage retains the cargo; cancelled/excess freight returns to Wizard storage. Bottle collection never treats these delivered reserves as transferable surplus.

Courier container access requires a schematic storage position, registered mine depot, owned construction chest or initial Builder entrance staging cell. Nearby personal chests and player inventories are excluded, including saved pickup jobs and mixed worksite/personal double chests.
