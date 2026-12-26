# Membuat semua gambar game dari model CC0 Quaternius. Pakai: python3 build_assets.py <folder OBJ> <res dir>
import sys, os, json, numpy as np
from PIL import Image, ImageFilter
from scipy.ndimage import uniform_filter
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from r3d import load, shade, raster, srgb, shade_smooth, noise3, occlusion

OBJ, RES = sys.argv[1], sys.argv[2]
OUT = os.path.join(RES, 'drawable-nodpi'); os.makedirs(OUT, exist_ok=True)
rng = np.random.default_rng(7)

# nama model, pegangan (px pada pratinjau 630x255), pegangan depan, moncong, meter per unit, jenis
GUNS = [
 ('Pistol_1',           (195,165), (195,165), (494,48),  .15,  'pistol'),
 ('Revolver_2',         (115,168), (115,168), (553,52),  .14,  'pistol'),
 ('SubmachineGun_3',    (295,150), (521,145), (610,58),  .15,  'vgrip'),
 ('SubmachineGun_1',    (200,150), (350,92),  (500,58),  .155, 'guard'),
 ('AssaultRifle2_1',    (195,148), (400,80),  (610,75),  .15,  'guard'),
 ('AssaultRifle_2',     (197,128), (410,82),  (610,70),  .15,  'guard'),
 ('Shotgun_3',          (185,125), (385,118), (610,95),  .15,  'guard'),
 ('Shotgun_ShortStock', (112,142), (492,112), (610,85),  .14,  'guard'),
 ('SniperRifle_3',      (185,145), (340,128), (610,112), .15,  'guard'),
 ('Bullpup_1',          (300,172), (532,150), (610,95),  .15,  'vgrip'),
]

# ------------------------------------------------------------ geometri
class Mesh:
    def __init__(s): s.T, s.C, s.M = [], [], []
    def add(s, tris, col, metal=0.1):
        for t in tris:
            s.T.append(t); s.C.append(col); s.M.append(metal)
    def arrays(s): return np.array(s.T, float), np.array(s.C, float), np.array(s.M, float)

def quad(a,b,c,d): return [[a,b,c],[a,c,d]]

def box(m, c, size, col, metal=0.1, R=None):
    hx,hy,hz = np.array(size)/2
    P = np.array([[x,y,z] for x in (-hx,hx) for y in (-hy,hy) for z in (-hz,hz)])
    if R is not None: P = P @ R.T
    P = P + np.array(c)
    F = [(0,1,3,2),(4,6,7,5),(0,4,5,1),(2,3,7,6),(0,2,6,4),(1,5,7,3)]
    for f in F: m.add(quad(*[P[i] for i in f]), col, metal)

def tube(m, a, b, r0, r1, col, seg=10, metal=0.1, squash=1.0, caps=True, cols=None):
    a, b = np.array(a,float), np.array(b,float)
    seg = max(seg, 8)*2
    d = b-a; d /= np.linalg.norm(d)+1e-9
    u = np.cross(d, [0,0,1.0] if abs(d[2]) < .9 else [1.0,0,0]); u /= np.linalg.norm(u)
    v = np.cross(d,u)
    ang = np.linspace(0, 2*np.pi, seg, endpoint=False)
    ring = lambda p, r: [p + r*(np.cos(t)*u + np.sin(t)*v*squash) for t in ang]
    A, B = ring(a,r0), ring(b,r1)
    for i in range(seg):
        j = (i+1)%seg
        m.add(quad(A[i],A[j],B[j],B[i]), cols() if cols else col, metal)
    if caps:
        for p, R, r, sign in ((a,A,r0,-1),(b,B,r1,1)):
            tip = p + d*sign*r*0.6
            for i in range(seg): m.add([[R[i], R[(i+1)%seg], tip]], col, metal)

def chain(m, pts, radii, col, seg=8, cols=None):
    for i in range(len(pts)-1):
        tube(m, pts[i], pts[i+1], radii[i], radii[i+1], col, seg, cols=cols)

def ball(m, c, r, col, seg=12, metal=0.1, scale=(1,1,1), lat0=-np.pi/2):
    c = np.array(c,float); sc = np.array(scale,float)
    seg = seg*2
    lats = np.linspace(lat0, np.pi/2, 13); lons = np.linspace(0, 2*np.pi, seg+1)
    p = lambda la,lo: c + r*sc*np.array([np.cos(la)*np.cos(lo), np.sin(la), np.cos(la)*np.sin(lo)])
    for i in range(len(lats)-1):
        for j in range(seg):
            m.add(quad(p(lats[i],lons[j]), p(lats[i],lons[j+1]), p(lats[i+1],lons[j+1]), p(lats[i+1],lons[j])), col, metal)

