"""Validate emissive coverage without changing or resampling the supplied ore PNGs."""
from pathlib import Path
from collections import Counter
import hashlib,json
root=Path(__file__).resolve().parents[1]
assets=root/'src/main/resources/assets/automatons'
manifest=json.loads((root/'reference/current-run/ore-emissive-pixels.json').read_text())
for kind,model_name in [('stone','lumite_ore'),('deepslate','deepslate_lumite_ore')]:
    name=f'lumite_ore_{kind}_texture'; entry=manifest[name]
    png=assets/f'textures/block/{name}.png'
    assert png.read_bytes()==(root/entry['source']).read_bytes()
    assert hashlib.sha256(png.read_bytes()).hexdigest()==entry['sha256']
    pixels={tuple(p) for p in entry['pixels']}
    assert len(pixels)==len(entry['pixels'])==59
    assert pixels=={tuple(p) for p in entry['cavity_pixels']}, 'Entire purple interior must glow, with no stone pixels'
    model=json.loads((assets/f'models/block/{model_name}.json').read_text())
    assert model['textures']['ore']==f'automatons:block/{name}'
    base,*glow=model['elements']
    assert base['from']==[0,0,0] and base['to']==[16,16,16] and 'forge_data' not in base
    assert set(base['faces'])==set(['north','south','east','west','up','down'])
    faces={side:Counter() for side in base['faces']}
    for element in glow:
        assert element['shade'] is False
        assert element['forge_data']=={'block_light':15,'sky_light':15,'ambient_occlusion':False}
        assert len(element['faces'])==1
        for side,face in element['faces'].items():
            u,v,x,y=face['uv']
            assert (x,y)==(u+1,v+1) and face['texture']=='#ore' and face['cullface']==side
            faces[side][(u,v)]+=1
    for side,coverage in faces.items():
        assert coverage==Counter({pixel:1 for pixel in pixels}),(kind,side)
    print(f'PASS: {kind}: 59 glowing purple pixels on all six faces, normal rock background, original PNG unchanged')
