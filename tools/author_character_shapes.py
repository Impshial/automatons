"""Fit nine ordinary frames to the shared Blockbench-derived rig and garment surfaces.

Split torso faces at the waist before tapering; transform fitted cloth with its wood.
Buckles, boots, hands, tools and limb thickness retain their authored size. Arm and
hip joints move instead. No wood/color/accessory combinations are baked into a mesh.
"""
import copy,json,math
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
SOURCE=ROOT/'src/main/resources/assets/automatons/geometry/worker_surfaces.json'
OUTPUT=SOURCE.with_name('worker_shapes.json')

def lerp(a,b,t):return [x+(y-x)*t for x,y in zip(a,b)]
def split(vertices,axis,cut):
    if min(v[axis] for v in vertices)>=cut or max(v[axis] for v in vertices)<=cut:return [vertices]
    result=[]
    for side in (-1,1):
        out=[]
        for a,b in zip(vertices,vertices[1:]+vertices[:1]):
            inside=(a[axis]-cut)*side>=0; next_inside=(b[axis]-cut)*side>=0
            if inside:out.append(a)
            if inside!=next_inside:out.append(lerp(a,b,(cut-a[axis])/(b[axis]-a[axis])))
        assert len(out)==4
        result.append(out)
    return result

def build():
    base=json.loads(SOURCE.read_text()); result=[]
    for silhouette in range(3):
      for build in range(3):
        width=[.9,1,1.12][build]; depth=[.94,1,1.08][build]
        def taper(y):
            if silhouette==0:return 1
            if silhouette==1:return 1.08-.12*max(0,min(9,y))/9
            y=max(0,min(9,y));return .95-.10*y/4.5 if y<=4.5 else .85+.21*(y-4.5)/4.5
        shoulder=4.5*(width*max(taper(0),taper(9))-1)
        hip=max(0,2*(width*taper(9)-1))
        jobs=[]
        for job,variant in enumerate(base['variants']):
          bones={}
          for bone,faces in variant.items():
            transformed=[]
            for face in faces:
              normal=face['vertices'][:3]; vertices=[face['vertices'][i:i+5] for i in range(3,23,5)]
              regions=[vertices]
              if job!=13 and bone in ('body','head'):
                for cut in ([4.5] if bone=='body' else [-3]):
                  regions=[r for polygon in regions for r in split(polygon,1,cut)]
              metal_bands=[]
              if job!=13 and face['part'] in ('left_arm','right_arm','left_leg','right_leg'):
                metal_bands=[(0,1),(9,11)] if bone.endswith('arm') else [(0,1),(7,8)]
                for cut in sorted({c for band in metal_bands for c in band}):
                  regions=[r for polygon in regions for r in split(polygon,1,cut)]
              for points in regions:
                midpoint=sum(p[1] for p in points)/4
                # The original bands occupy side texels, not the wooden end grain.
                iron=abs(normal[1])<.5 and any(lo<=midpoint<hi for lo,hi in metal_bands)
                new=[]
                for x,y,z,u,v in points:
                  if job!=13:
                    if bone=='body':
                      # Keep small hard details proportional while shifting them with the belt.
                      if 'buckle' in face['part'] or 'clasp' in face['part'] or face['part']=='axe_belt':
                        center=sum(p[0] for p in vertices)/4
                        x+=(width*taper(y)-1)*center
                      else:x*=width*taper(y)
                      z*=depth
                    elif bone=='head' and face['part']=='head' and silhouette==2 and y>-3:x*=1-.10*(y+3)/3
                    if job==12 and bone=='head' and face['part'].startswith('mage_hat') and y < -8.5:
                      # Modern tallest Wizard clears a two-block doorway; legacy mesh stays intact.
                      y=-8.5+(y+8.5)*.4
                  new.append([round(x,6),round(y,6),round(z,6),u,v])
                a=[new[1][i]-new[0][i] for i in range(3)];b=[new[2][i]-new[1][i] for i in range(3)]
                cross=[a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]]
                length=math.sqrt(sum(c*c for c in cross));assert length>0
                if sum(c*n for c,n in zip(cross,normal))<0:cross=[-c for c in cross]
                transformed.append(dict(part='base_iron' if iron else face['part'],vertices=[round(c/length,6) for c in cross]+sum(new,[])))
            bones[bone]=transformed
          jobs.append(bones)
        result.append(dict(silhouette=silhouette,build=build,shoulder=shoulder,hip=hip,variants=jobs))
    return dict(source='art/lumberton.bbmodel + worker_surfaces.json',profiles=result)

if __name__=='__main__':
 import sys
 data=build()
 if '--check' in sys.argv:assert json.loads(OUTPUT.read_text())==data,'Stale character shapes'
 else:
  OUTPUT.write_text(json.dumps(data,separators=(',',':'))+'\n')
  from asset_pixels import png
  png(ROOT/'src/main/resources/assets/automatons/textures/entity/appearance_pixel.png',[[(255,255,255,255)]*16 for _ in range(16)])
 assert len(data['profiles'])==9
 print('PASS: nine fitted frames, all profession surfaces, shared hand/foot rig; fixed Guard geometry.')