# ------------------------------------------------------------ senjata
def gun_data(i):
    name, grip, fore, muzzle, scale, kind = GUNS[i]
    V,T,C,N = load(f'{OBJ}/{name}.obj')
    lo,hi = V.min(0), V.max(0); ctr = (lo+hi)/2
    s = min(630*0.94/(hi[0]-lo[0]), 255*0.9/(hi[1]-lo[1]))
    to3 = lambda p: np.array([(p[0]-315)/s + ctr[0], -(p[1]-127.5)/s + ctr[1], ctr[2]])
    metal = np.array([0.8 if ('Metal' in n or 'Black' in n) else 0.15 for n in N])
    return V, T, C*1.0, metal, to3(grip), to3(fore), to3(muzzle), scale, kind

def rot_y(a): c,s=np.cos(a),np.sin(a); return np.array([[c,0,s],[0,1,0],[-s,0,c]])
def rot_x(a): c,s=np.cos(a),np.sin(a); return np.array([[1,0,0],[0,c,-s],[0,s,c]])
def rot_z(a): c,s=np.cos(a),np.sin(a); return np.array([[c,-s,0],[s,c,0],[0,0,1]])
BASE = np.array([[0,0,1.0],[0,1,0],[-1,0,0]])  # model +X (moncong) -> pandangan -Z

# ------------------------------------------------------------ tangan
GLOVE = [0.030,0.032,0.036]; PAD = [0.085,0.09,0.10]; CUFF = [0.012,0.013,0.015]
CAMO = [[0.09,0.11,0.055],[0.16,0.15,0.09],[0.045,0.06,0.035],[0.11,0.095,0.055]]
def camo(): return CAMO[rng.integers(0,4)]

def arm(m, wrist, elbow):
    w, e = np.array(wrist), np.array(elbow)
    a = w + (e-w)*0.08; b = w + (e-w)*0.2
    tube(m, w, a, .030, .034, GLOVE)
    tube(m, a, b, .040, .041, CUFF)
    pts = [b + (e-b)*k for k in (0,.2,.4,.6,.8,1.0)]
    chain(m, pts, [.040,.047,.051,.056,.062,.068], CAMO[0], seg=14, cols=camo)

def trigger_hand(m, P):
    """P(f,u,r) -> ruang pandang; titik nol di pegangan."""
    for k,u in enumerate((0.0,-0.022,-0.044)):
        chain(m, [P(-.012,u,.034), P(.030,u-.004,.030), P(.040,u-.008,-.002), P(.018,u-.010,-.028)], [.0145,.0135,.0125,.011], GLOVE)
        ball(m, P(.030,u-.004,.036), .0095, PAD, 8)
    chain(m, [P(-.014,.026,.032), P(.028,.040,.028), P(.066,.038,.016)], [.0145,.012,.010], GLOVE)
    chain(m, [P(-.034,.006,.010), P(-.016,.034,-.022), P(.026,.040,-.026)], [.018,.014,.011], GLOVE)
    chain(m, [P(-.020,.016,.024), P(-.030,-.030,.028), P(-.038,-.062,.024)], [.028,.034,.030], GLOVE, 12)
    ball(m, P(-.022,-.004,.050), .017, PAD, 10, scale=(1,1.3,.6))
    arm(m, P(-.045,-.040,.030), P(-.30,-.24,.17))

def guard_hand(m, P):
    for k,f in enumerate((-.036,-.012,.012,.036)):
        chain(m, [P(f,-.020,-.036), P(f,-.047,-.004), P(f,-.030,.034), P(f,.004,.038)], [.0145,.0135,.0125,.010], GLOVE)
        ball(m, P(f,-.047,-.010), .009, PAD, 8)
    chain(m, [P(-.050,-.026,-.034), P(-.006,.006,-.040), P(.040,.016,-.032)], [.019,.015,.011], GLOVE)
    chain(m, [P(-.056,-.040,-.026), P(.030,-.040,-.022)], [.030,.026], GLOVE, 12)
    arm(m, P(-.062,-.048,-.034), P(-.24,-.30,-.22))

def cup_hand(m, P):
    for k,u in enumerate((-.012,-.034,-.056)):
        chain(m, [P(.004,u,-.046), P(.050,u,-.022), P(.054,u-.004,.022), P(.034,u-.006,.046)], [.0145,.0135,.0125,.010], GLOVE)
    chain(m, [P(-.030,-.004,-.034), P(.020,.010,-.040), P(.062,.012,-.032)], [.018,.014,.011], GLOVE)
    chain(m, [P(-.010,-.020,-.040), P(-.028,-.062,-.040)], [.030,.030], GLOVE, 12)
    arm(m, P(-.040,-.060,-.046), P(-.26,-.28,-.20))

# ------------------------------------------------------------ bidikan (scope)
# jenis per senjata: bentuk lensa, jari-jari dalam (m), tebal, panjang badan
OPTIC = ['reflex','reflex','dot','dot','holo','holo','ring','ring','sniper','acog']
SPEC = {'reflex':('square',.040,.007,.022), 'dot':('circle',.050,.011,.055), 'holo':('square',.062,.010,.045),
        'ring':('circle',.046,.006,.016), 'acog':('circle',.058,.017,.095), 'sniper':('circle',.206,.040,.070)}
BODY = [0.016,0.017,0.020]; EDGE = [0.045,0.048,0.055]

