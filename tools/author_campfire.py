"""Build the Lumina campfire from vanilla animation texels, changing only flame hue.

Uses Pillow, like the other asset preview tools. Never run the broad town asset
builder just to update this texture: it also authors unrelated recipes and models.
"""
from pathlib import Path
from io import BytesIO
import argparse
import colorsys
import json
import zipfile
from PIL import Image
from asset_pixels import ROOT, atomic_write

RES = ROOT/'reference/disabled-town-content/src/main/resources'

DEFAULT_GAME = Path('C:/Users/impsh/curseforge/minecraft/Install/versions/1.20.1/1.20.1.jar')
TEXTURE = 'assets/automatons/textures/block/lumina_campfire_fire.png'
VANILLA = 'assets/minecraft/textures/block/campfire_fire.png'


def generate(archive):
    source = Image.open(BytesIO(archive.read(VANILLA))).convert('RGBA')
    assert source.size == (16, 128), 'Expected Minecraft 1.20.1 campfire animation'
    pixels = []
    for r, g, b, a in source.getdata():
        if a == 0:
            pixels.append((r, g, b, a))
            continue
        _, saturation, brightness = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
        purple = colorsys.hsv_to_rgb(275 / 360, saturation, brightness)
        pixels.append(tuple(round(channel * 255) for channel in purple) + (a,))
    result = Image.new('RGBA', source.size)
    result.putdata(pixels)
    output = BytesIO()
    result.save(output, format='PNG')
    destination = RES / TEXTURE
    destination.parent.mkdir(parents=True, exist_ok=True)
    atomic_write(destination, output.getvalue())
    # Keep vanilla frame order and playback speed byte-for-byte.
    atomic_write(destination.with_suffix('.png.mcmeta'), archive.read(VANILLA + '.mcmeta'))
    return result


def verify(archive):
    source = Image.open(BytesIO(archive.read(VANILLA))).convert('RGBA')
    result = Image.open(RES / TEXTURE).convert('RGBA')
    assert result.size == source.size
    assert result.getchannel('A').tobytes() == source.getchannel('A').tobytes(), 'Flame silhouette changed'
    assert (RES / (TEXTURE + '.mcmeta')).read_bytes() == archive.read(VANILLA + '.mcmeta')
    for original, tinted in zip(source.getdata(), result.getdata()):
        if original[3] == 0:
            assert original == tinted
            continue
        _, s, v = colorsys.rgb_to_hsv(*(c / 255 for c in original[:3]))
        expected = tuple(round(c * 255) for c in colorsys.hsv_to_rgb(275 / 360, s, v)) + (original[3],)
        assert tinted == expected, 'Only the hue may change'
    for name in ('campfire', 'campfire_off'):
        expected = json.loads(archive.read(f'assets/minecraft/models/block/{name}.json'))
        expected['render_type'] = 'minecraft:cutout'
        if name == 'campfire':
            expected['textures']['fire'] = 'automatons:block/lumina_campfire_fire'
        actual = json.loads((RES / f'assets/automatons/models/block/lumina_{name}.json').read_text())
        assert actual == expected, 'Vanilla geometry, logs, UVs or display transforms changed'
    print('PASS: all 8 vanilla flame frames retain exact pixels, alpha, brightness and timing; only hue changes. Vanilla campfire models and log textures match.')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--game', type=Path, default=DEFAULT_GAME)
    parser.add_argument('--check', action='store_true')
    args = parser.parse_args()
    with zipfile.ZipFile(args.game) as archive:
        if not args.check:
            generate(archive)
        verify(archive)
