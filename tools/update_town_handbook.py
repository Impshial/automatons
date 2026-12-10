"""Author 0.14 handbook additions, retaining old page paths and generated scene markers."""
from pathlib import Path
import json,hashlib
ROOT=Path(__file__).resolve().parents[1]
BOOK=ROOT/'resourcepacks/Automatons-Guide/assets/automatons/guides/automatons/handbook'
for p in BOOK.rglob('*.md'):
 s=p.read_text(encoding='utf-8').replace('Luminariton Tower',"Wizard's Tower").replace('Luminaritons','Wizards').replace('Luminariton','Wizard')
 p.write_text(s,encoding='utf-8')
PAUSED_BOOK=ROOT/'reference/disabled-town-content'/BOOK.relative_to(ROOT)
def page(path,title,parent,position,icon,body,items=(),book=BOOK):
 p=book/path
 text=f'---\nnavigation:\n  title: "{title}"\n  parent: "{parent}"\n  position: {position}\n  icon: "{icon}"\n'
 if items:text+='item_ids:\n'+''.join(f'  - "automatons:{i}"\n' for i in items)
 text+='---\n\n# '+title+'\n\n'+body.strip()+'\n';p.write_text(text,encoding='utf-8')
def add(path,title,body):
 p=BOOK/path;s=p.read_text(encoding='utf-8');marker='\n## '+title+'\n'
 if marker in s:s=s[:s.index(marker)]
 p.write_text(s.rstrip()+marker+'\n'+body.strip()+'\n',encoding='utf-8')