def optic_mesh(kind, P, k=1.0):
    """P(f,u,r) -> ruang pandang, titik nol di pusat lensa."""
    shape, rin, th, ln = SPEC[kind]
    rin*=k; th*=k; ln*=k
    m = Mesh(); n = 40
    def pt(a, r, f):
        c, s = np.cos(a), np.sin(a)
        if shape == 'square':
            c = np.sign(c)*abs(c)**0.35; s = np.sign(s)*abs(s)**0.35*0.74
        return P(f, s*r, c*r)
    ang = np.linspace(0, 2*np.pi, n+1)
    for i in range(n):
        a,b = ang[i], ang[i+1]
        for r0,f0,r1,f1,col in ((rin,-ln/2,rin+th*.35,-ln/2,EDGE), (rin+th*.35,-ln/2,rin+th,-ln/2,BODY),
                                (rin+th,-ln/2,rin+th,ln/2,BODY), (rin,ln/2,rin,-ln/2,[0.006]*3)):
            m.add(quad(pt(a,r0,f0), pt(b,r0,f0), pt(b,r1,f1), pt(a,r1,f1)), col, .55)
    out = rin+th
    low = out*(0.74 if shape=='square' else 1.0)
    def block(f,u,r,sf,su,sr,col):
        C = [P(f+a*sf/2, u+b*su/2, r+c*sr/2) for a in (-1,1) for b in (-1,1) for c in (-1,1)]
        for q in ((0,1,3,2),(4,6,7,5),(0,4,5,1),(2,3,7,6),(0,2,6,4),(1,5,7,3)):
            m.add(quad(*[C[i] for i in q]), col, .5)
    if kind != 'sniper':
        block(0, -low-.008*k, 0, ln*1.1, .018*k, rin*1.1, BODY)
        block(0, -low-.022*k, 0, ln*1.6, .012*k, rin*1.5, EDGE)
    if kind in ('acog','dot'):
        tube(m, P(0,out,0), P(0,out+.022*k,0), .014*k, .013*k, EDGE, 14, .6)
        tube(m, P(0,0,out), P(0,0,out+.022*k), .014*k, .013*k, EDGE, 14, .6)
    if kind == 'holo':
        block(0, -low*.55, out+.008*k, ln*.8, .02*k, .016*k, EDGE)
    if kind == 'sniper':
        for d,u in (((0,1,0),1), ((0,0,1),0), ((0,0,-1),0)):
            a = P(0, d[1]*out*.98, d[2]*out*.98); b = P(0, d[1]*(out+.040), d[2]*(out+.040))
            tube(m, a, b, .040, .036, EDGE, 18, .7)
    return m

# ------------------------------------------------------------ proyeksi
def render_view(tris, cols, metal, W, H, f, ss=2, near=0.12, flat=False, tex=None, ao=1.0, grain=0.05, accent=False):
    """tris di ruang pandang (kamera menghadap -Z). flat = pakai warna apa adanya (untuk masker).
    tex = (posisi model (n,3,3), tanda (n,3): loreng, warna pemain) untuk tekstur per piksel."""
    z = -tris[:,:,2]
    keep = (z > near).all(1)
    col = np.repeat(cols[:,None,:],3,1) if flat else shade_smooth(tris, cols, metal, np.zeros(3))
    t, col, z = tris[keep], col[keep], z[keep]
    px = (W/2 + f*t[:,:,0]/z)*ss
    py = (H/2 - f*t[:,:,1]/z)*ss
    P = np.stack([px,py],2)
    def pass_(c):
        img = np.zeros((H*ss, W*ss, 4)); zb = np.full((H*ss,W*ss), -1e18)
        raster(img, zb, P, 1.0/z, c)
        return img, zb
    img, zb = pass_(col)
    cover = img[:,:,3] > 0
    mask = None
    if not flat:
        rgb = img[:,:,:3]
        if tex is not None:
            pos, flags = tex
            where = pass_(pos[keep])[0][cover][:,:3]
            fl = pass_(np.repeat(flags[keep][:,None,:],3,1))[0][cover][:,:3]
            px_ = rgb[cover]
            camo = fl[:,0] > 0.5
            a = noise3(where, 14.0, 1) + 0.45*noise3(where, 41.0, 2)
            b = noise3(where, 19.0, 3) + 0.35*noise3(where, 55.0, 4)
            k = np.ones((len(px_),3))
            k[camo & (a > 0.80)] = [1.30, 1.24, 1.00]
            k[camo & (a < 0.62)] = [0.66, 0.72, 0.68]
            k[camo & (b > 0.86)] = [1.12, 0.92, 0.72]
            weave = 1 + (noise3(where, 260.0, 5)-0.5)*np.where(camo, 0.22, 0.12) + (noise3(where, 28.0, 6)-0.5)*0.16
            rgb[cover] = np.clip(px_*k*weave[:,None], 0, 1)
            if accent:
                mask = np.zeros((H*ss, W*ss)); mask[cover] = np.clip(fl[:,1], 0, 1)
        elif grain:
            r = np.random.default_rng(11)
            n = uniform_filter(r.random((H*ss, W*ss)), 2*ss)
            rgb *= (1 + (n-0.5)*grain*4)[...,None]
        if ao:
            dark = occlusion(zb, cover, int(7*ss)|1, 0.035)*0.45 + occlusion(zb, cover, int(26*ss)|1, 0.12)*0.30
            rgb *= (1 - dark*ao)[...,None]
    out = Image.fromarray((np.clip(img,0,1)*255).astype(np.uint8), 'RGBA').resize((W,H), Image.LANCZOS)
    if not accent: return out
    m = np.asarray(Image.fromarray((mask*255).astype(np.uint8), 'L').resize((W,H), Image.LANCZOS), float)/255
    return out, m

