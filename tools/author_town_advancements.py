"""Generate the twenty visible town advancements; hidden recipe advancements are untouched."""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
NODES = [
 ('root', None, 'Automatons', 'Discover Lumite or collect Lumina from nature.', 'automatons:lumite_shard', None),
 ('signs_of_life', 'root', 'Signs of Life', 'Collect Lumina released by harvesting a natural source.', 'minecraft:oak_sapling', 'harvest_lumina'),
 ('a_little_spark', 'signs_of_life', 'A Little Spark', 'Complete an infusion with your own Lumina at an Infusing Pedestal.', 'automatons:infused_lumite_shard', 'spark'),
 ('some_assembly_required', 'a_little_spark', 'Some Assembly Required', 'Assemble an ordinary Automaton and take them from the pedestal.', 'automatons:automaton', 'assembly'),
 ('under_one_roof', 'some_assembly_required', 'Under One Roof', "Have a Buildington complete a Builder's Workshop.", 'minecraft:oak_door', 'builder'),
 ('timber', 'under_one_roof', 'Timber!', 'Have a Lumberton successfully fell a tree.', 'minecraft:iron_axe', 'lumber'),
 ('down_to_business', 'under_one_roof', 'Down to Business', 'Have a Minington finish excavating a full planned side passage.', 'minecraft:iron_pickaxe', 'mine'),
 ('field_work', 'under_one_roof', 'Field Work', 'Have a Farmington harvest a mature crop and replant its space.', 'minecraft:wheat', 'farm'),
 ('special_delivery', 'under_one_roof', 'Special Delivery', 'Have a Runnerton deliver items to a different worksite.', 'minecraft:chest', 'runner'),
 ('wild_game', 'under_one_roof', 'Wild Game', 'Have a Hunterton successfully hunt an eligible wild animal.', 'minecraft:bow', 'hunter'),
 ('made_to_order', 'under_one_roof', 'Made to Order', 'Have a Crafterton complete a crafting-table recipe for an order.', 'minecraft:crafting_table', 'crafter'),
 ('gone_fishing', 'under_one_roof', 'Gone Fishing', 'Have a Fisherton reel in a catch.', 'minecraft:fishing_rod', 'fisher'),
 ('well_tended', 'under_one_roof', 'Well Tended', 'Have a Rancherton collect wool, milk, or eggs.', 'minecraft:shears', 'rancher'),
 ('breaking_new_ground', 'under_one_roof', 'Breaking New Ground', 'Have Quarrytons excavate and finish a full planned quarry layer.', 'minecraft:diamond_pickaxe', 'quarry'),
 ('a_healing_hand', 'back_to_work', 'A Healing Hand', 'Have a Luminariton restore another Automaton\'s health.', 'minecraft:glistering_melon_slice', 'healer'),
 ('on_guard', 'some_assembly_required', 'On Guard', 'Have a Guardington defeat a valid combat target.', 'minecraft:iron_sword', 'guard'),
 ('back_to_work', 'some_assembly_required', 'Back to Work', 'Restore an owned Automaton\'s charge with a full Luminall bottle.', 'automatons:luminall_bottle', 'recharge'),
 ('there_goes_the_neighborhood', 'under_one_roof', 'There Goes the Neighborhood', 'Have Buildingtons complete three different types of workplace.', 'automatons:totem', 'neighborhood'),
 ('rock_bottom', 'breaking_new_ground', 'Rock Bottom', 'Complete a quarry at the dimension\'s bottom, leaving bedrock intact.', 'minecraft:bedrock', 'rock_bottom'),
 ('many_hands_make_light_work', 'there_goes_the_neighborhood', 'Many Hands Make Light Work', 'Complete all twelve profession milestones across your Automaton networks.', 'automatons:pedestal', None),
]
PROFESSIONS = ['builder','lumber','mine','farm','runner','hunter','crafter','fisher','rancher','quarry','healer','guard']
GOALS = {'some_assembly_required','under_one_roof','there_goes_the_neighborhood'}
CHALLENGES = {'rock_bottom','many_hands_make_light_work'}

def criterion(milestone):
 return {'trigger':'automatons:town_milestone','conditions':{'milestone':milestone}}

def main():
 folder = ROOT/'src/main/resources/data/automatons/advancements/town'; folder.mkdir(parents=True,exist_ok=True)
 langpath = ROOT/'src/main/resources/assets/automatons/lang/en_us.json'
 lang = json.loads(langpath.read_text(encoding='utf-8'))
 for key,parent,title,description,icon,milestone in NODES:
  prefix = 'advancements.automatons.'+key
  lang[prefix+'.title'],lang[prefix+'.description'] = title,description
  display = {'icon':{'item':icon},'title':{'translate':prefix+'.title'},'description':{'translate':prefix+'.description'},
    'frame':'challenge' if key in CHALLENGES else 'goal' if key in GOALS else 'task',
    'show_toast':key!='root','announce_to_chat':key in CHALLENGES,'hidden':False}
  data = {'display':display}
  if parent:data['parent']='automatons:town/'+parent
  else:display['background']='minecraft:textures/block/oak_planks.png'
  if key=='root':
   data['criteria']={'raw_shard':{'trigger':'minecraft:inventory_changed','conditions':{'items':[{'items':['automatons:lumite_shard']}]}},'lumina':criterion('harvest_lumina')}
   data['requirements']=[['raw_shard','lumina']]
  elif key=='many_hands_make_light_work':
   data['criteria']={p:criterion(p) for p in PROFESSIONS};data['requirements']=[[p] for p in PROFESSIONS]
  else:data['criteria']={'completed':criterion(milestone)};data['requirements']=[['completed']]
  (folder/(key+'.json')).write_text(json.dumps(data,indent=2)+'\n',encoding='utf-8')
 langpath.write_text(json.dumps(lang,indent=2,ensure_ascii=False)+'\n',encoding='utf-8')
 print('Generated 20 visible advancements.')

if __name__=='__main__':main()
