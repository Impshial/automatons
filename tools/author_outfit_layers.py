"""Bake one reusable neutral clothing atlas. Palette IDs live in the shipped catalog."""
import json
from pathlib import Path
from asset_pixels import canvas, png, RES
from worker_outfits import pixel

ROOT = Path(__file__).resolve().parents[1]
CATALOG = ROOT/'src/main/resources/data/automatons/worker_outfits.json'


def author(parts):
    catalog = json.loads(CATALOG.read_text(encoding='utf-8'))
    by_name = {p['name']: p for p in parts}
    atlas = canvas(256, 256)
    used = set()
    for job in catalog['professions']:
        for garment in job['garments']:
            for name in garment['parts']:
                assert name in by_name, name
                if name in used:
                    continue
                used.add(name)
                p = by_name[name]
                u,v = p['uv']; w,h,d = p['size']
                for x,y,ww,hh in [(u+d,v,w,d),(u+d+w,v,w,d),(u,v+d,d,h),
                                   (u+d,v+d,w,h),(u+d+w,v+d,d,h),(u+2*d+w,v+d,w,h)]:
                    for py in range(hh):
                        for px in range(ww):
                            # Small painted insignia/trim; most armor stays exposed metal.
                            if name.startswith('guard_shoulder') and not (1 <= px < ww-1 and 1 <= py <= 2):
                                continue
                            if name.startswith('guard_helmet') and not (py == hh-1):
                                continue
                            r,g,b,_ = pixel(p['material'],px,py)
                            # Preserve plaid/camouflage and material shadows without a hue cast.
                            tones = sorted({sum(pixel(p['material'],xx,yy)[:3]) for xx in range(12) for yy in range(12)})
                            tone = tones.index(r+g+b)
                            gray = [115,198,255][min(2,tone)]
                            # Woven seams at garment edges, not on metal painted markings.
                            if not name.startswith('guard_helmet') and not name.startswith('guard_shoulder'):
                                if (px == 0 or px == ww-1 or py == hh-1) and (px+py)%2 == 0:
                                    gray = min(255,gray+28)
                            atlas[y+py][x+px] = (gray,gray,gray,255)
    png(RES/'assets/automatons/textures/entity/outfits/garments.png',atlas)


if __name__ == '__main__':
    author(json.loads((ROOT/'art/lumberton-model.json').read_text(encoding='utf-8'))['parts'])