FW, FH, FF = 960, 540, 519.0

def first_person(i, ads=False):
    V,T,C,metal,grip,fore,muzzle,scale,kind = gun_data(i)
    pistol = kind == 'pistol'
    opt = OPTIC[i]
    shape, rin, th, ln = SPEC[opt]
    top = (V[:,1].max() - grip[1]) * scale
    lift = (rin+th)*(0.74 if shape=='square' else 1.0) + 0.030
    ahead = {'reflex':0.05, 'sniper':0.0}.get(opt, 0.08)
    if ads:
        R = BASE
        d = 0.45
        G = np.array([0.0, 0.0, -d]) - R @ np.array([ahead, top + lift, 0.0])
        if opt == 'sniper': G[1] -= 0.10
    else:
        yaw = np.radians(7 if pistol else 11)
        R = rot_y(yaw) @ rot_x(np.radians(2.5)) @ BASE
        G = np.array([0.17,-0.245,-0.72]) if pistol else np.array([0.27,-0.305,-0.79])
        if i == 7: G += [0.0, 0.0, -0.04]
    world = lambda p: (np.asarray(p)-grip)*scale @ R.T + G
    tris, cols, mt = world(V)[T], C, metal
    hands = Mesh()
    def frame(origin):
        fwd = R @ np.array([1.0,0,0]); up = R @ np.array([0,1.0,0]); right = R @ np.array([0,0,1.0])
        return lambda f,u,r: origin + fwd*f + up*u + right*r
    trigger_hand(hands, frame(G))
    if kind == 'pistol': cup_hand(hands, frame(G))
    elif kind == 'vgrip': trigger_hand_mirror(hands, frame(world(fore)))
    else: guard_hand(hands, frame(world(fore)))
    ht, hc, hm = hands.arrays()
    # bidikan: ukuran penuh saat membidik, mengecil saat senjata di pinggang
    extra = []
    if ads:
        lens = np.array([0.0,0.0,-0.45])
        extra.append(optic_mesh(opt, frame(lens)).arrays())
    elif opt != 'sniper':
        k = 0.55
        low = (rin+th)*(0.74 if shape=='square' else 1.0)*k + .028*k
        lens = G + R @ np.array([ahead, top + low, 0.0])
        extra.append(optic_mesh(opt, frame(lens), k).arrays())
    T_ = [tris, ht] + [e[0] for e in extra]
    C_ = [cols, hc] + [e[1] for e in extra]
    M_ = [mt, hm] + [e[2] for e in extra]
    all_t = np.concatenate(T_)
    cols_ = np.concatenate(C_)
    sleeve = np.zeros(len(all_t), bool)
    hc_ = cols_[len(tris):len(tris)+len(ht)]
    sleeve[len(tris):len(tris)+len(ht)] = np.any([np.all(np.isclose(hc_, c), axis=1) for c in CAMO], axis=0)
    shaded = cols_.copy(); shaded[sleeve] = CAMO[0]
    flags = np.stack([sleeve, sleeve*0, sleeve*0],1).astype(float)
    im = render_view(all_t, shaded, np.concatenate(M_), FW, FH, FF, tex=(all_t, flags), ao=0.7)
    white = np.zeros((len(all_t),3)); white[:len(tris)] = 1.0
    cover = render_view(all_t, white, np.concatenate(M_), FW, FH, FF, flat=True)
    a = np.asarray(im, float); w = np.asarray(cover, float)[:,:,0]/255
    lum = a[:,:,0]*.3 + a[:,:,1]*.59 + a[:,:,2]*.11
    lum = np.clip(70 + lum*1.9, 0, 255)
    mask = Image.fromarray(np.dstack([lum,lum,lum,a[:,:,3]*w]).astype(np.uint8), 'RGBA')
    m = world(muzzle)
    mz = (FW/2 + FF*m[0]/-m[2], FH/2 - FF*m[1]/-m[2])
    return im, mz, mask

def trigger_hand_mirror(m, P):
    for k,u in enumerate((0.012,-0.012,-0.036)):
        chain(m, [P(-.012,u,-.034), P(.028,u,-.026), P(.034,u-.004,.006), P(.012,u-.006,.030)], [.0145,.0135,.0125,.010], GLOVE)
    chain(m, [P(-.028,.010,-.012), P(-.012,.040,.014), P(.024,.044,.018)], [.018,.014,.011], GLOVE)
    chain(m, [P(-.022,.014,-.028), P(-.032,-.040,-.030)], [.030,.030], GLOVE, 12)
    arm(m, P(-.044,-.040,-.038), P(-.22,-.30,-.24))

