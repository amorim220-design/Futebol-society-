"""Prepara o modelo do jogador (.glb parado) para o jogo.

Uso: python3 tools/preparar_jogador.py modelo.glb
Requer: numpy e opencv-python. Gera em app/src/main/assets/models:
  jogador.bin       malha com esqueleto (10 ossos) calculado pela posicao
  jogador_cor.jpg   textura original
  jogador_mask.png  regioes que mudam de cor: B = pele, G = tecido escuro/cabelo, R = camisa/barra
As medidas abaixo valem para este personagem: de frente para +Z, 1 unidade de altura.
"""
import json, os, struct, sys
import cv2
import numpy as np

SHOULDER = (0.105, 0.115, -0.005)
ELBOW = (0.150, -0.045, 0.0)
HIP = (0.060, -0.190, 0.0)
KNEE = (0.058, -0.300, 0.0)
NECK_Y = 0.175


def load(path):
    b = open(path, 'rb').read()
    n = struct.unpack('<I', b[12:16])[0]
    j = json.loads(b[20:20 + n])
    base = 20 + n + 8

    def acc(i):
        a = j['accessors'][i]
        v = j['bufferViews'][a['bufferView']]
        s = base + v.get('byteOffset', 0) + a.get('byteOffset', 0)
        c = {'VEC3': 3, 'VEC2': 2, 'SCALAR': 1}[a['type']]
        t = {5126: '<f4', 5125: '<u4', 5123: '<u2'}[a['componentType']]
        return np.frombuffer(b, t, a['count'] * c, s).reshape(-1, c)

    q = j['meshes'][0]['primitives'][0]
    v = j['bufferViews'][j['images'][0]['bufferView']]
    s = base + v.get('byteOffset', 0)
    at = q['attributes']
    return acc(at['POSITION']), acc(at['NORMAL']), acc(at['TEXCOORD_0']), acc(q['indices']).reshape(-1, 3), b[s:s + v['byteLength']]


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def bake(P, U, F, img):
    """Posicao 3D de cada texel, para separar regioes pela cor e pelo lugar no corpo."""
    n = 1024
    pos = np.full((n, n, 3), np.nan, 'f4')
    for f in F:
        uv = U[f] * n - 0.5
        x0, y0 = np.floor(uv.min(0) - 1).astype(int).clip(0, n - 1)
        x1, y1 = np.ceil(uv.max(0) + 1).astype(int).clip(0, n - 1)
        a, b, c = uv
        d = (b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1])
        if abs(d) < 1e-9:
            continue
        gx, gy = np.meshgrid(np.arange(x0, x1 + 1), np.arange(y0, y1 + 1))
        w1 = ((gx - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (gy - a[1])) / d
        w2 = ((b[0] - a[0]) * (gy - a[1]) - (gx - a[0]) * (b[1] - a[1])) / d
        w0 = 1 - w1 - w2
        m = (w0 > -0.05) & (w1 > -0.05) & (w2 > -0.05)
        pos[gy[m], gx[m]] = w0[m][:, None] * P[f[0]] + w1[m][:, None] * P[f[1]] + w2[m][:, None] * P[f[2]]
    return pos


def masks(pos, img):
    n = pos.shape[0]
    c = cv2.resize(img, (n, n), interpolation=cv2.INTER_AREA).astype('f4') / 255
    B, G, R = c[..., 0], c[..., 1], c[..., 2]
    ok = np.isfinite(pos[..., 0])
    x, y, z = [np.nan_to_num(pos[..., k], nan=9) for k in range(3)]
    luma = 0.3 * R + 0.59 * G + 0.11 * B
    head = ok & (y > 0.19)
    eyes = head & (z > 0.04) & (np.abs(x) < 0.10) & (y > 0.225) & (y < 0.300)
    warm = R - B
    shirt = ok & ~head & (y > -0.21) & (B - R > 0.04) & (luma > 0.22)
    trim = ok & (y < -0.20) & (y > -0.31) & (R > 0.28) & (R - G > 0.25) & (G < 0.22) & (np.abs(x) < 0.127)
    dark_body = ok & ~head & (luma < 0.24) & (warm < 0.16)
    hair = head & ~eyes & (luma < np.where(y < 0.33, 0.20, 0.36)) & (y > 0.20) & ~((z > 0.05) & (y < 0.29))
    hair |= head & (y > 0.40)
    dark = dark_body | hair
    skin = ok & ~shirt & ~trim & ~dark & (warm > 0.12) & ~(eyes & (luma < 0.30)) & (y > -0.33)
    out = np.zeros((n, n, 3), 'u1')
    for k, m in ((2, shirt | trim), (1, dark), (0, skin)):
        m = cv2.morphologyEx(m.astype('u1') * 255, cv2.MORPH_CLOSE, np.ones((3, 3), 'u1'))
        m[~ok] = 0
        out[..., k] = m
    # Estende as cores para fora das ilhas UV, evitando linhas nas emendas.
    fill, known = out.copy(), ok.astype('u1')
    for _ in range(8):
        d = cv2.dilate(fill, np.ones((3, 3), 'u1'))
        k2 = cv2.dilate(known, np.ones((3, 3), 'u1'))
        new = (k2 == 1) & (known == 0)
        fill[new] = d[new]
        known = k2
    return cv2.GaussianBlur(fill, (3, 3), 0)


def skeleton(P, F, U, mask):
    """Pesos: 0 tronco, 1 cabeca, 2/3 bracos, 4/5 antebracos, 6/7 coxas, 8/9 canelas (par = +X)."""
    key, inv = np.unique(np.round(P, 5), axis=0, return_inverse=True)
    inv = inv.reshape(-1)
    n = len(key)
    x, y, z = key.T
    ax = np.abs(x)
    m = mask.shape[0]
    smp = mask[(U[:, 1] * m).astype(int).clip(0, m - 1), (U[:, 0] * m).astype(int).clip(0, m - 1)]
    lav = np.zeros(n)
    np.maximum.at(lav, inv, (smp[:, 2] > 128) * 1.0)
    # Divisa entre braco e tronco, do alto do ombro ate a mao.
    edge = np.interp(y, [-0.30, -0.17, 0.02, 0.10, 0.17], [0.128, 0.126, 0.108, 0.094, 0.082])
    arm = (ax > edge) & (y < 0.165) & (y > -0.24) & ~((lav > 0) & (y > -0.2))
    arm = arm.astype('f8')
    e = np.concatenate([F[:, [0, 1]], F[:, [1, 2]], F[:, [2, 0]]])
    e = inv[e]
    e = np.concatenate([e, e[:, ::-1]])
    deg = np.bincount(e[:, 0], minlength=n).clip(1)
    fixed = (arm > 0) & (y < -0.03)
    for _ in range(9):
        arm = 0.4 * arm + 0.6 * np.bincount(e[:, 0], arm[e[:, 1]], n) / deg
        arm[fixed] = 1
    headw = smooth(NECK_Y - 0.012, NECK_Y + 0.030, y) * (arm < 0.05)
    leg = smooth(HIP[1] + 0.012, HIP[1] - 0.060, y) * (1 - (arm > 0.5))
    leg[(lav > 0) & (y > -0.2)] = 0
    left = smooth(-0.012, 0.012, x)
    fore = smooth(ELBOW[1] + 0.030, ELBOW[1] - 0.030, y)
    shin = smooth(KNEE[1] + 0.028, KNEE[1] - 0.028, y)
    W = np.zeros((n, 10))
    for s, side in ((0, left), (1, 1 - left)):
        W[:, 2 + s] = arm * side * (1 - fore)
        W[:, 4 + s] = arm * side * fore
        W[:, 6 + s] = leg * side * (1 - shin)
        W[:, 8 + s] = leg * side * shin
    W[:, 1] = headw
    W[:, 0] = np.clip(1 - W[:, 1:].sum(1), 0, 1)
    return W[inv]


def main():
    P, N, U, F, jpg = load(sys.argv[1])
    out = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'assets', 'models')
    os.makedirs(out, exist_ok=True)
    img = cv2.imdecode(np.frombuffer(jpg, 'u1'), 1)
    pos = bake(P, U, F, img)
    mask = masks(pos, img)
    W = skeleton(P, F, U, mask)
    order = np.argsort(-W, axis=1)[:, :4]
    w4 = np.take_along_axis(W, order, 1)
    w4 /= w4.sum(1, keepdims=True)
    # Vertices repetidos nas emendas da textura precisam da mesma normal, senao a malha abre.
    _, inv = np.unique(np.round(P, 5), axis=0, return_inverse=True)
    inv = inv.reshape(-1)
    acc = np.zeros((inv.max() + 1, 3))
    np.add.at(acc, inv, N)
    N = acc[inv] / np.linalg.norm(acc[inv], axis=1, keepdims=True).clip(1e-6)
    # Peso do cabelo por vertice, usado para dar mais ou menos volume.
    m = mask.shape[0]
    s = mask[(U[:, 1] * m).astype(int).clip(0, m - 1), (U[:, 0] * m).astype(int).clip(0, m - 1), 1] / 255.0
    hair = s * smooth(0.24, 0.34, P[:, 1])
    low = np.full(inv.max() + 1, 9.0)
    np.minimum.at(low, inv, hair)
    hair = low[inv]
    v = np.concatenate([P, N, U, order.astype('f4'), w4, hair[:, None]], 1).astype('<f4')
    with open(os.path.join(out, 'jogador.bin'), 'wb') as f:
        f.write(struct.pack('<4sIII', b'JGD1', len(v), F.size, v.shape[1]))
        f.write(v.tobytes())
        f.write(F.astype('<u2').tobytes())
    open(os.path.join(out, 'jogador_cor.jpg'), 'wb').write(jpg)
    cv2.imwrite(os.path.join(out, 'jogador_mask.png'), mask)
    print(len(v), 'vertices', F.size // 3, 'triangulos')
    return P, U, F, mask, W


if __name__ == '__main__':
    main()