page('professions/landscaper.md','Landscaper','professions/index.md',14,'minecraft:iron_shovel',"""
Landscapers connect completed buildings in your Network with useful outdoor paths. They choose routes themselves; you do not need markers or waypoints.

## Shack and supplies

Choose **Landscaper's Shack** at a new Totem, inspect the ghost, and confirm its position. The tiny shack has a double chest, a door, a roof and a framed shovel. Assign a worker after construction.

Supply a **shovel and pickaxe**, **dirt**, **oak planks**, **oak fences**, and full **Luminall Bottles**. Tools wear normally; tier and mining enchantments matter. Runnertons can deliver missing tools and materials. Flowers and vanilla leaf blocks are optional decorative stock.

## Work cycle

The Landscaper plans an entire feasible connection before clearing anything. It reuses existing suitable Dirt Paths and completed routes, connecting new buildings to a shared network instead of making a road for every building pair. Searches are bounded and wait for unloaded areas.

Paths are normally two blocks wide with headroom for Guardingtons. Small vegetation is cleared; suitable soil becomes Dirt Path. Natural surface replacement needs the right tool and supplied dirt before the old block is removed. This worker does not level hills, dig tunnels, farm, hunt or mine for supplies.

For an obstructing tree, the Landscaper requests a same-Network Lumberton and waits outside the fall area. The specific tree job survives shelter, recharge, unloading and reloads. Lumbertons do not replant into reserved routes.

## Working areas and bridges

Each building gets one entrance corridor through its workspace. Other roads and junctions stay outside. Crop beds, livestock pens, the Quarry excavation and Wizard garden remain reserved. A blocked or protected entrance is reported instead of demolished.

Bridges use a **four-block-wide oak-plank deck**, fences on its two outer columns, and two clear walking columns. The starting unsupported limit is **16 blocks**. Supply every plank and fence. Other workers only use completed, safe connections; damage schedules repairs.

## Flowers and shrubs

Under the Totem's **Settings**, **Flowers: ON/OFF** and **Shrubs: ON/OFF** both start enabled. Flowers use supplied vanilla flowers, excluding Wither Roses. Shrubs use vanilla leaf blocks placed persistently so they do not decay. No custom shrub item is needed.

Decorations avoid work areas, paths, bridge approaches, doors and storage access. Workers leave tracked decorations alone. Turning a setting off stops future placement and leaves existing decorations intact. Connections and repairs take priority over decorating.

[How all workers use paths](../network/paths.md)
""")
page('network/paths.md','Settlement paths','network/index.md',9,'minecraft:dirt',"""
A [Landscaper](../professions/landscaper.md) creates a shared outdoor path network between completed buildings belonging to the same owner and Network.

Ordinary supply trips and travel between buildings prefer useful connected paths and complete bridges. Workers leave a route at a practical point for their own trees, crops, animals or other work targets. They still use ordinary safe navigation when a path would be an excessive detour or no useful connection exists.

Paths do not replace mine ladders, tower access, fishing positions or shelter movement. Escape and combat take precedence. Guardingtons require outdoor clearance and do not enter ordinary buildings.

A building's working area allows one designated entrance corridor, not branching roads through the job area. Lumbertons keep that corridor clear of new saplings. Protected land and overlapping workspaces must satisfy every applicable restriction.

Incomplete bridges are closed to general traffic. Workers check cached route sections against the world; damaged sections are reported for repair. Unloaded chunks are unavailable information, not proof that a building has been removed.
""")
page('magic/lighting.md','Lumina lights','magic/index.md',8,'automatons:lumina_lantern',"""
Lumina Lamps and Lumina Lanterns look purple and emit ordinary **level 15 Minecraft light**. No colored-light shader or ongoing fuel is needed.

## Lumina Lamp

A purple crystal in a carved-stone housing. Place one on the ground as a settlement light.

<Recipe id="automatons:lumina_lamp" />

**Recipe:** four Stone Bricks around one Infused Lumite Shard, with the corners empty. Produces one Lamp.

## Lumina Lantern

A purple magical flame inside a metal frame. Place it on a surface or hang it under a solid support.

<Recipe id="automatons:lumina_lantern" />

**Recipe:** eight Iron Nuggets around one Infused Lumite Shard. Produces one Lantern.

[Resting and healing at a Lumina Campfire](lumina-campfire.md)
""",('lumina_lamp','lumina_lantern'),book=PAUSED_BOOK)
page('magic/lumina-campfire.md','Lumina Campfire','magic/index.md',9,'automatons:lumina_campfire',"""
The Lumina Campfire cooks food like a normal campfire and burns with a purple flame. Its ordinary level-15 light and cooking continue when its magical healing reserve is empty.

<Recipe id="automatons:lumina_campfire" />

**Recipe:** top row Stick, Infused Lumite Shard, Stick; middle row empty, Lumina Ember, empty; bottom row three logs. Produces one uncharged Lumina Campfire. Hunt an [Ashwisp](ashwisp.md) in the Nether for the Ember.

## Fuel and controls

Right-click with an **Infused Lumite Shard** to add **25 Lumina**. Capacity is **100 Lumina**. A shard is consumed only when all 25 points fit. Right-click with an empty hand to read the remaining reserve. Use ordinary campfire ignition and extinguishing controls.

Breaking and collecting the campfire preserves its reserve in the dropped campfire item. Replacing it restores that same reserve. Cooking ingredients follow normal campfire handling.

## Safe rest

Stand within **five blocks**, with an unobstructed view from the fire, and avoid damage for at least **ten seconds**. The fire can restore up to **half a heart every five seconds**, spending **two Lumina per health point actually restored**. Partial healing costs only the restored amount.

Taking damage restarts the safe-rest delay. Overlapping campfires share the player's healing cooldown. Solid barriers block healing. An extinguished or empty campfire does not heal. Wizards heal workers; this campfire's aura is for players.
""",('lumina_campfire',),book=PAUSED_BOOK)
page('magic/ashwisp.md','Ashwisp','magic/index.md',10,'automatons:lumina_ember',"""
Ashwisps are rare hostile Nether creatures found near lava. A purple flame floats among orbiting fragments of blackened stone. Their flare brightens before a short magical attack, giving you time to move behind terrain.

<GameScene zoom="4" interactive={true}>
  <Entity id="automatons:ashwisp" data="{NoAI:1b,NoGravity:1b}" />
  <IsometricCamera yaw="135" pitch="15" />
</GameScene>

Starting balance: **eight hearts**, **one and a half hearts of base flare damage**, **ten-block attack reach**, a **one-second warning**, and a **four-second attack cooldown**. Natural spawning has weight **3**, in groups of one, in suitable Nether locations near lava.

Flares do not destroy blocks or start fires. Guardingtons recognize Ashwisps as hostile. Each Ashwisp drops one **Lumina Ember**, used to craft the [Lumina Campfire](lumina-campfire.md). Its continuing fuel is Infused Lumite Shards, not more Embers.
""",('lumina_ember','ashwisp_spawn_egg'),book=PAUSED_BOOK)
add('professions/guardington.md','Emergency Lumina burst',"""
Armor becomes more purple as health falls and returns toward its normal color as the guard heals. After surviving a hit that crosses down to **three hearts or less**, an armed emergency ability releases a sphere of light up to **eight blocks** away.

The guard spends operating charge above a **5% reserve**: with a 200-point capacity, it retains ten Lumina. Every Lumina actually spent gives **0.1 health points of base damage** before normal damage reduction. Spending 190 Lumina gives 19 health points; spending 40 gives four. Hostile targets inside the sphere are hit once and pushed outward. Players, friendly workers and friendly animals are excluded; blocks and dropped items are unaffected.

The guard immediately retreats to outdoor safety and seeks bottles and Wizard healing. Retreat overrides retaliation, pursuit, patrol and recall, including while enemies remain nearby. If it has no charge above the reserve it retreats without a burst. A fatal hit remains fatal.

Recovery survives reloads. Both health and operating charge must reach **50%** before the ability rearms. Rearming does not fire another burst: another downward crossing caused by damage is required.
""")
p=BOOK/'professions/guardington.md';s=p.read_text().replace('A guard fights back when attacked, even at low health, provided they have enough charge.','A guard normally fights back when attacked. Emergency recovery temporarily overrides fighting.');p.write_text(s)
add('professions/luminariton.md','Service scheduling and stored Luminall',"""
The displayed profession is now **Wizard**, and the building is **Wizard's Tower**. Existing workers, buildings, assignments, inventories and reserves retain their saved identities.

Wizards can bottle Luminall from both Collectors and the tower Tank. They rotate through infusion, bottling, garden maintenance and Tank transfers so sustained gardening or bottling does not indefinitely starve other feasible duties. Healing and service-reserve refill remain priorities. The 200-point operating charge and 400-point service reserve are separate.

A paused, recalled, incomplete or otherwise unavailable Wizard worksite is not offered to injured workers as a service destination. Multiple Wizards share the Infuser's transfer rate, and stock transfers remain real inventory operations.

Wizards use the same shard placement sound, louder transfer sound, restrained runes and steady upward-fill display as player infusion. They do not heal players or directly recharge other workers.
""")
add('magic/infusing-pedestal.md','Placement sound and runes',"""
A successful raw-shard placement plays one short crystalline sound. Actual Lumina transfer plays a louder, distance-attenuated magical tone. Four occupied corners share the pedestal's sound cadence.

During transfer, up to two tiny rune marks briefly appear near shards, fading in about half a second. The shard stays a steady size; its full texture fills upward to indicate progress. Player and Wizard infusion share these effects, and the existing retrieval pop remains.
""")
add('worksites/fishing-dock.md','Land entrance and dock height',"""
The hut has two doors: the original dock-facing door and a side door on the empty side of the interior, opposite the storage. Settlement paths use the side entrance; the existing door serves the dock. Both approaches rotate with the building.

The dock floor must sit **immediately above the water surface**, with source water directly beneath the deck. A submerged deck is invalid even when more water lies below it. Ghost preview and confirmation enforce the same rule and show **Dock floor must be above the water surface.** when needed. Keep the existing source-water footprint and a clear shore approach; construction does not drain the fishing area.
""")
add('professions/fisherton.md','Hut access',"""
Use the side door for normal access from land and the original door to reach the dock. The dock floor must be above the water, never inside its top layer. Fishertons keep watching their lure and start an unloading trip after at least six cargo slots are occupied.
""")
add('professions/lumberton.md','Landscaper requests',"""
A same-Network Landscaper can request removal of one specific tree obstructing an approved path. Lumbertons may service that owned, permission-checked request outside the ordinary Lumber Yard harvesting area. Requests and fallen timber remain tied to the route across interruptions and reloads. Trees are not replanted in the reserved entrance corridor or path footprint.
""")
add('professions/index.md','Landscaper', '[Landscaper](landscaper.md) connects buildings, constructs small bridges, and decorates safe outdoor spaces with supplied flowers and leaves.')
add('network/index.md','Shared paths','[Settlement paths](paths.md) explain Landscaper routes, protected workspaces, bridges and ordinary worker travel.')
# add('magic/index.md','Lights and safe rest','[Lumina lights](lighting.md) illuminate your settlement. Hunt an [Ashwisp](ashwisp.md) for the Ember used in a [Lumina Campfire](lumina-campfire.md).')
add('worksites/index.md',"Landscaper's Shack","[Landscaper's Shack](landscapers-shack.md) provides a small supply base for autonomous paths and settlement decoration.")
# Catalog configuration is maintained alongside this authoring script.
manifest_path=BOOK/'assets/structures/source-manifest.json';manifest=json.loads(manifest_path.read_text())
for name in ('fisherton_hut_dock','landscaper_shack'):
 source=ROOT/f'src/main/resources/data/automatons/buildings/{name}.json';d=json.loads(source.read_text());manifest[name]=dict(source=source.relative_to(ROOT).as_posix(),sha256=hashlib.sha256(source.read_bytes()).hexdigest(),size=d['size'],anchor=d['anchor'],framesRenderedByPage=d.get('frames',[]),armorStandsRenderedByPage=d.get('armor_stands',[]))
manifest_path.write_text(json.dumps(manifest,indent=2)+'\n')
print('PASS: authored town handbook update and refreshed source manifest.')
