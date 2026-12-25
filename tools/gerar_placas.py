"""Desenha as placas de publicidade (marcas ficticias) em app/src/main/assets/arena/placas.png. Requer Pillow."""
import os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
FONT = os.path.join(ROOT, 'app/src/main/res/font/barlow_condensed.ttf')
W, H, S = 512, 128, 2


def bolt(d, x, y, k, c):
    d.polygon([(x + a * k, y + b * k) for a, b in ((14, 0), (0, 26), (11, 26), (5, 48), (26, 18), (14, 18), (22, 0))], fill=c)


def ball(d, x, y, r, a, b):
    d.ellipse((x - r, y - r, x + r, y + r), fill=a)
    d.regular_polygon((x, y, r * 0.42), 5, fill=b)
    import math
    for i in range(5):
        t = math.radians(-90 + i * 72)
        d.line((x + math.cos(t) * r * 0.4, y + math.sin(t) * r * 0.4, x + math.cos(t) * r, y + math.sin(t) * r), fill=b, width=max(2, int(r * 0.12)))


def flame(d, x, y, k, c):
    d.polygon([(x + a * k, y + b * k) for a, b in ((12, 0), (22, 16), (20, 24), (27, 20), (28, 36), (20, 48), (8, 48), (0, 36), (4, 20), (9, 24))], fill=c)


BOARDS = [
    ('CRAQUE SOCIETY', (240, 184, 28), (24, 24, 28), lambda d: ball(d, 62 * S, 64 * S, 36 * S, (24, 24, 28), (240, 184, 28))),
    ('BOLA BOA', (238, 240, 242), (28, 34, 44), lambda d: ball(d, 100 * S, 64 * S, 36 * S, (28, 34, 44), (238, 240, 242))),
    ('RAIO TÊNIS', (22, 24, 30), (245, 245, 245), lambda d: bolt(d, 66 * S, 20 * S, 1.85 * S, (250, 205, 40))),
    ('NUVEM FIBRA', (26, 84, 158), (255, 255, 255), lambda d: [d.ellipse(q, fill=(255, 255, 255)) for q in ((34 * S, 56 * S, 76 * S, 92 * S), (52 * S, 34 * S, 100 * S, 90 * S), (80 * S, 54 * S, 116 * S, 92 * S))]),
    ('AÇAÍ DO PONTO', (84, 32, 108), (255, 236, 250), lambda d: [d.ellipse((x * S, y * S, (x + 30) * S, (y + 30) * S), fill=(196, 120, 224)) for x, y in ((28, 28), (54, 38), (32, 60))]),
    ('PÃO QUENTE', (236, 232, 222), (170, 44, 28), lambda d: [d.pieslice((40 * S, 34 * S, 116 * S, 124 * S), 180, 360, fill=(206, 132, 54))] + [d.line((x * S, 76 * S, (x + 10) * S, 48 * S), fill=(236, 232, 222), width=5 * S) for x in (56, 72, 88)]),
    ('TURBINA', (24, 26, 30), (120, 224, 76), lambda d: flame(d, 100 * S, 18 * S, 1.9 * S, (120, 224, 76))),
    ('ARENA 7v7', (178, 34, 38), (255, 255, 255), lambda d: d.polygon([(74 * S, 24 * S), (112 * S, 36 * S), (106 * S, 84 * S), (74 * S, 106 * S), (42 * S, 84 * S), (36 * S, 36 * S)], fill=(255, 255, 255))),
]


def main():
    atlas = Image.new('RGB', (W * 2, H * 4))
    for i, (text, bg, fg, icon) in enumerate(BOARDS):
        im = Image.new('RGB', (W * S, H * S), bg)
        d = ImageDraw.Draw(im)
        icon(d)
        x0 = 122 * S
        size = 86 * S
        while True:
            f = ImageFont.truetype(FONT, size)
            box = d.textbbox((0, 0), text, font=f, stroke_width=size // 26)
            if box[2] - box[0] <= (W - 140) * S:
                break
            size -= 4
        tx = x0 + ((W - 140) * S - (box[2] - box[0])) / 2 * 0.5
        d.text((tx, H * S / 2 - (box[1] + box[3]) / 2), text, font=f, fill=fg, stroke_width=size // 26, stroke_fill=fg)
        d.rectangle((0, 0, W * S - 1, H * S - 1), outline=tuple(int(c * 0.72) for c in bg), width=4 * S)
        atlas.paste(im.resize((W, H), Image.LANCZOS), ((i % 2) * W, (i // 2) * H))
    out = os.path.join(ROOT, 'app/src/main/assets/arena/placas.png')
    atlas.quantize(128).save(out, optimize=True)
    print(out, os.path.getsize(out))


main()
