# rasterizer perangkat lunak kecil: OBJ+MTL -> PNG (z-buffer, supersampling)
import numpy as np, os
from PIL import Image

def load(path):
    mats, cur = {}, None
    for l in open(path[:-3] + 'mtl'):
        p = l.split()
        if not p: continue
        if p[0] == 'newmtl': cur = p[1]; mats[cur] = [0.5, 0.5, 0.5]
        elif p[0] == 'Kd': mats[cur] = [float(x) for x in p[1:4]]
    V, T, C, N = [], [], [], []
    m = [0.5]*3; mname = ''
    for l in open(path):
        p = l.split()
        if not p: continue
        if p[0] == 'v': V.append([float(x) for x in p[1:4]])
        elif p[0] == 'usemtl': mname = p[1]; m = mats.get(mname, [0.5]*3)
        elif p[0] == 'f':
            idx = [int(q.split('/')[0]) - 1 for q in p[1:]]
            for i in range(1, len(idx)-1):
                T.append([idx[0], idx[i], idx[i+1]]); C.append(m); N.append(mname)
    return np.array(V), np.array(T), np.array(C), N

def srgb(c): return np.power(np.clip(c, 0, 1), 1/2.2)

def raster(img, zbuf, P, Z, cols):
    """P: (n,3,2) piksel, Z: (n,3) 1/z (besar = dekat), cols: (n,3,3) warna per sudut"""
    H, W = zbuf.shape
    for tri, iz, col in zip(P, Z, cols):
        x0 = max(int(np.floor(tri[:,0].min())), 0); x1 = min(int(np.ceil(tri[:,0].max())), W-1)
        y0 = max(int(np.floor(tri[:,1].min())), 0); y1 = min(int(np.ceil(tri[:,1].max())), H-1)
        if x1 < x0 or y1 < y0: continue
        (ax,ay),(bx,by),(cx,cy) = tri
        d = (by-cy)*(ax-cx) + (cx-bx)*(ay-cy)
        if abs(d) < 1e-9: continue
        xs, ys = np.meshgrid(np.arange(x0, x1+1)+0.5, np.arange(y0, y1+1)+0.5)
        a = ((by-cy)*(xs-cx) + (cx-bx)*(ys-cy))/d
        b = ((cy-ay)*(xs-cx) + (ax-cx)*(ys-cy))/d
        c = 1-a-b
        inside = (a >= -1e-6) & (b >= -1e-6) & (c >= -1e-6)
        if not inside.any(): continue
        z = a*iz[0] + b*iz[1] + c*iz[2]
        sub = zbuf[y0:y1+1, x0:x1+1]
        m = inside & (z > sub)
        if not m.any(): continue
        sub[m] = z[m]
        px = a[...,None]*col[0] + b[...,None]*col[1] + c[...,None]*col[2]
        tile = img[y0:y1+1, x0:x1+1]
        tile[m] = np.concatenate([px[m], np.ones((m.sum(),1))], axis=1)

def shade(tris, base, metal, view_pos):
    """tris: (n,3,3) di ruang kamera. Pencahayaan per muka: kunci, isi, tepi, kilap."""
    n = np.cross(tris[:,1]-tris[:,0], tris[:,2]-tris[:,0])
    n /= (np.linalg.norm(n, axis=1, keepdims=True) + 1e-12)
    centre = tris.mean(axis=1)
    v = view_pos - centre; v /= np.linalg.norm(v, axis=1, keepdims=True)
    flip = (n*v).sum(1) < 0; n[flip] *= -1
    def light(d): d = np.array(d, float); return d/np.linalg.norm(d)
    key, fill, rim = light([-0.45, 0.85, 0.55]), light([0.8, 0.1, 0.4]), light([0.3, 0.6, -0.8])
    kd = np.clip(n@key, 0, 1); fd = np.clip(n@fill, 0, 1); rd = np.clip(n@rim, 0, 1)
    h = key + v; h /= np.linalg.norm(h, axis=1, keepdims=True)
    spec = np.clip((n*h).sum(1), 0, 1)**28
    alb = srgb(base)
    col = alb*(0.45 + 1.15*kd[:,None] + 0.35*fd[:,None]*np.array([0.7,0.85,1.0]))
    col += rd[:,None]*np.array([0.20,0.16,0.10]) * 0.8
    col += (spec*metal)[:,None]*0.45
    col += 0.035
    return np.clip(col, 0, 1)

def finish(img, w, h, outline=True):
    a = img.copy()
    rgba = (np.clip(a,0,1)*255).astype(np.uint8)
    im = Image.fromarray(rgba, 'RGBA')
    return im.resize((w, h), Image.LANCZOS)
