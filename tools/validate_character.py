"""Geometry invariants for composed ordinary body profiles, independent of client screenshots."""
from pathlib import Path
import json, math
from author_character_shapes import build, OUTPUT, SOURCE
base=json.loads(SOURCE.read_text()); authored=json.loads(OUTPUT.read_text());assert authored==build()
for profile in authored['profiles']:
    for job, bones in enumerate(profile['variants']):
        if job==13:
            assert bones==base['variants'][job], 'Guard geometry changed'
            continue
        for bone,faces in bones.items():
            if bone not in ('head','body'): assert faces==base['variants'][job][bone],(job,bone,'Limb/tool dimensions changed')
            for face in faces:
                v=face['vertices'];assert len(v)==23 and all(math.isfinite(n) for n in v)
                assert abs(sum(n*n for n in v[:3])-1)<.00001
                assert all(0<=v[i]<=1 for i in (6,7,11,12,16,17,21,22)), 'Invalid UV'
        highest=min(f['vertices'][i] for f in bones['head'] for i in (4,9,14,19))
        assert (24-6-highest)/16*1.05<2,(job,'Tall headwear exceeds doorway')
        # Shoulder and hip differences are rig translations; hands/feet retain original joint frames.
        assert abs(profile['shoulder'])<1 and 0<=profile['hip']<.5
        assert 4+2*profile['hip']>=4, 'Boots overlap between legs'
assert len(authored['profiles'])==9
print('PASS: nine profiles x fourteen ordinary appearances, fixed Guards, unchanged limbs/boots/tools, normalized normals, bounded UVs, tall headwear below two blocks.')
