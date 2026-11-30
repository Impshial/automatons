"""Original mono arcane burst: deep pressure rush and bass-heavy irregular crackle.

Uses numpy and the libsndfile bundled in soundfile 0.13.1 (build/audio-tools).
No Minecraft or third-party audio samples are copied into the mod.
"""
from pathlib import Path
import ctypes as c
import json
import numpy as np

root = Path(__file__).resolve().parents[1]
rate, duration = 48000, 1.8
t = np.arange(round(rate * duration)) / rate
rng = np.random.default_rng(1410)
freq = np.fft.rfftfreq(len(t), 1/rate)
def noise_band(low, high):
    noise = rng.normal(size=len(t))
    filt = (1-np.exp(-(freq/max(1,low))**4))*np.exp(-(freq/high)**4)
    value = np.fft.irfft(np.fft.rfft(noise)*filt,len(t))
    return value/max(.001,np.std(value))
# Deep non-tonal pressure wave. Independent noise bands prevent metallic ringing.
low_air, upper_air=noise_band(45,210),noise_band(180,850)
whoosh=(1.15*low_air+.55*upper_air)*(1-np.exp(-t/.009))*np.exp(-t/.31)
rumble=.55*noise_band(25,95)*(1-np.exp(-t/.005))*np.exp(-t/.4)
static_envelope=np.zeros(len(t))
for _ in range(44):
    start=float(rng.uniform(.005,1.15));width=float(rng.uniform(.003,.018))
    static_envelope+=float(rng.uniform(.2,.65))*np.exp(-((t-start)/width)**2)*np.exp(-start/.6)
static=.20*noise_band(850,3000)*static_envelope
# A diffuse low airy tail; no oscillators, struck notes or repeating delayed echoes.
tail=.18*noise_band(100,420)*(1-np.exp(-t/.08))*np.exp(-t/.45)
mix=np.tanh((whoosh+rumble+static+tail)*.75)
mix*=np.minimum(1,(duration-t)/.18)
mix*=.80/np.max(np.abs(mix))
mix=np.ascontiguousarray(mix,dtype=np.float32)

class Info(c.Structure):
    _fields_=[('frames',c.c_int64),('samplerate',c.c_int),('channels',c.c_int),
              ('format',c.c_int),('sections',c.c_int),('seekable',c.c_int)]
lib=c.CDLL(str(root/'build/audio-tools/_soundfile_data/libsndfile_x64.dll'))
lib.sf_open.argtypes=[c.c_char_p,c.c_int,c.POINTER(Info)];lib.sf_open.restype=c.c_void_p
lib.sf_writef_float.argtypes=[c.c_void_p,c.POINTER(c.c_float),c.c_int64];lib.sf_writef_float.restype=c.c_int64
lib.sf_readf_float.argtypes=[c.c_void_p,c.POINTER(c.c_float),c.c_int64];lib.sf_readf_float.restype=c.c_int64
lib.sf_close.argtypes=[c.c_void_p];lib.sf_close.restype=c.c_int
path=root/'src/main/resources/assets/automatons/sounds/guard_burst.ogg'
path.parent.mkdir(parents=True,exist_ok=True)
info=Info(0,rate,1,0x200000|0x0060,0,0) # OGG/Vorbis, mono for positional attenuation.
handle=lib.sf_open(str(path).encode(),0x20,c.byref(info));assert handle
assert lib.sf_writef_float(handle,mix.ctypes.data_as(c.POINTER(c.c_float)),len(mix))==len(mix)
assert lib.sf_close(handle)==0
info=Info();handle=lib.sf_open(str(path).encode(),0x10,c.byref(info));assert handle
decoded=np.empty(info.frames,dtype=np.float32)
assert lib.sf_readf_float(handle,decoded.ctypes.data_as(c.POINTER(c.c_float)),info.frames)==info.frames
lib.sf_close(handle)
peak=float(np.max(np.abs(decoded))); rms=float(np.sqrt(np.mean(decoded[:rate]**2)))
assert info.channels==1 and info.samplerate==rate and peak<.99 and -.1<info.frames/rate-duration<.1
assert -18<20*np.log10(rms)<-6
sounds=root/'src/main/resources/assets/automatons/sounds.json'
data=json.loads(sounds.read_text())
data['guard_burst']={'subtitle':'subtitles.automatons.guard_burst',
    'sounds':[{'name':'automatons:guard_burst','attenuation_distance':16,'preload':True}]}
sounds.write_text(json.dumps(data,indent=2)+'\n',encoding='utf-8')
spectrum=np.abs(np.fft.rfft(decoded))**2
spectrum_hz=np.fft.rfftfreq(len(decoded),1/rate)
centroid=float(np.sum(spectrum*spectrum_hz)/np.sum(spectrum))
report=dict(spectral_centroid_hz=round(centroid,1),path=str(path),seconds=info.frames/rate,channels=info.channels,sample_rate=rate,
    decoded_peak=peak,first_second_rms_dbfs=round(float(20*np.log10(rms)),2),
    originality='Procedurally synthesized; no sampled sound assets',subjective_listening='Not performed')
(root/'build/01410-audio.json').write_text(json.dumps(report,indent=2)+'\n',encoding='utf-8')
print(json.dumps(report,indent=2))
