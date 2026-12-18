"""Current recipes/models. Supplied texture bytes are never rewritten or re-encoded."""
from asset_pixels import RES, write
import json


def recipe(name, ingredients, item, count, unlock):
    write(RES/f'data/automatons/recipes/{name}.json', {'type':'minecraft:crafting_shapeless',
        'ingredients':ingredients,'result':{'item':item,'count':count}})
    write(RES/f'data/automatons/advancements/recipes/{name}.json', {'parent':'minecraft:recipes/root',
        'criteria':{'has_materials':{'trigger':'minecraft:inventory_changed','conditions':{'items':[{'items':[unlock]}]}}},
        'rewards':{'recipes':[f'automatons:{name}']}})


def author():
    recipe('automaton_handbook',[{'item':'minecraft:book'},{'tag':'minecraft:planks'}],
        'automatons:automaton_handbook',1,'minecraft:book')
    write(RES/'assets/automatons/models/item/automaton_handbook.json',
        {'parent':'minecraft:item/generated','textures':{'layer0':'minecraft:item/book'}})
    lang_path=RES/'assets/automatons/lang/en_us.json';lang=json.loads(lang_path.read_text(encoding='utf-8'))
    lang.update({
        'item.automatons.automaton_handbook':'Automaton Handbook',
        'guide.automatons.assembly':'Creation Pedestal assembly',
        'jer.automatons.unenchanted':'1–3 raw shards without enchantments; Fortune increases yield',
        'jer.automatons.tool':'Requires a stone-tier or better pickaxe',
        'jer.automatons.estimate':'Default placement estimate before terrain filtering; server settings may differ',
        'jer.automatons.estimate_short':'Default estimate',
        'jer.automatons.settings':'Y=%s to %s; %s attempts/chunk; vein size %s',
        'jer.automatons.silk':'Silk Touch returns the matching ore block'})
    write(lang_path,lang)
    print('Updated handbook recipe and model.')
if __name__=='__main__':author()
