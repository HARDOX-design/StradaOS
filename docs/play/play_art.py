"""Gráficos de Google Play para StradaOS y StradaOS Link (ícono 512, gráfico 1024x500 y capturas), con Playwright.
Uso: python3 play_art.py <carpeta con fuentes e imágenes> <carpeta de salida>"""
import os, sys
from playwright.sync_api import sync_playwright

SRC, OUT = sys.argv[1], sys.argv[2]
os.makedirs(OUT, exist_ok=True)

FONTS = """
@font-face{font-family:R;font-weight:400;src:url(fonts/roboto-latin-400-normal.woff2)}
@font-face{font-family:R;font-weight:500;src:url(fonts/roboto-latin-500-normal.woff2)}
@font-face{font-family:R;font-weight:700;src:url(fonts/roboto-latin-700-normal.woff2)}
@font-face{font-family:R;font-weight:900;src:url(fonts/roboto-latin-900-normal.woff2)}
@font-face{font-family:R;font-weight:400;src:url(fonts/roboto-latin-ext-400-normal.woff2);unicode-range:U+0100-02BA}
@font-face{font-family:R;font-weight:900;src:url(fonts/roboto-latin-ext-900-normal.woff2);unicode-range:U+0100-02BA}
*{margin:0;padding:0;box-sizing:border-box}
body{font-family:R,sans-serif;background:#0A0B0E;color:#F2F3F5;overflow:hidden}
"""

LINK_SVG = ('<svg viewBox="0 0 24 24"><path fill="#FE3211" d="M3.9 12c0-1.71 1.39-3.1 3.1-3.1h4V7H7c-2.76 0-5 2.24-5 5s2.24 5 5 5h4v-1.9H7'
            'c-1.71 0-3.1-1.39-3.1-3.1zM8 13h8v-2H8v2zm9-6h-4v1.9h4c1.71 0 3.1 1.39 3.1 3.1s-1.39 3.1-3.1 3.1h-4V17h4c2.76 0 5-2.24 5-5s-2.24-5-5-5z"/></svg>')


def icon(link):
    badge = ('<div class="b">' + LINK_SVG + '</div>') if link else ''
    return f"""<html><head><style>{FONTS}
    body{{width:512px;height:512px;background:#FE3211;position:relative}}
    img{{position:absolute;inset:0;width:512px;height:512px}}
    .b{{position:absolute;right:52px;bottom:52px;width:176px;height:176px;border-radius:50%;background:#fff;
       box-shadow:0 6px 18px rgba(0,0,0,.28);display:flex;align-items:center;justify-content:center}}
    .b svg{{width:118px;height:118px;transform:rotate(-45deg)}}
    </style></head><body><img src="logo.png">{badge}</body></html>"""


def feature(title_html, tagline, link):
    badge = ('<div class="b">' + LINK_SVG + '</div>') if link else ''
    return f"""<html><head><style>{FONTS}
    body{{width:1024px;height:500px;position:relative;
      background:radial-gradient(700px 420px at 12% 110%,rgba(254,50,17,.38),transparent 70%),
                 radial-gradient(520px 360px at 105% -10%,rgba(255,106,61,.16),transparent 70%),#0A0B0E}}
    .ic{{position:absolute;left:84px;top:140px;width:220px;height:220px}}
    .ic img{{width:220px;height:220px;border-radius:50px;box-shadow:0 18px 50px rgba(254,50,17,.35)}}
    .b{{position:absolute;right:-6px;bottom:-6px;width:84px;height:84px;border-radius:50%;background:#fff;
       box-shadow:0 4px 14px rgba(0,0,0,.4);display:flex;align-items:center;justify-content:center}}
    .b svg{{width:56px;height:56px;transform:rotate(-45deg)}}
    h1{{position:absolute;left:350px;top:150px;font-weight:900;font-size:{78 if link else 92}px;letter-spacing:-1.5px;line-height:1}}
    h1 span{{color:#FE3211}}
    p{{position:absolute;left:352px;top:{262 if link else 272}px;width:600px;font-size:31px;line-height:1.3;color:#C9CDD3}}
    .dash{{position:absolute;right:-40px;bottom:70px;width:300px;height:0;border-top:5px dashed rgba(254,50,17,.75);transform:rotate(-12deg)}}
    </style></head><body><div class="ic"><img src="logo.png">{badge}</div><h1>{title_html}</h1><p>{tagline}</p><div class="dash"></div></body></html>"""


def shot_land(img, caption, w=1920, h=1080, iw=1536, ih=900):
    # captura horizontal: leyenda arriba y la pantalla debajo, con esquinas redondeadas
    sc = min((w - 220) / iw, (h - 230) / ih)
    dw, dh = int(iw * sc), int(ih * sc)
    return f"""<html><head><style>{FONTS}
    body{{width:{w}px;height:{h}px;position:relative;
      background:radial-gradient(900px 600px at 0% 100%,rgba(254,50,17,.30),transparent 70%),
                 radial-gradient(800px 500px at 100% 0%,rgba(255,106,61,.12),transparent 70%),#0A0B0E}}
    h2{{position:absolute;left:0;right:0;top:46px;text-align:center;font-weight:900;font-size:62px;letter-spacing:-.5px}}
    .bar{{position:absolute;left:50%;top:136px;width:90px;height:7px;margin-left:-45px;border-radius:4px;background:#FE3211}}
    img{{position:absolute;left:{(w - dw) // 2}px;top:{h - dh - 40}px;width:{dw}px;height:{dh}px;border-radius:26px;
        box-shadow:0 30px 80px rgba(0,0,0,.6),0 0 0 2px rgba(255,255,255,.07)}}
    </style></head><body><h2>{caption}</h2><div class="bar"></div><img src="{img}"></body></html>"""