def with_shadow(im, blur=6, off=5, a=0.45):
    sh = Image.new('RGBA', im.size, (0,0,0,0))
    mask = im.split()[3].point(lambda v: int(v*a))
    sh.paste((0,0,0,255), (off,off), mask)
    sh = sh.filter(ImageFilter.GaussianBlur(blur))
    sh.alpha_composite(im)
    return sh

def side_view(i, w=440, h=180, ss=3):
    V,T,C,metal,*_ = gun_data(i)
    lo,hi = V.min(0), V.max(0); ctr=(lo+hi)/2
    s = min(w*0.92/(hi[0]-lo[0]), h*0.86/(hi[1]-lo[1]))*ss
    cam = V-ctr
    cam2 = cam @ (rot_x(np.radians(9)) @ rot_y(np.radians(-14))).T
    col = shade_smooth(cam2[T], C*1.2, metal, np.array([0,0,100.0]))
    P = np.stack([cam2[:,0]*s + w*ss/2, -cam2[:,1]*s + h*ss/2],1)
    img = np.zeros((h*ss,w*ss,4)); zb = np.full((h*ss,w*ss), -1e18)
    raster(img, zb, P[T], cam2[:,2][T], col)
    im = Image.fromarray((np.clip(img,0,1)*255).astype(np.uint8),'RGBA').resize((w,h), Image.LANCZOS)
    return with_shadow(im)

# ------------------------------------------------------------ operator
PLAYERS = ['#FF8A1F','#35D0E8','#42D67A','#F0434F','#B57BFF','#FFC940']
def lin(hexs): return [(int(hexs[i:i+2],16)/255)**2.2 for i in (1,3,5)]

ANGLES = 24
OW, OH = 360, 528

class Body(Mesh):
    """Mesh dengan tanda per segitiga: 0 biasa, 1 kain loreng, 2 warna pemain."""
    def __init__(s): super().__init__(); s.K = []; s.kind = 0
    def add(s, tris, col, metal=0.1):
        super().add(tris, col, metal); s.K.extend([s.kind]*len(tris))

