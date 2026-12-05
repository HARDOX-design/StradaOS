"""Fondos nuevos para Mirage Glass (mismo estilo: suaves, con color y grano) + una portada de prueba original."""
import sys
import numpy as np
from PIL import Image, ImageFilter, ImageDraw

W, H = int(sys.argv[1]) if len(sys.argv) > 1 else 1024, int(sys.argv[2]) if len(sys.argv) > 2 else 600
OUT = sys.argv[3] if len(sys.argv) > 3 else "/home/claude/mirage"
rng = np.random.default_rng(11)
yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
sx, sy = W / 1024, H / 600


def grain(a, s=5):
    return Image.fromarray(np.clip(a + rng.normal(0, s, a.shape), 0, 255).astype(np.uint8))


def lerp(c1, c2, t):
    return np.array(c1) + (np.array(c2) - np.array(c1)) * t[..., None]


def boreal():
    a = lerp((4, 10, 26), (10, 28, 48), yy / H)
    for cx, col, wid, amp in [(300, (40, 230, 160), 120, 90), (560, (30, 200, 210), 150, 70), (780, (120, 90, 230), 110, 60)]:
        x0 = cx * sx + amp * sx * np.sin(yy / (90 * sy) + cx)
        f = np.exp(-((xx - x0) ** 2) / (2 * (wid * sx) ** 2)) * np.clip(1 - yy / (H * 0.85), 0, 1) ** 1.3
        streak = 0.9 + 0.1 * np.sin(xx / (11 * sx) + cx)
        a = a + np.array(col) * (f * streak)[..., None] * 0.85
    img = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(14 * sx))
    d = ImageDraw.Draw(img)
    pts = [(0, H)] + [(x, H * 0.84 - 26 * sy * abs(np.sin(x / (80 * sx))) - 14 * sy * np.sin(x / (23 * sx)) ** 2) for x in range(0, W + 6, 6)] + [(W, H)]
    d.polygon(pts, fill=(3, 8, 16))
    return grain(np.array(img).astype(np.float32), 4)


def oceano():
    a = lerp((6, 22, 60), (2, 8, 24), yy / H)
    for i in range(7):
        y0 = H * (0.25 + i * 0.1)
        y = y0 + 34 * sy * np.sin(xx / (150 * sx) + i * 1.3) + 14 * sy * np.sin(xx / (53 * sx) + i)
        f = np.exp(-((yy - y) ** 2) / (2 * (22 * sy) ** 2))
        col = np.array([40, 140, 220]) * (1 - i / 9) + np.array([120, 230, 255]) * (i % 2) * 0.3
        a = a + col * f[..., None] * 0.55
    img = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(10 * sx))
    return grain(np.array(img).astype(np.float32), 5)


def dunas():
    a = lerp((70, 30, 90), (250, 160, 120), yy / H * 0.9)
    img = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8))
    d = ImageDraw.Draw(img)
    layers = [(0.48, (232, 128, 104)), (0.58, (196, 92, 96)), (0.70, (150, 64, 92)), (0.83, (98, 40, 80))]
    for i, (base, col) in enumerate(layers):
        ph = rng.uniform(0, 6)
        pts = [(0, H)] + [(x, H * base - 40 * sy * np.sin(x / (210 * sx) + ph) - 18 * sy * np.sin(x / (97 * sx) + ph * 2)) for x in range(0, W + 6, 6)] + [(W, H)]
        d.polygon(pts, fill=col)
    img = img.filter(ImageFilter.GaussianBlur(1.2 * sx))
    return grain(np.array(img).astype(np.float32), 5)


def neon():
    a = np.zeros((H, W, 3), np.float32) + np.array([10, 6, 22])
    for cx, cy, r, col in [(260, 420, 280, (255, 40, 170)), (700, 180, 300, (40, 200, 255)), (520, 330, 220, (140, 60, 255)), (900, 520, 220, (255, 90, 120))]:
        dx = (xx - cx * sx) + 50 * sx * np.sin(yy / (80 * sy)); dy = (yy - cy * sy) + 40 * sy * np.cos(xx / (120 * sx))
        f = np.exp(-(dx ** 2 + dy ** 2) / (2 * (r * 0.6 * sx) ** 2))
        a = a * (1 - f[..., None] * 0.8) + np.array(col) * f[..., None] * 0.9
    img = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(20 * sx))
    return grain(np.array(img).astype(np.float32), 5)


def grafito():
    a = lerp((30, 32, 38), (12, 13, 16), yy / H)
    for cx, cy, r, s in [(280, 160, 360, 46), (820, 470, 300, 30)]:
        f = np.exp(-(((xx - cx * sx) ** 2) + ((yy - cy * sy) ** 2)) / (2 * (r * sx) ** 2))
        a = a + s * f[..., None]
    return grain(a, 6)


def bosque():
    a = lerp((150, 200, 196), (40, 80, 84), yy / H)
    img = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8))
    d = ImageDraw.Draw(img)
    layers = [(0.42, (96, 150, 150)), (0.52, (66, 118, 120)), (0.64, (40, 86, 90)), (0.78, (20, 52, 58)), (0.90, (10, 30, 34))]
    for base, col in layers:
        ph = rng.uniform(0, 6)
        pts = [(0, H)]
        for x in range(0, W + 4, 4):
            y = H * base - 46 * sy * (0.6 * np.sin(x / (120 * sx) + ph) + 0.4 * np.sin(x / (41 * sx) + ph * 3)) ** 2
            y -= 4 * sy * abs(np.sin(x / (9 * sx) + ph))          # copas de los pinos
            pts.append((x, y))
        pts.append((W, H))
        d.polygon(pts, fill=col)
        img = img.filter(ImageFilter.GaussianBlur(1.6 * sx))      # niebla entre capas
        d = ImageDraw.Draw(img)
    return grain(np.array(img).astype(np.float32), 4)


for name, fn in [("boreal", boreal), ("oceano", oceano), ("dunas", dunas), ("neon", neon), ("grafito", grafito), ("bosque", bosque)]:
    fn().save(f"{OUT}/fondo-{name}.jpg", quality=86)
    print(name)

if len(sys.argv) <= 1:
    # portada de prueba (original): atardecer retro con sol a rayas y cuadrícula
    S = 600
    y2, x2 = np.mgrid[0:S, 0:S].astype(np.float32)
    sky = lerp((40, 10, 70), (255, 110, 80), np.clip(y2 / (S * 0.62), 0, 1))
    img = Image.fromarray(np.clip(sky, 0, 255).astype(np.uint8))
    d = ImageDraw.Draw(img)
    d.ellipse([170, 130, 430, 390], fill=(255, 196, 90))
    for i in range(6):
        y = 280 + i * 20
        d.rectangle([150, y, 450, y + 4 + i * 2], fill=tuple(int(v) for v in sky[y, 300]))
    d.rectangle([0, 372, S, S], fill=(24, 6, 44))
    for i in range(14):
        d.line([(300, 372), (300 + (i - 6.5) * 140, S)], fill=(255, 60, 170), width=2)
    for i in range(9):
        y = 372 + (i ** 1.8) * 3.2
        d.line([(0, y), (S, y)], fill=(255, 60, 170), width=2)
    grain(np.array(img).astype(np.float32), 5).save(f"{OUT}/portada-demo.jpg", quality=88)
    print("portada")