def shot_port(img, caption, w=1080, h=1920, iw=720, ih=1220):
    sc = min((w - 200) / iw, (h - 420) / ih)
    dw, dh = int(iw * sc), int(ih * sc)
    return f"""<html><head><style>{FONTS}
    body{{width:{w}px;height:{h}px;position:relative;
      background:radial-gradient(800px 700px at 0% 100%,rgba(254,50,17,.32),transparent 70%),
                 radial-gradient(700px 500px at 100% 0%,rgba(255,106,61,.12),transparent 70%),#0A0B0E}}
    h2{{position:absolute;left:70px;right:70px;top:90px;text-align:center;font-weight:900;font-size:66px;line-height:1.12;letter-spacing:-.5px}}
    .bar{{position:absolute;left:50%;top:330px;width:90px;height:7px;margin-left:-45px;border-radius:4px;background:#FE3211}}
    img{{position:absolute;left:{(w - dw) // 2}px;top:{h - dh - 60}px;width:{dw}px;height:{dh}px;border-radius:44px;
        box-shadow:0 30px 80px rgba(0,0,0,.6),0 0 0 3px rgba(255,255,255,.10)}}
    </style></head><body><h2>{caption}</h2><div class="bar"></div><img src="{img}"></body></html>"""


STRADA = [
    ('tema-mirage-oscuro', 'Una nueva vida para la pantalla de tu carro', 'A new life for your car screen'),
    ('tema-faro-claro', 'Tu carro en el inicio, con clima y mantenimientos', 'Your car on the home screen, with weather and maintenance'),
    ('tema-cockpit-oscuro', 'Temas para cada estilo, claros y oscuros', 'Themes for every style, light and dark'),
    ('nav-solomapa', 'Navegación por voz, también sin internet', 'Voice navigation, even offline'),
    ('tema-cards-claro', 'Música, mapa y clima de un vistazo', 'Music, map and weather at a glance'),
    ('obd-panel', 'Datos del motor con un escáner OBD-II', 'Engine data with an OBD-II scanner'),
    ('tema-carbono-oscuro', 'Velocidad, mapa y recordatorios a la vista', 'Speed, map and reminders in view'),
    ('nav-guiada', 'Ligero, rápido y fácil de configurar', 'Light, fast and easy to set up'),
]
LINK_PORT = [
    ('src-02-link-inicio.png', 'La pantalla de tu celular en la de tu carro', 'Your phone screen on your car screen'),
    ('src-09-link-transmitiendo.png', 'Transmite por Wi-Fi, sin cables ni internet', 'Casts over Wi-Fi, no cables or internet'),
    ('src-02b-aviso-accesibilidad.png', 'Control táctil opcional, con aviso claro', 'Optional touch control, clearly explained'),
]

jobs = []
jobs.append(('strada/icon-512.png', icon(False), 512, 512))
jobs.append(('link/icon-512.png', icon(True), 512, 512))
jobs.append(('strada/feature-es.png', feature('Strada<span>OS</span>', 'Una nueva vida para la pantalla Android de tu carro', False), 1024, 500))
jobs.append(('strada/feature-en.png', feature('Strada<span>OS</span>', 'A new life for your Android car screen', False), 1024, 500))
jobs.append(('link/feature-es.png', feature('Strada<span>OS</span> Link', 'La pantalla de tu celular en la de tu carro', True), 1024, 500))
jobs.append(('link/feature-en.png', feature('Strada<span>OS</span> Link', 'Your phone screen on your car screen', True), 1024, 500))
for i, (f, es, en) in enumerate(STRADA, 1):
    for lang, cap in (('es', es), ('en', en)):
        jobs.append((f'strada/{lang}/{i}.png', shot_land(f'{f}-{lang}.webp', cap), 1920, 1080))
for i, (f, es, en) in enumerate(LINK_PORT, 1):
    for lang, cap in (('es', es), ('en', en)):
        jobs.append((f'link/{lang}/{i}.png', shot_port(f, cap), 1080, 1920))
for lang, cap in (('es', 'Y en la pantalla del carro, el panel del celular'), ('en', 'And on the car screen, the phone panel')):
    jobs.append((f'link/{lang}/4.png', shot_land('src-05-girado.png', cap, iw=1280, ih=660), 1920, 1080))

with sync_playwright() as p:
    b = p.chromium.launch()
    for out, html, w, h in jobs:
        path = os.path.join(SRC, '_tmp.html')
        open(path, 'w', encoding='utf-8').write(html)
        pg = b.new_page(viewport={'width': w, 'height': h})
        pg.goto('file://' + path)
        pg.wait_for_timeout(250)
        dst = os.path.join(OUT, out)
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        pg.screenshot(path=dst, omit_background=False)
        pg.close()
    b.close()
os.remove(os.path.join(SRC, '_tmp.html'))
print(len(jobs), 'imágenes')