def operator(gun):
    """Tentara berdiri (meter), menghadap +Z, memegang senjata menyilang di dada."""
    accent=[0.50,0.50,0.50]; accent2=[0.16,0.16,0.16]
    suit=[0.060,0.066,0.040]; pant=[0.052,0.052,0.036]; black=[0.010,0.011,0.013]; webbing=[0.085,0.068,0.034]; skin=[0.36,0.20,0.12]
    m = Body()
    def use(kind): m.kind = kind
    for sx in (-1,1):
        use(0)
        box(m, (sx*.15,.022,.045), (.128,.044,.25), black, .25)
        ball(m, (sx*.15,.058,.075), .070, black, 12, .35, scale=(.95,.75,1.6))
        tube(m, (sx*.15,.07,0), (sx*.148,.22,0), .082,.078, black, 12, .25, caps=False)
        use(1)
        chain(m, [(sx*.148,.20,0),(sx*.135,.36,.0),(sx*.128,.52,.02),(sx*.115,.72,.0),(sx*.098,.93,0)], [.074,.080,.082,.104,.112], pant, 12)
        use(0)
        ball(m, (sx*.13,.52,.075), .062, black, 10, .3, scale=(.95,1.15,.55))
        box(m, (sx*.215,.70,.0), (.055,.17,.13), webbing)
        box(m, (sx*.222,.775,.0), (.062,.03,.14), black)
    use(1); tube(m, (0,.86,0), (0,1.00,0), .150,.160, pant, 14, squash=.70)
    use(0); tube(m, (0,.965,0), (0,1.025,0), .172,.170, black, 14, .3, squash=.70, caps=False)
    for k in (-.11,-.02,.09): box(m, (k,.975,.122), (.07,.085,.05), webbing)
    use(1)
    chain_r = [(.98,.155),(1.10,.160),(1.20,.176),(1.30,.195),(1.40,.205),(1.47,.175),(1.51,.085)]
    for (y0,r0),(y1,r1) in zip(chain_r, chain_r[1:]): tube(m, (0,y0,0), (0,y1,0), r0,r1, suit, 16, squash=.64, caps=False)
    use(0)
    tube(m, (0,1.10,0), (0,1.34,0), .182,.207, black, 16, .2, squash=.70, caps=False)
    use(2)
    box(m, (0,1.27,.128), (.27,.27,.045), accent, .3)
    box(m, (0,1.27,-.128), (.27,.30,.045), accent2, .3)
    use(0)
    for k in (-1,0,1):
        box(m, (k*.088,1.145,.165), (.074,.115,.05), webbing)
        box(m, (k*.088,1.20,.172), (.078,.028,.05), black)
    box(m, (-.07,1.34,.156), (.085,.055,.012), black); box(m, (.075,1.34,.156), (.05,.07,.02), webbing)
    # ransel dan radio
    box(m, (0,1.22,-.215), (.25,.31,.13), webbing)
    box(m, (0,1.14,-.29), (.19,.14,.05), [0.06,0.048,0.025])
    for sx in (-1,1): tube(m, (sx*.10,1.38,-.22), (sx*.10,1.06,-.22), .045,.045, black, 10)
    box(m, (.13,1.38,-.19), (.05,.14,.05), black, .4)
    tube(m, (.13,1.44,-.19), (.15,1.74,-.20), .006,.004, black, 8, .4)
    for sx in (-1,1):
        use(0)
        chain(m, [(sx*.10,1.20,.135),(sx*.12,1.43,.11),(sx*.13,1.50,0),(sx*.11,1.42,-.12)], [.022,.026,.028,.022], black, 8)
        use(1); ball(m, (sx*.218,1.410,0), .080, suit, 12, scale=(1,.95,1.05))
        use(2); tube(m, (sx*.232,1.365,0), (sx*.262,1.318,0), .083,.081, accent, 14, .35, squash=1.0, caps=False)
    use(0); tube(m, (0,1.47,0), (0,1.55,.005), .072,.060, black, 14, caps=False)
    ball(m, (0,1.645,.008), .100, skin, 16, scale=(.93,1.10,.98))
    ball(m, (0,1.622,.020), .098, black, 16, scale=(.96,.82,.96))
    for sx in (-1,1): ball(m, (sx*.034,1.668,.094), .012, skin, 8)
    ball(m, (0,1.678,-.006), .128, suit, 18, .3, lat0=-0.05, scale=(1,.96,1.05))
    ball(m, (0,1.645,-.030), .098, black, 16, scale=(1,1.0,.95))
    tube(m, (0,1.672,-.006), (0,1.695,-.006), .134,.133, black, 18, .3, caps=False)
    box(m, (0,1.758,.07), (.05,.022,.06), black, .4)
    for sx in (-1,1):
        ball(m, (sx*.042,1.716,.116), .033, [0.02,0.03,0.04], 10, 1.0, scale=(1.25,.8,.55))
        ball(m, (sx*.112,1.635,-.005), .040, black, 10, .4, scale=(.65,1.15,1))
    use(2); box(m, (0,1.752,-.01), (.03,.016,.17), accent, .4)
    use(0)
    # senjata menyilang di depan dada
    V,T,C,metal,grip,fore,muzzle,scale,kind = gun_data(gun)
    short = kind == 'pistol'
    R = rot_z(np.radians(24)) @ rot_y(np.radians(12))
    G = np.array([-.10,1.10,.27]) if not short else np.array([-.06,1.16,.31])
    world = lambda p: (np.asarray(p)-grip)*scale*1.05 @ R.T + G
    m.T.extend(world(V)[T]); m.C.extend(C); m.M.extend(metal); m.K.extend([0]*len(T))
    F = world(fore) if not short else G + np.array([.05,-.02,0])
    for sh, hand, elbow in (((-.235,1.40,0), G, (-.37,1.11,.05)), ((.235,1.40,0), F, (.37,1.14,.09))):
        sh, hand, elbow = np.array(sh), np.asarray(hand), np.array(elbow)
        use(1)
        chain(m, [sh, (sh+elbow)/2, elbow], [.082,.072,.060], suit, 12)
        chain(m, [elbow, elbow+(hand-elbow)*.45+[0,-.012,-.015], hand+[0,-.02,-.02]], [.062,.056,.040], suit, 12)
        use(0)
        ball(m, elbow, .058, webbing, 10, scale=(1,.9,1))
        ball(m, hand+[0,-.012,.014], .046, black, 12, scale=(1,.9,1.1))
        for k in range(4):
            a = hand + np.array([(k-1.5)*.020, -.008, .040])
            chain(m, [a, a+[0,-.040,.012], a+[0,-.058,-.022]], [.013,.012,.010], black, 6)
    tris, cols, mt = m.arrays()
    kind_ = np.array(m.K)
    flags = np.stack([kind_==1, kind_==2, np.zeros_like(kind_)],1).astype(float)
    return tris, cols, mt, flags

def operator_view(parts, angle):
    tris, cols, mt, flags = parts
    cam_h, dist = 0.93, 4.0
    view = tris @ rot_y(np.radians(angle - 16)).T - np.array([0,cam_h,dist])
    f = (OH*0.92)*dist/1.86
    im, acc = render_view(view, cols*1.2, mt, OW, OH, f, tex=(tris, flags), accent=True)
    a = np.asarray(im, float)
    lum = np.clip((a[:,:,0]*.3 + a[:,:,1]*.59 + a[:,:,2]*.11)*1.5 + 14, 0, 255)
    mask = Image.fromarray(np.dstack([lum,lum,lum,a[:,:,3]*acc]).astype(np.uint8), 'RGBA')
    return im, mask, OH/2 + f*cam_h/dist

