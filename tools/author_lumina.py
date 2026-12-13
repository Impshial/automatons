"""0.6 native pixel assets and final recipe graph. Reproducible; no filtering or external art."""
from asset_pixels import *
FAMILIES=('storage','lumber','speed','efficiency','mining')
def hammer():
    if (RES/"assets/automatons/textures/item/hammer.png").exists():return
    # Handle axis NE/SW; compact steel head perpendicular to it. Each character is one source pixel.
    rows=[
    '................','........#.......','.......#HH#.....','......#HLMM#....',
    '.......#LMMM#...','........#LMMH#..','.......#WB#HH#..','......#WB#..#...',
    '.....#WB#.......','....#WB#........','...#WB#.........','..#WB#..........',
    '.#WB#...........','.#B#............','..#.............','................']
    colors={'.':(0,0,0,0),'#':rgb('303039'),'H':rgb('d4d6d7'),'L':rgb('a7a9ad'),
            'M':rgb('777b82'),'W':rgb('b57c43'),'B':rgb('774b29')}
    pixels=[[colors[c] for c in row] for row in rows]
    assert all(len(row)==16 for row in pixels)
    png(RES/'assets/automatons/textures/item/hammer.png',pixels)
    png(ART/'hammer-native.png',pixels)
    png(ART/'hammer-pixel-preview.png',[[pixel for pixel in row for _ in range(16)] for row in pixels for _ in range(16)])
    write(ART/'hammer-pixels.json',{'palette':{k:list(v) for k,v in colors.items()},'rows':rows})
def author():
    hammer()
    retired=['upgrade_plate']+[f'{f}_{tier}' for f in FAMILIES for tier in (1,2)]
    for source in [RES, ROOT/'src/generated/resources']:
        for name in retired:
            for directory in ['recipes','advancements/recipes']:
                (source/f'data/automatons/{directory}/{name}.json').unlink(missing_ok=True)
    for p in (RES/'data/automatons/recipes').glob('*.json'):
        data=json.loads(p.read_text(encoding='utf-8'))
        serialized=json.dumps(data).replace('minecraft:amethyst_shard','luminancy:infused_lumite_shard')
        data=json.loads(serialized)
        write(p,data)
        if data['type'].startswith('minecraft:crafting_'):
            ingredient={'automaton_core':'luminancy:lumina_core',
                'pedestal':'luminancy:lumina_core','totem':'luminancy:lumina_core','wand':'luminancy:lumina_core'}.get(p.stem,'minecraft:iron_ingot')
            write(RES/f'data/automatons/advancements/recipes/{p.stem}.json',{'parent':'minecraft:recipes/root','criteria':{'has_materials':{
                'trigger':'minecraft:inventory_changed','conditions':{'items':[{'items':[ingredient]}]}}},'rewards':{'recipes':['automatons:'+p.stem]}})
    p=RES/'assets/automatons/lang/en_us.json'
    lang={k:v.replace('Magica','Lumina') for k,v in json.loads(p.read_text(encoding='utf-8')).items()}
    lang.update({'jei.automatons.infusion':'Lumina Infusion','jei.automatons.infusion.cost':'%s Lumina per shard',
        'jei.automatons.infusion.help':'One shard per corner. Stay within %s blocks. Four corners share the transfer rate.'})
    for name in retired:
        label=lang.get('item.automatons.'+name,name)
        while label.startswith('Retired '):label=label[8:]
        lang['item.automatons.'+name]='Retired '+label
        lang.pop('tooltip.automatons.'+name,None)
    write(p,lang)
    from author_current_run import author as current_author
    current_author()
    print('Authored hammer, recipes and fuel data.')
if __name__=='__main__':author()

