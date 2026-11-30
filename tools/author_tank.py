"""Code-native tank: opaque purple rails and optically clear panels; the renderer animates the frame glow."""
from pathlib import Path
import json

def tank_model():
    elements = []
    def box(start, end, texture):
        elements.append({'from': start, 'to': end, 'faces': {
            face: {'texture': '#'+texture, 'uv': [0,0,end[2]-start[2] if face in ('west','east') else end[0]-start[0], end[2]-start[2] if face in ('up','down') else end[1]-start[1]]} for face in ('north','south','west','east','up','down')}})
    for x in (0,15):
        for z in (0,15):
            box([x,0,z],[x+1,16,z+1],'frame')
    for y in (0,15):
        for z in (0,15): box([1,y,z],[15,y+1,z+1],'frame')
        for x in (0,15): box([x,y,1],[x+1,y+1,15],'frame')
    return {'parent':'minecraft:block/block','render_type':'minecraft:cutout',
            'textures':{'frame':'minecraft:block/purple_concrete',
                        'particle':'minecraft:block/purple_concrete'},'elements':elements}

if __name__ == '__main__':
    target=Path(__file__).resolve().parents[1]/'src/main/resources/assets/automatons/models/block/tank.json'
    target.write_text(json.dumps(tank_model(),indent=2)+'\n',encoding='utf-8')
    print(target)
