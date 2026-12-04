---
navigation:
  title: "Worker upgrades"
  parent: "index.md"
  position: 12
  icon: "automatons:speed_module"
item_ids:
  - "automatons:speed_module"
  - "automatons:inventory_module"
  - "automatons:health_module"
  - "automatons:charge_module"
---

# Worker upgrades

Each Automaton has two optional upgrade slots on its **Inventory** tab. Equip two different types in either order. Upgrades persist when packed, reassigned or saved.

| Upgrade | Effect |
|---|---|
| Speed | 1.5× walking and work speed at command setting 1 |
| Inventory | Nine extra cargo slots |
| Health | 20 extra maximum health points |
| Charge | 400 extra maximum operating charge |

Speed preserves each profession's base pace. Operator settings 2–5 override it at 2×, 4×, 8× and 16×. Returning to setting 1 restores the equipped rate. A 30-tick action takes 20 ticks with Speed; durations round up to at least one tick. Scooter speed is independent.

Health and Charge increase capacity without refilling it. Removal clamps the current value to the lower capacity. Inventory cannot be removed until cargo fits the remaining slots; empty or consolidate cargo first.

A Hunterton can carry Speed and Health while a Quarryton carries Inventory and Charge.

<Recipe id="automatons:speed_module" />
<Recipe id="automatons:inventory_module" />
<Recipe id="automatons:health_module" />
<Recipe id="automatons:charge_module" />

Charge requires an empty Tank, including an empty bottle slot. Filled Tanks are not consumed.
