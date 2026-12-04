"""Generate the original quiet scooter motor sounds; no external recordings."""
from pathlib import Path
import json
import subprocess
import wave
import numpy as np

ROOT = Path(__file__).resolve().parents[1]
ENCODER = Path('C:/Program Files/Steinberg/Cubase 15/Externals/FFmpeg/5.1.1/ffmpeg.exe')
OUT = ROOT / 'src/main/resources/assets/automatons/sounds'
SCRATCH = ROOT / 'build/scooter-audio'
SCRATCH.mkdir(parents=True, exist_ok=True)
OUT.mkdir(parents=True, exist_ok=True)
rate = 44100
for name, duration in [('start', .65), ('run', 2), ('coast', 1.2)]:
    t = np.arange(int(rate * duration)) / rate
    if name == 'run':
        phase = 2 * np.pi * 104 * t
        envelope = .75 + .07 * np.sin(2 * np.pi * 3 * t)
    else:
        frequency = 70 + 65 * (1 - np.exp(-t * 7)) if name == 'start' else 65 + 70 * np.exp(-t * 3)
        phase = 2 * np.pi * np.cumsum(frequency) / rate
        envelope = np.minimum(1, t / .04) * np.minimum(1, (duration - t) / .18)
        if name == 'coast':
            envelope *= np.exp(-t * 1.3)
    signal = envelope * (.18 * np.sin(phase) + .045 * np.sin(phase * 2) + .018 * np.sin(phase * 4))
    wav = SCRATCH / f'{name}.wav'
    with wave.open(str(wav), 'wb') as file:
        file.setnchannels(1)
        file.setsampwidth(2)
        file.setframerate(rate)
        file.writeframes((signal * 32767).astype('<i2').tobytes())
    subprocess.run([str(ENCODER), '-hide_banner', '-loglevel', 'error', '-y', '-i', str(wav), '-c:a', 'libvorbis', '-q:a', '4', str(OUT / f'scooter_{name}.ogg')], check=True)

assets = ROOT / 'src/main/resources/assets/automatons'
soundfile = assets / 'sounds.json'
sounds = json.loads(soundfile.read_text(encoding='utf-8-sig'))
languagefile = assets / 'lang/en_us.json'
language = json.loads(languagefile.read_text(encoding='utf-8-sig'))
for name, caption in [('start', 'Scooter starts'), ('run', 'Scooter motor'), ('coast', 'Scooter coasts')]:
    key = f'scooter_{name}'
    sounds[key] = {'subtitle': f'subtitles.automatons.{key}', 'sounds': [{'name': f'automatons:{key}', 'attenuation_distance': 8, 'preload': True}]}
    language[f'subtitles.automatons.{key}'] = caption
language['entity.automatons.utility_scooter'] = 'Utility Scooter'
language['item.automatons.utility_scooter'] = 'Utility Scooter'
language['key.automatons.machine_engine'] = 'Vehicle Engine'
soundfile.write_text(json.dumps(sounds, indent=2) + '\n', encoding='utf-8')
languagefile.write_text(json.dumps(language, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')
