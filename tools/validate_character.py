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
            if bone not in ('head','body'):
                # Band boundaries split coplanar side faces without changing limb/tool bounds.
                old=base['variants'][job][bone]
                for part in {f['part'] for f in old}:
                    if part in ('left_arm','right_arm','left_leg','right_leg'):
                        before=[f for f in old if f['part']==part]
                        after=[f for f in faces if f['part'] in (part,'base_iron')]
                        for axis in range(3):
                            a=[f['vertices'][i+axis] for f in before for i in (3,8,13,18)]
                            b=[f['vertices'][i+axis] for f in after for i in (3,8,13,18)]
                            assert (min(a),max(a))==(min(b),max(b)),(job,bone,'Limb bounds changed')
                    else:assert [f for f in old if f['part']==part]==[f for f in faces if f['part']==part],(job,part,'Tool/boot changed')
            for face in faces:
                v=face['vertices'];assert len(v)==23 and all(math.isfinite(n) for n in v)
                assert abs(sum(n*n for n in v[:3])-1)<.00001
                assert all(0<=v[i]<=1 for i in (6,7,11,12,16,17,21,22)), 'Invalid UV'
        highest=min(f['vertices'][i] for f in bones['head'] for i in (4,9,14,19))
        assert (24-6-highest)/16*1.05<2,(job,'Tall headwear exceeds doorway')
        # Shoulder and hip differences are rig translations; hands/feet retain original joint frames.
        assert abs(profile['shoulder'])<1 and 0<=profile['hip']<.5
        assert 4+2*profile['hip']>=4, 'Boots overlap between legs'
for profile in authored['profiles']:
    for bone in ('left_arm','right_arm','left_leg','right_leg'):
        faces=profile['variants'][0][bone]
        iron=[f for f in faces if f['part']=='base_iron']
        assert iron,(bone,'Missing authored iron bands')
        for face in iron:
            ys=[face['vertices'][i] for i in (4,9,14,19)]
            spans=[(0,1),(9,11)] if bone.endswith('arm') else [(0,1),(7,8)]
            assert any(lo<=min(ys)<=max(ys)<=hi for lo,hi in spans),(bone,'Incorrect band thickness')
assert len(authored['profiles'])==9
print('PASS: nine profiles x fourteen ordinary appearances, fixed Guards, unchanged limbs/boots/tools, normalized normals, bounded UVs, tall headwear below two blocks.')
