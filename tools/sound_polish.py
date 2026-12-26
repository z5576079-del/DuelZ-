# Mempertebal rekaman tembakan: dentuman rendah, hentakan awal, pantulan ruang.
# Pakai: python3 sound_polish.py <folder rekaman asli> <folder res/raw>
import sys, subprocess, numpy as np
from scipy.signal import butter, sosfilt, fftconvolve

SRC, OUT = sys.argv[1], sys.argv[2]
SR = 44100
rng = np.random.default_rng(3)

def read(path):
    raw = subprocess.run(['ffmpeg','-v','error','-i',path,'-ac','1','-ar',str(SR),'-f','f32le','-'], capture_output=True, check=True).stdout
    return np.frombuffer(raw, np.float32).astype(float)

def write(path, x):
    subprocess.run(['ffmpeg','-v','error','-y','-f','f32le','-ac','1','-ar',str(SR),'-i','-','-c:a','libvorbis','-q:a','5',path],
                   input=x.astype(np.float32).tobytes(), check=True)

def filt(x, f, kind): return sosfilt(butter(2, f, kind, fs=SR, output='sos'), x)

# nama: (dentuman, hentakan, panjang gema detik, kekuatan gema)
GUNS = {0:(.55,.5,.35,.22), 1:(.95,.6,.55,.30), 2:(.45,.45,.28,.18), 3:(.45,.5,.28,.18), 4:(.70,.55,.45,.26),
        5:(.85,.55,.50,.28), 6:(1.15,.55,.65,.32), 7:(1.05,.55,.60,.30), 8:(1.30,.7,1.00,.40), 9:(.75,.5,.40,.24)}

def shot(i):
    boom, crack, tail, wet = GUNS[i]
    x = read(f'{SRC}/shot_{i}.ogg')
    start = np.argmax(np.abs(x) > 0.05*np.abs(x).max()); x = x[max(0, start-40):]
    x /= np.abs(x).max()+1e-9
    n = len(x) + int(SR*tail*0.5)
    y = np.zeros(n); y[:len(x)] = x
    t = np.arange(n)/SR
    f = 45 + 95*np.exp(-t/0.035)
    y += boom*np.sin(2*np.pi*np.cumsum(f)/SR)*np.exp(-t/(0.06+0.05*boom))*np.minimum(1, t/0.002)
    m = int(SR*0.012)
    y[:m] += crack*filt(rng.standard_normal(m), 2500, 'highpass')*np.exp(-np.arange(m)/(SR*0.0028))
    ir = filt(rng.standard_normal(int(SR*tail)), 2600, 'lowpass')*np.exp(-np.arange(int(SR*tail))/(SR*tail/4.5))
    ir[:int(SR*0.02)] = 0
    for delay, g in ((0.074, 5.0), (0.151, 3.0)):
        k = int(SR*delay)
        if k < len(ir): ir[k] += g
    rev = fftconvolve(filt(y, 120, 'highpass'), ir)[:n]
    y += wet*rev/(np.abs(rev).max()+1e-9)
    y = np.tanh(1.9*y/(np.abs(y).max()+1e-9)*1.25)
    fade = int(SR*0.08); y[-fade:] *= np.linspace(1, 0, fade)
    return 0.97*y/np.abs(y).max()

for i in GUNS:
    write(f'{OUT}/shot_{i}.ogg', shot(i))
    print(i, round(len(read(f'{OUT}/shot_{i}.ogg'))/SR, 2))