def operator_job(job):
    gun, k = job
    im, mask, feet = operator_view(operator(gun), k*360/ANGLES)
    im.save(f'{OUT}/op_{gun}_{k}.webp', quality=86, method=4)
    mask.save(f'{OUT}/opc_{gun}_{k}.webp', quality=80, method=4)
    return feet

# ------------------------------------------------------------ boneka latihan
def disc(m, c, r, col, n=40):
    c = np.array(c, float); a = np.linspace(0, 2*np.pi, n+1)
    p = lambda t: c + r*np.array([np.cos(t), np.sin(t), 0])
    for i in range(n): m.add([[c, p(a[i]), p(a[i+1])]], col, .05)

def dummy():
    m = Mesh()
    skin=[0.50,0.33,0.17]; dk=[0.20,0.12,0.06]; red=[0.45,0.02,0.015]; white=[0.75,0.73,0.68]; steel=[0.04,0.045,0.055]
    tube(m,(0,0,0),(0,.05,0),.30,.28,steel,20,.6)
    tube(m,(0,.05,0),(0,.82,0),.038,.038,steel,12,.6)
    tube(m,(0,.80,0),(0,.95,0),.13,.16,dk,18)
    tube(m,(0,.95,0),(0,1.20,0),.16,.20,skin,20,squash=.6)
    tube(m,(0,1.20,0),(0,1.45,0),.20,.23,skin,20,squash=.55)
    tube(m,(0,1.45,0),(0,1.50,0),.23,.10,skin,20,squash=.55)
    for sx in (-1,1):
        ball(m,(sx*.245,1.40,0),.075,dk,14)
        chain(m,[(sx*.26,1.38,0),(sx*.31,1.08,0),(sx*.33,.82,.03)],[.062,.048,.040],skin,12)
    tube(m,(0,1.49,0),(0,1.57,0),.05,.05,dk,12)
    ball(m,(0,1.69,0),.13,skin,22,scale=(.92,1.08,.95))
    for r,c,z in ((.15,red,.132),(.11,white,.137),(.07,red,.142),(.032,white,.147)):
        disc(m,(0,1.25,z),r,c)
    for r,c,z in ((.050,white,.128),(.024,red,.133)):
        disc(m,(0,1.70,z),r,c)
    tris, cols, mt = m.arrays()
    view = tris - np.array([0,0.93,4.0])
    W,H = 300,600
    f = (H*0.94)*4.0/1.86
    im = render_view(view, cols*1.1, mt, W, H, f, ss=2)
    py = lambda y: (H/2 - f*(y-0.93)/4.0)/H
    print('dummy', 'kepala', round(py(1.69),3), 'dada', round(py(1.45),3), 'pinggang', round(py(.82),3), 'r', round(f*.13/4/H,3), 'bahu', round(f*.23/4/H,3))
    return im

