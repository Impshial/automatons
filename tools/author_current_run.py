"""Current recipes/models. Supplied texture bytes are never rewritten or re-encoded."""
from asset_pixels import ROOT, RES, write
import json, hashlib

def fuel_textures():
    for kind, expected in {
        'coal':'9919774fa5dba825e5592683b93298d576bf5af1438b96e16024704ed431a8db',
        'charcoal':'b129136e26ced6e0d7026dab57ee5622f21412b14f1985f0c5ff5a8a04bc7c99'
    }.items():
        data=(ROOT/f'reference/fuel-pieces-0.7.4/piece_of_{kind}.png').read_bytes()
        assert hashlib.sha256(data).hexdigest()==expected
        assert data[:8]==b'\x89PNG\r\n\x1a\n' and int.from_bytes(data[16:20],'big')==16 and int.from_bytes(data[20:24],'big')==16
        target=RES/f'assets/automatons/textures/item/{kind}_piece.png'
        if not target.exists() or target.read_bytes()!=data:target.write_bytes(data)
        write(RES/f'assets/automatons/models/item/{kind}_piece.json',
            {'parent':'minecraft:item/generated','textures':{'layer0':f'automatons:item/{kind}_piece'}})


def recipe(name, ingredients, item, count, unlock):
    write(RES/f'data/automatons/recipes/{name}.json', {'type':'minecraft:crafting_shapeless',
        'ingredients':ingredients,'result':{'item':item,'count':count}})
    write(RES/f'data/automatons/advancements/recipes/{name}.json', {'parent':'minecraft:recipes/root',
        'criteria':{'has_materials':{'trigger':'minecraft:inventory_changed','conditions':{'items':[{'items':[unlock]}]}}},
        'rewards':{'recipes':[f'automatons:{name}']}})


def author():

    fuel_textures()
    for kind in ['coal','charcoal']:
        piece=f'automatons:{kind}_piece';parent=f'minecraft:{kind}'
        recipe(f'{kind}_pieces',[{'item':parent}],piece,8,parent)
        recipe(f'{kind}_from_pieces',[{'item':piece} for _ in range(8)],parent,1,piece)
        write(RES/f'assets/automatons/models/item/{kind}_piece.json',
            {'parent':'minecraft:item/generated','textures':{'layer0':f'automatons:item/{kind}_piece'}})
    recipe('automaton_handbook',[{'item':'minecraft:book'},{'tag':'minecraft:planks'}],
        'automatons:automaton_handbook',1,'minecraft:book')
    write(RES/'assets/automatons/models/item/automaton_handbook.json',
        {'parent':'minecraft:item/generated','textures':{'layer0':'minecraft:item/book'}})
    lang_path=RES/'assets/automatons/lang/en_us.json';lang=json.loads(lang_path.read_text(encoding='utf-8'))
    lang.update({'item.automatons.coal_piece':'Piece of Coal','item.automatons.charcoal_piece':'Piece of Charcoal',
        'item.automatons.automaton_handbook':'Automaton Handbook',
        'guide.automatons.assembly':'Creation Pedestal assembly',
        'jer.automatons.unenchanted':'1–3 raw shards without enchantments; Fortune increases yield',
        'jer.automatons.tool':'Requires a stone-tier or better pickaxe',
        'jer.automatons.estimate':'Default placement estimate before terrain filtering; server settings may differ',
        'jer.automatons.estimate_short':'Default estimate',
        'jer.automatons.settings':'Y=%s to %s; %s attempts/chunk; vein size %s',
        'jer.automatons.silk':'Silk Touch returns the matching ore block'})
    write(lang_path,lang)
    print('Authored fuel/book recipes and supplied-texture ore models without changing any PNG.')


if __name__=='__main__':author()
