"""Fondos originales de ejemplo para las propuestas del tema Mirage (1024x600)."""
import numpy as np
from PIL import Image, ImageFilter, ImageDraw

W, H = 1024, 600
rng = np.random.default_rng(7)
yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)


def grain(a, s=6):
    return np.clip(a + rng.normal(0, s, a.shape), 0, 255)


# 1) Atardecer en la montaña: cielo degradado, sol, tres capas de montañas y una carretera
def atardecer():
    t = yy / H
    top = np.array([28, 22, 62]); mid = np.array([196, 72, 84]); low = np.array([252, 168, 92])
    sky = np.where(t[..., None] < 0.45,
                   top + (mid - top) * (t[..., None] / 0.45),
                   mid + (low - mid) * ((t[..., None] - 0.45) / 0.55))
    d = np.sqrt((xx - 640) ** 2 + (yy - 330) ** 2)
    sky = sky + (np.clip(1 - d / 260, 0, 1) ** 2)[..., None] * np.array([90, 70, 30])
    sky = sky + (d < 46)[..., None] * 60
    img = Image.fromarray(np.clip(sky, 0, 255).astype(np.uint8))
    dr = ImageDraw.Draw(img)
    layers = [(360, 70, (92, 40, 78)), (410, 55, (58, 26, 58)), (470, 40, (30, 16, 38))]
    for base, amp, col in layers:
        pts = [(0, H)]
        ph = rng.uniform(0, 6)
        for x in range(0, W + 8, 8):
            y = base - amp * (0.6 * np.sin(x / 140 + ph) + 0.4 * np.sin(x / 57 + ph * 2)) ** 2
            pts.append((x, y))
        pts.append((W, H))
        dr.polygon(pts, fill=col)
    dr.polygon([(470, H), (560, H), (520, 470), (508, 470)], fill=(18, 10, 24))
    for i in range(6):
        y0 = 480 + i * i * 4
        dr.line([(514, y0), (514, y0 + 4 + i * 2)], fill=(250, 200, 120), width=1 + i // 2)
    a = grain(np.array(img).astype(np.float32), 4)
    return Image.fromarray(a.astype(np.uint8))


# 2) Líquido: manchas de color fundidas (rojo StradaOS, violeta, azul)
def liquido():
    a = np.zeros((H, W, 3), np.float32) + np.array([14, 10, 26])
    blobs = [(220, 160, 260, (254, 50, 17)), (700, 120, 300, (120, 40, 200)),
             (860, 480, 280, (20, 90, 220)), (380, 520, 240, (230, 30, 110)),
             (560, 300, 200, (255, 120, 60))]
    for cx, cy, r, col in blobs:
        dx = (xx - cx) + 40 * np.sin(yy / 90); dy = (yy - cy) + 30 * np.cos(xx / 110)
        f = np.exp(-(dx ** 2 + dy ** 2) / (2 * (r * 0.62) ** 2))
        a = a * (1 - f[..., None] * 0.85) + np.array(col) * f[..., None] * 0.9
    img = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(18))
    return Image.fromarray(grain(np.array(img).astype(np.float32), 5).astype(np.uint8))


# 3) Ciudad de noche: luces desenfocadas sobre azul profundo
def ciudad():
    t = yy / H
    a = (np.array([6, 12, 30]) + (np.array([18, 40, 78]) - np.array([6, 12, 30])) * t[..., None])
    img = Image.fromarray(a.astype(np.uint8))
    lay = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    dl = ImageDraw.Draw(lay)
    cols = [(255, 190, 90), (255, 120, 60), (120, 180, 255), (255, 230, 170), (254, 70, 40)]
    for _ in range(130):
        x = rng.uniform(0, W); y = rng.uniform(H * 0.35, H)
        r = rng.uniform(10, 46) * (0.5 + y / H)
        c = cols[rng.integers(len(cols))]
        dl.ellipse([x - r, y - r, x + r, y + r], fill=c + (int(rng.uniform(40, 120)),))
    lay = lay.filter(ImageFilter.GaussianBlur(6))
    img = Image.alpha_composite(img.convert("RGBA"), lay).convert("RGB")
    return Image.fromarray(grain(np.array(img).astype(np.float32), 4).astype(np.uint8))


for name, fn in [("atardecer", atardecer), ("liquido", liquido), ("ciudad", ciudad)]:
    fn().save(f"/tmp/mirage/fondo-{name}.jpg", quality=86)
    print(name)