# ------------------------------------------------------------ latar gudang
def warehouse():
    m = Mesh()
    def jit(c, k=0.12): return [x*(1+rng.uniform(-k,k)) for x in c]
    for ix in range(-9,9):
        for iz in range(0,13):
            x0,z0 = ix*1.2, -2.0-iz*1.2
            m.add(quad((x0,0,z0),(x0+1.18,0,z0),(x0+1.18,0,z0-1.18),(x0,0,z0-1.18)), jit([0.055,0.058,0.066]), .25)
    for i in range(-30,30):
        box(m, (i*0.42, 2.6, -15.0 - (i%2)*0.07), (0.42,5.4,0.1), [0.040,0.052,0.070] if i%2 else [0.030,0.040,0.055])
    def container(c, col, yaw, L=4.6):
        R = rot_y(yaw)
        box(m, c, (L,2.2,2.0), col, .2, R)
        for k in np.arange(-L/2+.2, L/2-.1, .3):
            box(m, np.array(c)+R@np.array([k,0,1.03]), (.11,2.0,.06), [x*0.7 for x in col], .2, R)
        for y in (-1.05,1.05): box(m, np.array(c)+R@np.array([0,y,1.04]), (L,.12,.09), [x*0.45 for x in col], .3, R)
    container((-6.0,1.1,-10.0), [0.30,0.085,0.020], 0.42)
    container((6.3,1.1,-10.6), [0.015,0.13,0.17], -0.40)
    container((6.6,3.32,-11.0), [0.07,0.09,0.11], -0.30, 3.6)
    def crate(c, s, yaw):
        R = rot_y(yaw); c=np.array(c,float)
        box(m, c, (s,s,s), jit([0.17,0.10,0.040]), .1, R)
        for a in (-1,1):
            box(m, c+R@np.array([a*s*.44,0,s*.51]), (s*.1,s,.02), [0.08,0.045,0.018], .1, R)
            box(m, c+R@np.array([0,a*s*.44,s*.51]), (s,s*.1,.025), [0.08,0.045,0.018], .1, R)
    crate((-3.6,.4,-7.0), .8, .3); crate((-3.0,.3,-6.2), .6, -.2); crate((-3.55,1.1,-7.05), .6, .5)
    crate((3.9,.45,-7.4), .9, -.35); crate((-1.9,.45,-12.5), .9, .1); crate((-1.0,.45,-12.6), .9, -.05)
    for x,z,col in ((3.2,-6.3,[0.02,0.07,0.04]), (4.7,-6.6,[0.25,0.03,0.02]), (1.6,-12.0,[0.03,0.05,0.09]), (2.3,-12.4,[0.03,0.05,0.09])):
        tube(m, (x,0,z), (x,.95,z), .32,.32, col, 16, .4)
        for y in (.25,.68,.94): tube(m, (x,y,z), (x,y+.04,z), .34,.34, [c*.5 for c in col], 16, .5, caps=False)
    for row in range(3):
        for k in range(-3+row%2, 3):
            ball(m, (-0.2+k*.52+row*.1, .12+row*.19, -13.6), .2, jit([0.14,0.12,0.075],.2), 10, scale=(1.4,.6,.9))
    for x in (-3.0,0.0,3.0):
        box(m, (x,4.05,-9.0), (.03,1.0,.03), [0.01]*3)
        tube(m, (x,3.45,-9.0), (x,3.65,-9.0), .34,.12, [0.02,0.022,0.028], 16, .5)
    tris, cols, mt = m.arrays()
    cam = np.array([0,1.75,0])
    view = (tris - cam) @ rot_x(np.radians(3.5)).T
    W,H = 1280,720
    im = render_view(view, cols, mt, W, H, 720.0, ss=2, near=.5, ao=0.3)
    base = Image.new('RGBA', (W,H), (13,18,27,255)); base.alpha_composite(im)
    a = np.asarray(base.convert('RGB'), float)/255
    yy,xx = np.mgrid[0:H,0:W]
    glow = np.zeros((H,W,3))
    for lx in (-3.0,0.0,3.0):
        v = rot_x(np.radians(3.5)) @ (np.array([lx,3.45,-9.0])-cam)
        sx, sy = W/2 + 720*v[0]/-v[2], H/2 - 720*v[1]/-v[2]
        d = np.clip(yy-sy, 0, None)
        cone = np.exp(-((xx-sx)/(18+d*0.42))**2) * np.clip(1-d/470,0,1) * (yy>sy)
        glow += cone[...,None]*np.array([1.0,0.72,0.40])*0.17
        glow += np.exp(-(((xx-sx)/22.0)**2 + ((yy-sy-3)/7.0)**2))[...,None]*np.array([1.0,0.86,0.6])
        pool = np.exp(-(((xx-sx)/170.0)**2 + ((yy-520)/60.0)**2))
        a *= 1 + pool[...,None]*np.array([0.55,0.40,0.22])
    a = a + glow*(1-a*0.5)
    vig = 1 - 0.55*np.clip((((xx-W/2)/(W*0.62))**2 + ((yy-H/2)/(H*0.70))**2),0,1)
    a *= vig[...,None]
    a += rng.normal(0,0.008,(H,W,1))
    out = Image.fromarray((np.clip(a,0,1)*255).astype(np.uint8), 'RGB')
    return out.filter(ImageFilter.GaussianBlur(0.8))

if __name__ == '__main__':
    what = sys.argv[3:] or ['fp','side','op','bg']
    meta = {}
    for i in range(10):
        if 'fp' in what:
            for ads in (False, True):
                im, mz, mask = first_person(i, ads)
                box_ = im.split()[3].getbbox()
                name = f'{"ads" if ads else "fp"}_{i}'
                im.crop(box_).save(f'{OUT}/{name}.webp', quality=92, method=4)
                mask.crop(box_).save(f'{OUT}/skin_{name}.webp', quality=86, method=4)
                meta[name] = [box_[0], box_[1], round(float(mz[0])), round(float(mz[1]))]
        if 'side' in what: side_view(i).save(f'{OUT}/side_{i}.webp', quality=92)
    if 'op' in what:
        from multiprocessing import Pool
        with Pool(os.cpu_count()) as pool:
            feet = pool.map(operator_job, [(g,k) for g in range(10) for k in range(ANGLES)])
        meta['feet'] = round(float(feet[0]))
    if 'icon' in what:
        ic = Image.new('RGBA', (192,192), (255,138,31,255))
        from PIL import ImageDraw
        ImageDraw.Draw(ic).polygon([(0,130),(192,62),(192,192),(0,192)], fill=(20,30,46,255))
        g = side_view(4, 440, 180); g = g.crop(g.getbbox()).rotate(28, expand=True, resample=Image.BICUBIC)
        g.thumbnail((182,182), Image.LANCZOS)
        ic.alpha_composite(g, ((192-g.width)//2, (192-g.height)//2))
        ic.save(f'{OUT}/ic_launcher.png')
    if 'bg' in what: warehouse().save(f'{OUT}/bg.webp', quality=86)
    if 'dummy' in what: dummy().save(f'{OUT}/dummy.webp', quality=92)
    print(json.dumps(meta))
