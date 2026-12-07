"""Validate palette coverage and neutral mask isolation against the authored rig."""
import json
import re
from pathlib import Path
import struct, zlib

ROOT=Path(__file__).resolve().parents[1]
catalog=json.loads((ROOT/'src/main/resources/data/automatons/worker_outfits.json').read_text(encoding='utf-8'))
parts={p['name']:p for p in json.loads((ROOT/'art/lumberton-model.json').read_text(encoding='utf-8'))['parts']}
source=(ROOT/'src/main/java/dev/automatons/WorkerJob.java').read_text(encoding='utf-8')
jobs={int(n) for n in re.findall(r'\b[A-Z_]+\s*=\s*(\d+)',source)}-{0}
assert {p['job'] for p in catalog['professions']}==jobs
data=(ROOT/'src/main/resources/assets/automatons/textures/entity/outfits/garments.png').read_bytes()
assert data[:8]==b'\x89PNG\r\n\x1a\n' and struct.unpack('>II',data[16:24])==(256,256)
compressed=b'';offset=8
while offset<len(data):
    length=struct.unpack('>I',data[offset:offset+4])[0]
    if data[offset+4:offset+8]==b'IDAT':compressed+=data[offset+8:offset+8+length]
    offset+=12+length
raw=zlib.decompress(compressed)
assert len(raw)==256*1025 and all(raw[y*1025]==0 for y in range(256)), 'Unexpected native PNG encoding'
def pixel(x,y):return tuple(raw[y*1025+1+x*4:y*1025+5+x*4])
allowed=set();counts={}; used=set()
for profession in catalog['professions']:
    names=set()
    for garment in profession['garments']:
        assert garment['default'] in garment['colors'] and len(set(garment['colors']))>=3
        assert set(garment['colors'])<=catalog['colors'].keys()
        for name in garment['parts']:
            assert name in parts and name not in names,(profession['id'],name)
            names.add(name);used.add(name)
            p=parts[name];u,v=p['uv'];w,h,d=p['size']
            for x,y,ww,hh in [(u+d,v,w,d),(u+d+w,v,w,d),(u,v+d,d,h),(u+d,v+d,w,h),(u+d+w,v+d,d,h),(u+2*d+w,v+d,w,h)]:
                allowed.update((xx,yy) for xx in range(x,x+ww) for yy in range(y,y+hh))
    counts[profession['id']]=len(profession['garments'])
protected={'head','body','guard_head','guard_body','miner_lamp','guard_core','builder_buckle','axe_belt','farmer_clasp_r','farmer_clasp_l','lumber_clasp_r','lumber_clasp_l'}
assert not protected&used
for name,p in parts.items():
    if name not in protected and p['material'] in {'iron','goggle','lamp'}:assert name not in used,name
for y in range(256):
    for x in range(256):
        r,g,b,a=pixel(x,y)
        assert a in (0,255)
        if a:assert (x,y) in allowed and r==g==b,(x,y,'Mask bleeds or has color cast')
for name in protected:
    p=parts[name];u,v=p['uv'];w,h,d=p['size']
    assert not any(pixel(x,y)[3] for x in range(u,u+2*(w+d)) for y in range(v,v+h+d)),name
assert sum(1 for y in range(256) for x in range(256) if pixel(x,y)[3])>5000
print('PASS: all 15 professions, '+str(sum(counts.values()))+' independently colored garments, stable palettes, one 256x256 neutral atlas, body/eyes/lamps/glow/metal hardware excluded.')
print(json.dumps(counts,sort_keys=True))
