"""Genera los tableros de las 3 propuestas del tema Mirage para el lienzo de diseño."""
import os

OUT = "/home/claude/mirage/canvas/project"
os.makedirs(OUT, exist_ok=True)

WP = {
    "atardecer": "/_blob/ddffeb62b466127c74775d9d25b43930",
    "liquido": "/_blob/0e42dd65add2a2aa44dc2aa163cf7580",
    "ciudad": "/_blob/ec8532944a90ff0391085c37a92f38a2",
    "boreal": "/_blob/59739819078f42b0d5192a265aff3cf2",
    "oceano": "/_blob/d6a6e4ec0f4911722c31e228d27e8a75",
    "dunas": "/_blob/836b59dea664c4dc80f1434766dba73b",
    "neon": "/_blob/6b3bbd795657a634ab4e2216cb244445",
    "grafito": "/_blob/a640f31587946dbe6f68b725310a5bf4",
    "bosque": "/_blob/27046e8bcc3ade2129f749571ef77457",
    "portada": "/_blob/0164bc7343a77468d1e1c6fbe6feb418",
}

HELMET = """<helmet>
<link rel="preconnect" href="https://fonts.googleapis.com">
<link href="https://fonts.googleapis.com/css2?family=Roboto:wght@300;400;500;700;900&amp;display=swap" rel="stylesheet">
<style>
body{margin:0}
button{font-family:inherit;cursor:pointer}
.wp-atardecer{background:#1c1630 url(%(atardecer)s) center/cover no-repeat}
.wp-liquido{background:#140c1e url(%(liquido)s) center/cover no-repeat}
.wp-ciudad{background:#081022 url(%(ciudad)s) center/cover no-repeat}
.wp-boreal{background:#06101e url(%(boreal)s) center/cover no-repeat}
.wp-oceano{background:#04122e url(%(oceano)s) center/cover no-repeat}
.wp-dunas{background:#5a2a5a url(%(dunas)s) center/cover no-repeat}
.wp-neon{background:#0e0820 url(%(neon)s) center/cover no-repeat}
.wp-grafito{background:#1a1b20 url(%(grafito)s) center/cover no-repeat}
.wp-bosque{background:#2a5a5c url(%(bosque)s) center/cover no-repeat}
.cover{background:#3a1040 url(%(portada)s) center/cover no-repeat}
.mglass{-webkit-backdrop-filter:blur(22px) saturate(150%%);backdrop-filter:blur(22px) saturate(150%%);-webkit-mask-image:linear-gradient(to bottom,transparent,#000 42%%);mask-image:linear-gradient(to bottom,transparent,#000 42%%)}
.mglassh{-webkit-backdrop-filter:blur(22px) saturate(150%%);backdrop-filter:blur(22px) saturate(150%%);-webkit-mask-image:linear-gradient(to left,transparent 18%%,#000 52%%);mask-image:linear-gradient(to left,transparent 18%%,#000 52%%)}
.g{background:linear-gradient(140deg,rgba(255,255,255,.24),rgba(255,255,255,.07) 55%%,rgba(255,255,255,.12));-webkit-backdrop-filter:blur(22px) saturate(170%%);backdrop-filter:blur(22px) saturate(170%%);border:1px solid rgba(255,255,255,.30);box-shadow:inset 0 1px 0 rgba(255,255,255,.55),inset 0 -1px 0 rgba(255,255,255,.10),0 12px 32px rgba(0,0,0,.30);box-sizing:border-box}
.gd{background:linear-gradient(140deg,rgba(30,32,40,.42),rgba(16,18,24,.30));-webkit-backdrop-filter:blur(26px) saturate(160%%);backdrop-filter:blur(26px) saturate(160%%);border:1px solid rgba(255,255,255,.22);box-shadow:inset 0 1px 0 rgba(255,255,255,.35),0 12px 32px rgba(0,0,0,.30);box-sizing:border-box}
.sh{text-shadow:0 1px 3px rgba(0,0,0,.5)}
.dim{color:rgba(255,255,255,.86)}
.ib{border:0;background:rgba(255,255,255,.16);color:#fff;display:flex;align-items:center;justify-content:center;padding:0;box-shadow:inset 0 1px 0 rgba(255,255,255,.35)}
.hl{height:1px;background:rgba(255,255,255,.22)}
</style>
</helmet>""" % WP


def page(title, root_cls, root_style, body):
    return f"""<!doctype html>
<html lang="es">
<head>
<meta charset="utf-8">
<title>{title}</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
{HELMET}
<div class="{root_cls}" style="width:1024px;height:600px;position:relative;overflow:hidden;font-family:Roboto,system-ui,sans-serif;color:#fff;box-sizing:border-box;{root_style}">
{body}
</div>
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{{"acento":{{"editor":"color","default":"#FE3211"}},"$preview":{{"width":1024,"height":600}}}}'>
class Component extends DCLogic {{
  renderVals() {{ return {{ acento: this.props.acento ?? '#FE3211' }}; }}
}}
</script>
</body>
</html>
"""


def ico(d, s=24, sw=2, fill="none", stroke="#fff"):
    return (f'<svg width="{s}" height="{s}" viewBox="0 0 24 24" fill="{fill}" stroke="{stroke}" '
            f'stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">{d}</svg>')


I = {
    "back": '<path d="M15 18l-6-6 6-6"/>',
    "home": '<circle cx="12" cy="12" r="7"/>',
    "rec": '<rect x="6" y="6" width="12" height="12" rx="2"/>',
    "cloud": '<path d="M7 18h10a4 4 0 0 0 0-8 6 6 0 0 0-11.6 1.5A3.5 3.5 0 0 0 7 18z"/>',
    "note": '<path d="M9 18V5l11-2v13M9 18a3 3 0 1 1-6 0 3 3 0 0 1 6 0zM20 16a3 3 0 1 1-6 0 3 3 0 0 1 6 0z"/>',
    "radio": '<rect x="3" y="8" width="18" height="12" rx="2"/><path d="M7 8l10-5M7 14h4"/><circle cx="16" cy="14" r="2"/>',
    "bt": '<path d="M7 7l10 10-5 4V3l5 4L7 17"/>',
    "cam": '<path d="M4 8h3l2-3h6l2 3h3v11H4z"/><circle cx="12" cy="13" r="3.5"/>',
    "folder": '<path d="M3 6h6l2 2h10v11H3z"/>',
    "phone": '<rect x="7" y="2.5" width="10" height="19" rx="2.5"/><path d="M11 18.5h2"/>',
    "apps": '<rect x="4" y="4" width="6" height="6" rx="1.5"/><rect x="14" y="4" width="6" height="6" rx="1.5"/><rect x="4" y="14" width="6" height="6" rx="1.5"/><rect x="14" y="14" width="6" height="6" rx="1.5"/>',
    "gear": '<circle cx="12" cy="12" r="3.2"/><path d="M12 2.5v3M12 18.5v3M2.5 12h3M18.5 12h3M5.3 5.3l2.1 2.1M16.6 16.6l2.1 2.1M5.3 18.7l2.1-2.1M16.6 7.4l2.1-2.1"/>',
    "wifi": '<path d="M2 9a15 15 0 0 1 20 0M5 12.5a10 10 0 0 1 14 0M8.5 16a5 5 0 0 1 7 0"/><circle cx="12" cy="19" r="1"/>',
    "wrench": '<path d="M14.7 6.3a4 4 0 0 0-5.4 5.4L3 18l3 3 6.3-6.3a4 4 0 0 0 5.4-5.4l-2.6 2.6-2.4-.6-.6-2.4z"/>',
    "turn": '<path d="M7 20V10h10M13 6l4 4-4 4"/>',
    "check": '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
}
PREV = '<svg width="20" height="20" viewBox="0 0 24 24" fill="#fff" aria-hidden="true"><path d="M6 5h2v14H6zM20 5v14L9 12z"/></svg>'
PLAY = '<svg width="22" height="22" viewBox="0 0 24 24" fill="#fff" aria-hidden="true"><path d="M8 5v14l11-7z"/></svg>'
NEXT = '<svg width="20" height="20" viewBox="0 0 24 24" fill="#fff" aria-hidden="true"><path d="M16 5h2v14h-2zM4 5v14l11-7z"/></svg>'

DOCK = [("radio", "Radio"), ("bt", "Bluetooth"), ("cam", "Cámara"), ("folder", "Archivos"),
        ("phone", "Celular"), ("apps", "Apps"), ("gear", "Ajustes")]

TIME, AMPM, DATE = "6:52", "p. m.", "Viernes, 4 de diciembre"

# --- contenido de la ventana --------------------------------------------------------------------

PHONE_V = """<svg viewBox="0 0 246 520" preserveAspectRatio="xMidYMid slice" aria-hidden="true" style="position:absolute;inset:0;width:100%;height:100%">
<rect width="246" height="520" fill="#262B33"/>
<g stroke="#3A404B" stroke-width="10" fill="none"><path d="M-10 130H260M-10 270H260M-10 400H260M66 -10V530M184 -10V530"/></g>
<g stroke="#323844" stroke-width="5" fill="none"><path d="M-10 60H260M-10 200H260M-10 335H260M-10 465H260M125 -10V530"/></g>
<path d="M123 500V270H184V-10" stroke="#3D8BFF" stroke-width="8" fill="none" stroke-linejoin="round"/>
<circle cx="123" cy="420" r="13" fill="#fff"/><path d="M123 410l7 16-7-4-7 4z" fill="#3D8BFF"/>
</svg>"""

PHONE_H = """<svg viewBox="0 0 640 360" preserveAspectRatio="xMidYMid slice" aria-hidden="true" style="position:absolute;inset:0;width:100%;height:100%">
<rect width="640" height="360" fill="#262B33"/>
<g stroke="#3A404B" stroke-width="12" fill="none"><path d="M-10 110H650M-10 250H650M150 -10V370M330 -10V370M500 -10V370"/></g>
<g stroke="#323844" stroke-width="6" fill="none"><path d="M-10 40H650M-10 180H650M-10 320H650M60 -10V370M240 -10V370M420 -10V370M590 -10V370"/></g>
<path d="M330 380V250H500V-10" stroke="#3D8BFF" stroke-width="10" fill="none" stroke-linejoin="round"/>
<circle cx="330" cy="310" r="14" fill="#fff"/><path d="M330 299l8 18-8-5-8 5z" fill="#3D8BFF"/>
</svg>"""


def strada_map(acc="{{acento}}"):
    # el mapa en vivo de StradaOS (oscuro, flecha del carro con el color de acento)
    return f"""<svg viewBox="0 0 260 520" preserveAspectRatio="xMidYMid slice" aria-hidden="true" style="position:absolute;inset:0;width:100%;height:100%">
<rect width="260" height="520" fill="#15181E"/>
<path d="M-10 90C60 110 120 70 270 120" stroke="#1F3A2C" stroke-width="40" fill="none" opacity=".7"/>
<g stroke="#2A2F38" stroke-width="12" fill="none"><path d="M-10 170H270M-10 310H270M-10 440H270M80 -10V530M190 -10V530"/></g>
<g stroke="#232830" stroke-width="5" fill="none"><path d="M-10 240H270M-10 380H270M135 -10V530M30 -10V530M235 -10V530"/></g>
<path d="M135 530V380" stroke="#3A4150" stroke-width="16" fill="none"/>
<circle cx="135" cy="400" r="26" fill="{acc}" opacity=".18"/>
<path d="M135 382l13 30-13-8-13 8z" fill="{acc}" stroke="#fff" stroke-width="2" stroke-linejoin="round"/>
</svg>"""


def nav_banner(w="auto", small=False):
    fs = 14 if small else 16
    return f"""<div style="position:absolute;left:10px;top:10px;{'right:10px;' if w == 'auto' else f'width:{w}px;'}border-radius:14px;background:#1B5E3B;padding:8px 12px;display:flex;gap:10px;align-items:center;box-shadow:0 4px 12px rgba(0,0,0,.35)">
{ico(I['turn'], 26, 2.4)}<div><div style="font-size:{fs}px;font-weight:700">300 m</div><div style="font-size:12px;color:#e3f5ea">Gira a la derecha · Calle 45</div></div></div>"""


def touch_row(status="Conectado", ok=True, bsize=36):
    dot = "#7CF0AE" if ok else "rgba(255,255,255,.7)"
    btns = "".join(
        f'<button class="ib" aria-label="{lab}" style="width:{bsize}px;height:{bsize}px;border-radius:{bsize // 2}px">{ico(I[k], 18, 2.2)}</button>'
        for k, lab in [("back", "Atrás"), ("home", "Inicio"), ("rec", "Recientes")]) if ok else ""
    return f"""<div style="display:flex;justify-content:space-between;align-items:center;padding:0 4px;min-height:{bsize}px">
<span class="sh" style="font-size:13px;font-weight:500;color:{dot}">● {status}</span>
<div style="display:flex;gap:8px">{btns}</div></div>"""


def window(cls, width, video_h=None, content="v", radius=30, pad=10, status="Conectado", ok=True, extra_style=""):
    if content == "v":
        inner = PHONE_V + nav_banner(small=True)
    elif content == "h":
        inner = PHONE_H + nav_banner(250)
    else:
        inner = strada_map() + """<div class="gd sh" style="position:absolute;left:50%;transform:translateX(-50%);bottom:56px;border-radius:999px;padding:6px 14px;font-size:14px;font-weight:500;white-space:nowrap">Calle 45</div>"""
    vh = f"height:{video_h}px;" if video_h else "flex:1;"
    return f"""<div class="{cls}" style="width:{width}px;border-radius:{radius}px;padding:{pad}px;display:flex;flex-direction:column;gap:8px;{extra_style}">
<div style="{vh}border-radius:{radius - pad + 2}px;overflow:hidden;position:relative;border:1px solid rgba(0,0,0,.55)">{inner}</div>
{touch_row(status, ok)}
</div>"""


def music_controls(big=56, small=46):
    return f"""<div style="display:flex;justify-content:center;align-items:center;gap:14px">
<button class="ib" aria-label="Anterior" style="width:{small}px;height:{small}px;border-radius:{small // 2}px">{PREV}</button>
<button aria-label="Reproducir" style="width:{big}px;height:{big}px;border-radius:{big // 2}px;border:0;background:{{{{acento}}}};display:flex;align-items:center;justify-content:center;box-shadow:inset 0 1px 0 rgba(255,255,255,.45),0 6px 16px rgba(0,0,0,.3)">{PLAY}</button>
<button class="ib" aria-label="Siguiente" style="width:{small}px;height:{small}px;border-radius:{small // 2}px">{NEXT}</button></div>"""


def art(size, radius):
    return f"""<div style="width:{size}px;height:{size}px;flex:none;border-radius:{radius}px;background:linear-gradient(145deg,{{{{acento}}}},#5a1020);display:flex;align-items:center;justify-content:center;box-shadow:inset 0 1px 0 rgba(255,255,255,.4),0 6px 16px rgba(0,0,0,.3)">{ico(I['note'], int(size * .42), 2)}</div>"""


def progress(pct=38):
    return f"""<div style="height:5px;border-radius:3px;background:rgba(255,255,255,.25)"><div style="width:{pct}%;height:5px;border-radius:3px;background:{{{{acento}}}}"></div></div>"""


def dock_labels(cls, height=78, radius=39, items=DOCK, active="phone"):
    cells = ""
    for k, lab in items:
        on = k == active
        bg = "background:rgba(255,255,255,.22);" if on else ""
        cells += f"""<button aria-label="{lab}" class="sh" style="border:0;{bg}color:#fff;background-color:{'rgba(255,255,255,.22)' if on else 'transparent'};border-radius:16px;padding:6px 8px;display:flex;flex-direction:column;align-items:center;gap:4px;font-size:12px;min-width:58px">{ico(I[k], 24, 2)}<span>{lab}</span></button>"""
    return f"""<div class="{cls}" style="height:{height}px;border-radius:{radius}px;display:flex;align-items:center;justify-content:space-around;padding:0 10px">{cells}</div>"""


def dock_icons(cls, height=76, radius=32, tile=50, items=DOCK, active="phone", gap=10, pad=14):
    cells = ""
    for k, lab in items:
        on = k == active
        bg = "{{acento}}" if on else "rgba(255,255,255,.18)"
        cells += f"""<button aria-label="{lab}" style="width:{tile}px;height:{tile}px;border-radius:{int(tile * .32)}px;border:0;background:{bg};display:flex;align-items:center;justify-content:center;box-shadow:inset 0 1px 0 rgba(255,255,255,.4)">{ico(I[k], int(tile * .48), 2)}</button>"""
    return f"""<div class="{cls}" style="height:{height}px;border-radius:{radius}px;display:flex;align-items:center;gap:{gap}px;padding:0 {pad}px">{cells}</div>"""


def weather_inline(fs=16):
    return f"""<div class="sh" style="display:flex;align-items:center;gap:8px;font-size:{fs}px;font-weight:500">{ico(I['cloud'], fs + 6, 2)}<span>32° · Parcialmente nublado</span></div>"""


# ================================================================================================
# Propuesta A · Cristal flotante (tarjetas de vidrio sobre el fondo)
# ================================================================================================

def a_right_vertical():
    return f"""<div style="flex:1;display:flex;flex-direction:column;gap:16px;min-width:0">
<div style="display:flex;gap:16px;height:132px">
  <div class="g sh" style="flex:1.35;border-radius:28px;padding:18px 22px;display:flex;flex-direction:column;justify-content:center">
    <div style="font-size:60px;font-weight:700;line-height:1;letter-spacing:-1px">{TIME} <span style="font-size:22px;font-weight:500">{AMPM}</span></div>
    <div class="dim" style="font-size:15px;margin-top:8px">{DATE}</div>
  </div>
  <div class="g sh" style="flex:1;border-radius:28px;padding:16px 20px;display:flex;align-items:center;gap:14px">
    {ico(I['cloud'], 44, 1.8)}
    <div><div style="font-size:36px;font-weight:700;line-height:1">32°</div><div class="dim" style="font-size:14px;margin-top:4px">Parcialmente nublado</div><div class="dim" style="font-size:13px;margin-top:2px">Máx 34° · Mín 24°</div></div>
  </div>
</div>
<div style="display:flex;gap:16px;flex:1;min-height:0">
  <div class="g sh" style="flex:1;border-radius:28px;padding:18px 22px;display:flex;flex-direction:column;justify-content:space-between">
    <div class="dim" style="font-size:14px;font-weight:500">Velocidad · GPS</div>
    <div><span style="font-size:88px;font-weight:900;line-height:.9;letter-spacing:-2px">48</span><span class="dim" style="font-size:20px"> km/h</span></div>
    <div style="display:flex;align-items:center;gap:8px;font-size:14px">{ico(I['wrench'], 18, 2)}<span class="dim">Cambio de aceite</span><span style="margin-left:auto;font-weight:700">820 km</span></div>
  </div>
  <div class="g sh" style="flex:1.25;border-radius:28px;padding:18px 20px;display:flex;flex-direction:column;gap:12px">
    <div style="display:flex;gap:14px;align-items:center">{art(76, 20)}
      <div style="min-width:0"><div style="font-size:18px;font-weight:700">Canción de prueba</div><div class="dim" style="font-size:14px;margin-top:2px">Artista · desde el celular</div></div></div>
    <div>{progress()}<div class="dim" style="display:flex;justify-content:space-between;font-size:12px;margin-top:5px"><span>1:12</span><span>3:08</span></div></div>
    <div style="margin-top:auto">{music_controls()}</div>
  </div>
</div>
{dock_labels('g sh')}
</div>"""


def a_vertical(content="v", status="Conectado", ok=True, title="Mirage A · Cristal flotante, celular vertical"):
    body = window("g", 282, content=content, status=status, ok=ok) + a_right_vertical()
    return page(title, "wp-atardecer", "display:flex;gap:16px;padding:16px", body)


def a_horizontal():
    body = f"""<div style="display:flex;gap:16px;flex:1;min-height:0">
{window('g', 664, 362, 'h', status='Conectado · horizontal')}
<div style="flex:1;display:flex;flex-direction:column;gap:16px;min-width:0">
  <div class="g sh" style="border-radius:28px;padding:18px 20px">
    <div style="font-size:54px;font-weight:700;line-height:1;letter-spacing:-1px">{TIME} <span style="font-size:20px;font-weight:500">{AMPM}</span></div>
    <div class="dim" style="font-size:14px;margin-top:8px">Vie 4 dic</div>
    <div style="margin-top:10px">{weather_inline(15)}</div>
  </div>
  <div class="g sh" style="flex:1;border-radius:28px;padding:16px 20px;display:flex;flex-direction:column;justify-content:space-between">
    <div class="dim" style="font-size:14px;font-weight:500">Velocidad · GPS</div>
    <div><span style="font-size:76px;font-weight:900;line-height:.9;letter-spacing:-2px">48</span><span class="dim" style="font-size:18px"> km/h</span></div>
    <div style="display:flex;align-items:center;gap:8px;font-size:13px">{ico(I['wrench'], 17, 2)}<span class="dim">Aceite</span><span style="margin-left:auto;font-weight:700">820 km</span></div>
  </div>
</div>
</div>
<div style="display:flex;gap:16px;height:116px">
  <div class="g sh" style="width:664px;border-radius:28px;padding:14px 18px;display:flex;align-items:center;gap:16px">
    {art(84, 20)}
    <div style="flex:1;min-width:0"><div style="font-size:18px;font-weight:700">Canción de prueba</div><div class="dim" style="font-size:14px;margin:2px 0 10px">Artista · desde el celular</div>{progress()}</div>
    {music_controls(56, 44)}
  </div>
  <div class="g" style="flex:1;border-radius:28px;display:grid;grid-template-columns:repeat(3,1fr);place-items:center;padding:8px">
    {''.join(f'<button class="ib" aria-label="{lab}" style="width:44px;height:44px;border-radius:14px;{"background:{{acento}};" if k == "phone" else ""}">{ico(I[k], 22, 2)}</button>' for k, lab in [("radio", "Radio"), ("bt", "Bluetooth"), ("cam", "Cámara"), ("phone", "Celular"), ("apps", "Apps"), ("gear", "Ajustes")])}
  </div>
</div>"""
    return page("Mirage A · Cristal flotante, celular horizontal", "wp-atardecer",
                "display:flex;flex-direction:column;gap:16px;padding:16px", body)


# ================================================================================================
# Propuesta B · Isla (pantalla de bloqueo: la hora sobre el fondo y cápsulas de vidrio)
# ================================================================================================

def island(fs=18):
    return f"""<div class="g sh" style="align-self:flex-start;border-radius:999px;height:60px;padding:0 22px;display:flex;align-items:center;gap:16px">
<span style="font-size:{fs + 8}px;font-weight:900">48</span><span class="dim" style="font-size:14px;margin-left:-10px">km/h</span>
<span style="width:1px;height:28px;background:rgba(255,255,255,.35)"></span>
{ico(I['wrench'], 18, 2)}<span style="font-size:15px">Aceite en <b>820 km</b></span></div>"""


def music_capsule(width_style="", h=84):
    return f"""<div class="g sh" style="{width_style}border-radius:{h // 2}px;height:{h}px;padding:0 14px 0 12px;display:flex;align-items:center;gap:14px">
{art(h - 24, (h - 24) // 2)}
<div style="flex:1;min-width:0"><div style="font-size:17px;font-weight:700">Canción de prueba</div><div class="dim" style="font-size:13px;margin:2px 0 8px">Artista · desde el celular</div>{progress()}</div>
{music_controls(52, 42)}</div>"""


def b_vertical():
    body = f"""{window('g', 270, radius=34, pad=8)}
<div style="flex:1;display:flex;flex-direction:column;gap:14px;min-width:0;padding:4px 0 0 4px">
  {weather_inline(17)}
  <div class="sh" style="font-size:132px;font-weight:300;line-height:.9;letter-spacing:-5px;margin-top:4px">{TIME}</div>
  <div class="sh" style="font-size:21px;font-weight:500;margin-top:-2px">{DATE}</div>
  <div style="flex:1"></div>
  {island()}
  {music_capsule()}
  <div style="display:flex;justify-content:center">{dock_icons('g', 76, 30, 52)}</div>
</div>"""
    return page("Mirage B · Isla, celular vertical", "wp-liquido", "display:flex;gap:22px;padding:16px", body)


def b_horizontal():
    body = f"""<div style="display:flex;gap:20px;flex:1;min-height:0">
{window('g', 664, 362, 'h', radius=34, pad=8, status='Conectado · horizontal')}
<div style="flex:1;display:flex;flex-direction:column;gap:10px;min-width:0;padding-top:6px">
  {weather_inline(15)}
  <div class="sh" style="font-size:100px;font-weight:300;line-height:.9;letter-spacing:-4px;margin-top:6px">{TIME}</div>
  <div class="sh" style="font-size:18px;font-weight:500">Vie 4 dic</div>
  <div style="flex:1"></div>
  {island(16)}
</div>
</div>
<div style="display:flex;gap:16px;align-items:center;height:96px">
  {music_capsule('width:664px;', 88)}
  <div style="flex:1;display:flex;justify-content:center">{dock_icons('g', 76, 30, 46, [("radio", "Radio"), ("bt", "Bluetooth"), ("phone", "Celular"), ("apps", "Apps"), ("gear", "Ajustes")], gap=8, pad=12)}</div>
</div>"""
    return page("Mirage B · Isla, celular horizontal", "wp-liquido",
                "display:flex;flex-direction:column;gap:14px;padding:16px", body)


# ================================================================================================
# Propuesta C · Panel único (una sola lámina de vidrio + barra de estado)
# ================================================================================================

def status_bar():
    return f"""<div class="g sh" style="height:46px;border-radius:23px;display:flex;align-items:center;padding:0 8px 0 18px;gap:14px">
<span style="display:flex;align-items:center;gap:8px;font-size:16px;font-weight:700"><span style="width:10px;height:10px;border-radius:5px;background:{{{{acento}}}}"></span>StradaOS</span>
<span style="margin-left:auto;margin-right:auto;font-size:18px;font-weight:700">{TIME} {AMPM}</span>
{ico(I['wifi'], 20, 2)}{ico(I['bt'], 20, 2)}
<span style="display:flex;align-items:center;gap:6px;font-size:15px;font-weight:500">{ico(I['cloud'], 20, 2)}32°</span>
<button class="ib" aria-label="Ajustes" style="width:34px;height:34px;border-radius:17px">{ico(I['gear'], 18, 2)}</button></div>"""


def maint_list(rows, fs=15):
    out = ""
    for i, (lab, val) in enumerate(rows):
        sep = '<div class="hl"></div>' if i else ""
        out += f"""{sep}<div style="display:flex;align-items:center;gap:10px;padding:9px 0;font-size:{fs}px">{ico(I['wrench'], 17, 2)}<span class="dim">{lab}</span><span style="margin-left:auto;font-weight:700">{val}</span></div>"""
    return out


MAINT = [("Cambio de aceite", "820 km"), ("Lavado", "1 día"), ("Llantas", "3.200 km")]


def app_row(items, tile=48, label=True):
    out = ""
    for k, lab in items:
        on = k == "phone"
        bg = "{{acento}}" if on else "rgba(255,255,255,.16)"
        lab_html = f'<span style="font-size:12px">{lab}</span>' if label else ""
        out += f"""<button aria-label="{lab}" class="sh" style="border:0;background:transparent;color:#fff;display:flex;flex-direction:column;align-items:center;gap:6px;padding:0"><span style="width:{tile}px;height:{tile}px;border-radius:{int(tile * .32)}px;background:{bg};display:flex;align-items:center;justify-content:center;box-shadow:inset 0 1px 0 rgba(255,255,255,.4)">{ico(I[k], int(tile * .48), 2)}</span>{lab_html}</button>"""
    return out


def c_vertical():
    body = f"""{status_bar()}
<div style="display:flex;gap:14px;flex:1;min-height:0">
{window('g', 272, radius=28, pad=9)}
<div class="g sh" style="flex:1;border-radius:28px;padding:18px 24px;display:flex;flex-direction:column;gap:14px;min-width:0">
  <div style="display:flex;gap:26px;align-items:center">
    <div style="flex:none"><div class="dim" style="font-size:14px;font-weight:500">Velocidad</div><div><span style="font-size:92px;font-weight:900;line-height:.95;letter-spacing:-3px">48</span><span class="dim" style="font-size:20px"> km/h</span></div></div>
    <div style="flex:1;min-width:0">{maint_list(MAINT)}</div>
  </div>
  <div class="hl"></div>
  <div style="display:flex;align-items:center;gap:16px">{art(70, 18)}
    <div style="flex:1;min-width:0"><div style="font-size:18px;font-weight:700">Canción de prueba</div><div class="dim" style="font-size:14px;margin:2px 0 10px">Artista · desde el celular</div>{progress()}</div>
    {music_controls(54, 44)}</div>
  <div class="hl"></div>
  <div style="flex:1;display:flex;align-items:center;justify-content:space-between">{app_row(DOCK, 50)}</div>
</div>
</div>"""
    return page("Mirage C · Panel único, celular vertical", "wp-ciudad",
                "display:flex;flex-direction:column;gap:14px;padding:14px", body)


def c_horizontal():
    body = f"""{status_bar()}
<div style="display:flex;gap:14px;flex:1;min-height:0">
<div style="width:664px;display:flex;flex-direction:column;gap:14px">
  {window('g', 664, 362, 'h', radius=28, pad=9, status='Conectado · horizontal')}
  <div class="g sh" style="flex:1;border-radius:24px;padding:0 14px;display:flex;align-items:center;gap:14px">
    {art(50, 14)}<div style="flex:1;min-width:0"><div style="font-size:16px;font-weight:700">Canción de prueba</div><div class="dim" style="font-size:13px">Artista · desde el celular</div></div>
    {music_controls(46, 38)}</div>
</div>
<div class="g sh" style="flex:1;border-radius:28px;padding:16px 20px;display:flex;flex-direction:column;gap:10px;min-width:0">
  <div class="dim" style="font-size:14px;font-weight:500">Velocidad</div>
  <div style="margin-top:-6px"><span style="font-size:84px;font-weight:900;line-height:.95;letter-spacing:-3px">48</span><span class="dim" style="font-size:18px"> km/h</span></div>
  <div>{maint_list(MAINT[:2], 14)}</div>
  <div class="hl"></div>
  <div style="flex:1;display:grid;grid-template-columns:repeat(3,1fr);place-items:center;row-gap:8px">{app_row([("radio", "Radio"), ("bt", "Bluetooth"), ("cam", "Cámara"), ("phone", "Celular"), ("apps", "Apps"), ("gear", "Ajustes")], 46)}</div>
</div>
</div>"""
    return page("Mirage C · Panel único, celular horizontal", "wp-ciudad",
                "display:flex;flex-direction:column;gap:14px;padding:14px", body)


# ================================================================================================
# Comunes: sin celular (mapa en vivo) y elegir el fondo
# ================================================================================================

def sin_celular():
    return a_vertical("map", "Sin celular · mapa en vivo", False, "Mirage · Sin celular: mapa en vivo en la ventana")


def elegir_fondo():
    def tile(wp, name, sel=False):
        ring = "box-shadow:0 0 0 3px {{acento}},0 6px 16px rgba(0,0,0,.35);" if sel else "box-shadow:0 0 0 1px rgba(255,255,255,.35);"
        chk = (f'<span style="position:absolute;right:8px;top:8px;width:26px;height:26px;border-radius:13px;background:{{{{acento}}}};display:flex;align-items:center;justify-content:center">{ico(I["check"], 16, 2.6)}</span>' if sel else "")
        return f"""<button aria-label="Fondo {name}{', elegido' if sel else ''}" style="border:0;padding:0;background:transparent;color:#fff;display:flex;flex-direction:column;gap:8px;align-items:center">
<span class="wp-{wp}" style="position:relative;display:block;width:132px;height:78px;border-radius:16px;{ring}">{chk}</span><span class="sh" style="font-size:13px">{name}</span></button>"""

    def seg(label, opts, on):
        btns = "".join(
            f'<button style="border:0;border-radius:999px;padding:8px 16px;font-size:14px;font-weight:500;color:#fff;background:{"{{acento}}" if o == on else "rgba(255,255,255,.14)"}">{o}</button>'
            for o in opts)
        return f"""<div style="display:flex;align-items:center;gap:14px"><span class="sh" style="width:190px;font-size:15px">{label}</span><div style="display:flex;gap:6px">{btns}</div></div>"""

    body = f"""<div style="position:absolute;inset:0;background:rgba(8,8,14,.38)"></div>
<div class="gd sh" style="position:absolute;left:182px;top:44px;width:660px;height:512px;border-radius:32px;padding:26px 30px;display:flex;flex-direction:column;gap:18px">
  <div><div style="font-size:24px;font-weight:700">Fondo de Mirage</div>
  <div class="dim" style="font-size:14px;margin-top:4px">Se ve detrás del vidrio. Elige uno incluido o una imagen tuya.</div></div>
  <div style="display:flex;justify-content:space-between">
    {tile('atardecer', 'Atardecer', True)}{tile('liquido', 'Líquido')}{tile('ciudad', 'Ciudad')}
    <button aria-label="Elegir imagen de la memoria o una USB" style="border:0;padding:0;background:transparent;color:#fff;display:flex;flex-direction:column;gap:8px;align-items:center">
      <span style="width:132px;height:78px;border-radius:16px;border:2px dashed rgba(255,255,255,.55);box-sizing:border-box;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:4px;font-size:12px">{ico(I['folder'], 24, 2)}Memoria o USB</span>
      <span class="sh" style="font-size:13px">Elegir imagen…</span></button>
  </div>
  <div class="hl"></div>
  {seg('Vidrio', ['Suave', 'Medio', 'Fuerte'], 'Medio')}
  {seg('Oscurecer el fondo', ['No', 'Un poco', 'Más'], 'Un poco')}
  {seg('Modo', ['Oscuro', 'Claro', 'Automático'], 'Oscuro')}
  <div style="flex:1"></div>
  <div style="display:flex;justify-content:flex-end;gap:10px">
    <button style="border:0;border-radius:999px;padding:12px 24px;font-size:15px;font-weight:500;color:#fff;background:rgba(255,255,255,.16)">Cancelar</button>
    <button style="border:0;border-radius:999px;padding:12px 28px;font-size:15px;font-weight:700;color:#fff;background:{{{{acento}}}}">Aplicar</button>
  </div>
</div>"""
    return page("Mirage · Elegir el fondo", "wp-atardecer", "", body)




# ================================================================================================
# Mirage Glass (propuesta A elegida): velocímetro en 3 estilos y reproductor con la portada detrás
# ================================================================================================
import math

NAME = "Mirage Glass"


def _pt(cx, cy, r, deg):
    a = math.radians(deg)
    return cx + r * math.cos(a), cy + r * math.sin(a)


def _arc(cx, cy, r, d0, d1):
    x0, y0 = _pt(cx, cy, r, d0); x1, y1 = _pt(cx, cy, r, d1)
    large = 1 if (d1 - d0) > 180 else 0
    return f"M{x0:.1f} {y0:.1f}A{r} {r} 0 {large} 1 {x1:.1f} {y1:.1f}"


def gauge_svg(style, size, speed=48, vmax=200):
    """Aro de StradaOS: 150° → 390° (de las 8 a las 4). Mixto = número grande + aguja corta; Analógico = aguja entera."""
    cx, cy, r = 100, 104, 82
    START, SWEEP = 150, 240
    ang = START + SWEEP * speed / vmax
    parts = [f'<path d="{_arc(cx, cy, r, START, START + SWEEP)}" stroke="rgba(255,255,255,.22)" stroke-width="10" fill="none" stroke-linecap="round"/>',
             f'<path d="{_arc(cx, cy, r, START, ang)}" stroke="{{{{acento}}}}" stroke-width="10" fill="none" stroke-linecap="round"/>']
    for v in range(0, vmax + 1, 10):
        a = START + SWEEP * v / vmax
        if v % 20 == 0:
            x, y = _pt(cx, cy, r - 16, a)
            parts.append(f'<circle cx="{x:.1f}" cy="{y:.1f}" r="2.2" fill="#fff"/>')
        if v % 40 == 0:
            x, y = _pt(cx, cy, r - 32, a)
            parts.append(f'<text x="{x:.1f}" y="{y + 4:.1f}" font-size="12" fill="rgba(255,255,255,.9)" text-anchor="middle" font-family="Roboto">{v}</text>')
    if style == "mixto":
        x0, y0 = _pt(cx, cy, r * 0.50, ang); x1, y1 = _pt(cx, cy, r * 0.97, ang)
        parts.append(f'<path d="M{x0:.1f} {y0:.1f}L{x1:.1f} {y1:.1f}" stroke="#fff" stroke-width="4" stroke-linecap="round"/>')
        parts.append(f'<text x="{cx}" y="{cy - 18}" font-size="13" fill="rgba(255,255,255,.85)" text-anchor="middle" font-family="Roboto">km/h</text>')
        parts.append(f'<text x="{cx}" y="{cy + 22}" font-size="46" font-weight="900" fill="#fff" text-anchor="middle" font-family="Roboto">{speed}</text>')
    else:
        x1, y1 = _pt(cx, cy, r * 0.86, ang)
        parts.append(f'<path d="M{cx} {cy}L{x1:.1f} {y1:.1f}" stroke="#fff" stroke-width="4" stroke-linecap="round"/>')
        parts.append(f'<circle cx="{cx}" cy="{cy}" r="8" fill="{{{{acento}}}}" stroke="#fff" stroke-width="2.5"/>')
        parts.append(f'<text x="{cx}" y="{cy + 50}" font-size="13" fill="rgba(255,255,255,.85)" text-anchor="middle" font-family="Roboto">km/h</text>')
    return (f'<svg width="{size}" height="{int(size * 150 / 184)}" viewBox="8 14 184 150" role="img" aria-label="{speed} km/h">'
            + "".join(parts) + "</svg>")


def speed_card(style, flex="flex:1;", big=124, gsize=258, compact=False):
    label = {"mixto": "Mixto", "analogico": "Analógico", "digital": "Digital"}[style]
    maint = f"""<div style="display:flex;align-items:center;gap:8px;font-size:{13 if compact else 14}px">{ico(I['wrench'], 17, 2)}<span class="dim">Cambio de aceite</span><span style="margin-left:auto;font-weight:700">820 km</span></div>"""
    if style == "digital":
        mid = f"""<div><span style="font-size:{big}px;font-weight:900;line-height:.9;letter-spacing:-2px">48</span><span class="dim" style="font-size:20px"> km/h</span></div>"""
        jc = "space-between"
    else:
        mid = f"""<div style="display:flex;justify-content:center;margin:2px 0 0">{gauge_svg(style, gsize)}</div>"""
        jc = "space-between"
    return f"""<div class="g sh" style="{flex}border-radius:28px;padding:16px 20px;display:flex;flex-direction:column;justify-content:{jc};min-width:0">
<div class="dim" style="font-size:14px;font-weight:500;display:flex;justify-content:space-between"><span>Velocidad · GPS</span><span style="font-size:12px;opacity:.8">{label}</span></div>
{mid}
{maint}</div>"""


def music_glass_v(flex="flex:1.25;"):
    """Reproductor como la referencia: la portada entera detrás y un vidrio que se funde con ella hacia abajo."""
    return f"""<div class="sh" style="{flex}border-radius:28px;position:relative;overflow:hidden;border:1px solid rgba(255,255,255,.30);box-shadow:inset 0 1px 0 rgba(255,255,255,.45),0 12px 32px rgba(0,0,0,.32);min-width:0">
<div class="cover" style="position:absolute;inset:0"></div>
<div class="mglass" style="position:absolute;left:0;right:0;bottom:0;height:66%"></div>
<div style="position:absolute;left:0;right:0;bottom:0;height:66%;background:linear-gradient(to bottom,rgba(0,0,0,0),rgba(10,6,20,.42))"></div>
<div style="position:absolute;left:0;right:0;bottom:0;padding:0 20px 16px;display:flex;flex-direction:column;gap:9px">
  <div><div style="font-size:21px;font-weight:700">Canción de prueba</div><div class="dim" style="font-size:14px;margin-top:2px">Artista · desde el celular</div></div>
  <div><div style="height:4px;border-radius:2px;background:rgba(255,255,255,.3)"><div style="width:38%;height:4px;border-radius:2px;background:#fff"></div></div>
  <div class="dim" style="display:flex;justify-content:space-between;font-size:12px;margin-top:5px"><span>1:12</span><span>3:08</span></div></div>
  {music_glass_controls()}
</div></div>"""


def music_glass_controls(big=54):
    return f"""<div style="display:flex;justify-content:center;align-items:center;gap:26px">
<button aria-label="Anterior" style="width:44px;height:44px;border:0;background:transparent;display:flex;align-items:center;justify-content:center">{PREV}</button>
<button aria-label="Pausa" style="width:{big}px;height:{big}px;border-radius:{big // 2}px;border:1px solid rgba(255,255,255,.35);background:rgba(255,255,255,.22);display:flex;align-items:center;justify-content:center;box-shadow:inset 0 1px 0 rgba(255,255,255,.5)"><svg width="22" height="22" viewBox="0 0 24 24" fill="#fff" aria-hidden="true"><path d="M7 5h3.5v14H7zM13.5 5H17v14h-3.5z"/></svg></button>
<button aria-label="Siguiente" style="width:44px;height:44px;border:0;background:transparent;display:flex;align-items:center;justify-content:center">{NEXT}</button></div>"""


def music_glass_h(width=664, height=116):
    return f"""<div class="sh" style="width:{width}px;height:{height}px;border-radius:28px;position:relative;overflow:hidden;border:1px solid rgba(255,255,255,.30);box-shadow:inset 0 1px 0 rgba(255,255,255,.45),0 12px 32px rgba(0,0,0,.32);flex:none">
<div class="cover" style="position:absolute;inset:0"></div>
<div class="mglassh" style="position:absolute;inset:0"></div>
<div style="position:absolute;inset:0;background:linear-gradient(to right,rgba(10,6,20,.45),rgba(10,6,20,.15) 55%,rgba(0,0,0,0))"></div>
<div style="position:absolute;left:20px;top:0;bottom:0;width:{int(width * .62)}px;display:flex;align-items:center;gap:18px">
  <div style="flex:1;min-width:0"><div style="font-size:19px;font-weight:700">Canción de prueba</div><div class="dim" style="font-size:14px;margin:2px 0 10px">Artista · desde el celular</div>
  <div style="height:4px;border-radius:2px;background:rgba(255,255,255,.3)"><div style="width:38%;height:4px;border-radius:2px;background:#fff"></div></div></div>
  {music_glass_controls(50)}
</div></div>"""


def mg_right_vertical(style):
    return f"""<div style="flex:1;display:flex;flex-direction:column;gap:16px;min-width:0">
<div style="display:flex;gap:16px;height:132px">
  <div class="g sh" style="flex:1.35;border-radius:28px;padding:18px 22px;display:flex;flex-direction:column;justify-content:center">
    <div style="font-size:60px;font-weight:700;line-height:1;letter-spacing:-1px">{TIME} <span style="font-size:22px;font-weight:500">{AMPM}</span></div>
    <div class="dim" style="font-size:15px;margin-top:8px">{DATE}</div>
  </div>
  <div class="g sh" style="flex:1;border-radius:28px;padding:16px 20px;display:flex;align-items:center;gap:14px">
    {ico(I['cloud'], 44, 1.8)}
    <div><div style="font-size:36px;font-weight:700;line-height:1">32°</div><div class="dim" style="font-size:14px;margin-top:4px">Parcialmente nublado</div><div class="dim" style="font-size:13px;margin-top:2px">Máx 34° · Mín 24°</div></div>
  </div>
</div>
<div style="display:flex;gap:16px;flex:1;min-height:0">
  {speed_card(style)}
  {music_glass_v()}
</div>
{dock_labels('g sh')}
</div>"""


def mg_vertical(style="mixto", content="v", status="Conectado", ok=True, wp="atardecer", title=None):
    body = window("g", 282, content=content, status=status, ok=ok) + mg_right_vertical(style)
    return page(title or f"{NAME} · celular vertical", f"wp-{wp}", "display:flex;gap:16px;padding:16px", body)


def mg_horizontal():
    body = f"""<div style="display:flex;gap:16px;flex:1;min-height:0">
{window('g', 664, 362, 'h', status='Conectado · horizontal')}
<div style="flex:1;display:flex;flex-direction:column;gap:16px;min-width:0">
  <div class="g sh" style="border-radius:28px;padding:18px 20px">
    <div style="font-size:54px;font-weight:700;line-height:1;letter-spacing:-1px">{TIME} <span style="font-size:20px;font-weight:500">{AMPM}</span></div>
    <div class="dim" style="font-size:14px;margin-top:8px">Vie 4 dic</div>
    <div style="margin-top:10px">{weather_inline(15)}</div>
  </div>
  {speed_card('digital', big=104, compact=True)}
</div>
</div>
<div style="display:flex;gap:16px;height:116px">
  {music_glass_h()}
  <div class="g" style="flex:1;border-radius:28px;display:grid;grid-template-columns:repeat(3,1fr);place-items:center;padding:8px">
    {''.join(f'<button class="ib" aria-label="{lab}" style="width:44px;height:44px;border-radius:14px;{"background:{{acento}};" if k == "phone" else ""}">{ico(I[k], 22, 2)}</button>' for k, lab in [("radio", "Radio"), ("bt", "Bluetooth"), ("cam", "Cámara"), ("phone", "Celular"), ("apps", "Apps"), ("gear", "Ajustes")])}
  </div>
</div>"""
    return page(f"{NAME} · celular horizontal (velocímetro digital)", "wp-boreal",
                "display:flex;flex-direction:column;gap:16px;padding:16px", body)


def mg_velocimetros():
    cards = "".join(
        f"""<div style="flex:1;display:flex;flex-direction:column;gap:12px;min-width:0">{speed_card(st, flex="flex:1;", gsize=264, big=150)}
<div class="sh" style="text-align:center;font-size:18px;font-weight:700">{lab}</div></div>"""
        for st, lab in [("mixto", "Mixto (de fábrica)"), ("analogico", "Analógico"), ("digital", "Digital")])
    body = f"""<div class="sh" style="font-size:26px;font-weight:700">Velocímetro de {NAME}</div>
<div class="sh dim" style="font-size:15px;margin-top:-10px">Ajustes → Pantalla de inicio → Velocímetro: Digital | Analógico | Mixto. Toma el color de acento.</div>
<div style="display:flex;gap:18px;flex:1;min-height:0">{cards}</div>"""
    return page(f"{NAME} · velocímetro en 3 estilos", "wp-neon", "display:flex;flex-direction:column;gap:18px;padding:26px 28px", body)


FONDOS = [("atardecer", "Atardecer"), ("liquido", "Líquido"), ("ciudad", "Ciudad"), ("boreal", "Boreal"), ("oceano", "Océano"),
          ("dunas", "Dunas"), ("neon", "Neón"), ("grafito", "Grafito"), ("bosque", "Bosque")]


def mg_fondos():
    tiles = "".join(
        f"""<div style="display:flex;flex-direction:column;gap:8px"><div class="wp-{k}" style="height:142px;border-radius:20px;box-shadow:0 0 0 1px rgba(255,255,255,.25),0 8px 20px rgba(0,0,0,.35)"></div><div style="font-size:15px;font-weight:500">{n}</div></div>"""
        for k, n in FONDOS)
    body = f"""<div style="font-size:26px;font-weight:700">Fondos incluidos en {NAME}</div>
<div style="font-size:15px;color:#b9bcc6;margin-top:-10px">Hechos para StradaOS (sin derechos de terceros). Se suman a «Elegir imagen…» de la memoria o una USB.</div>
<div style="display:grid;grid-template-columns:repeat(3,1fr);gap:16px 18px;flex:1">{tiles}</div>"""
    return page(f"{NAME} · fondos incluidos", "", "background:#111318;display:flex;flex-direction:column;gap:18px;padding:24px 28px", body)


def mg_elegir_fondo():
    def tile(wp, name, sel=False):
        ring = "box-shadow:0 0 0 3px {{acento}},0 6px 16px rgba(0,0,0,.35);" if sel else "box-shadow:0 0 0 1px rgba(255,255,255,.35);"
        chk = (f'<span style="position:absolute;right:6px;top:6px;width:22px;height:22px;border-radius:11px;background:{{{{acento}}}};display:flex;align-items:center;justify-content:center">{ico(I["check"], 14, 2.8)}</span>' if sel else "")
        return f"""<button aria-label="Fondo {name}{', elegido' if sel else ''}" style="border:0;padding:0;background:transparent;color:#fff;display:flex;flex-direction:column;gap:6px;align-items:center">
<span class="wp-{wp}" style="position:relative;display:block;width:118px;height:68px;border-radius:14px;{ring}">{chk}</span><span class="sh" style="font-size:12px">{name}</span></button>"""

    def seg(label, opts, on):
        btns = "".join(
            f'<button style="border:0;border-radius:999px;padding:8px 16px;font-size:14px;font-weight:500;color:#fff;background:{"{{acento}}" if o == on else "rgba(255,255,255,.14)"}">{o}</button>'
            for o in opts)
        return f"""<div style="display:flex;align-items:center;gap:14px"><span class="sh" style="width:190px;font-size:15px">{label}</span><div style="display:flex;gap:6px">{btns}</div></div>"""

    tiles = "".join(tile(k, n, k == "atardecer") for k, n in FONDOS)
    body = f"""<div style="position:absolute;inset:0;background:rgba(8,8,14,.38)"></div>
<div class="gd sh" style="position:absolute;left:132px;top:30px;width:760px;height:540px;border-radius:32px;padding:24px 30px;display:flex;flex-direction:column;gap:14px">
  <div><div style="font-size:24px;font-weight:700">Fondo de {NAME}</div>
  <div class="dim" style="font-size:14px;margin-top:4px">Se ve detrás del vidrio. Elige uno incluido o una imagen tuya.</div></div>
  <div style="display:grid;grid-template-columns:repeat(5,1fr);row-gap:12px;justify-items:center">
    {tiles}
    <button aria-label="Elegir imagen de la memoria o una USB" style="border:0;padding:0;background:transparent;color:#fff;display:flex;flex-direction:column;gap:6px;align-items:center">
      <span style="width:118px;height:68px;border-radius:14px;border:2px dashed rgba(255,255,255,.55);box-sizing:border-box;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:2px;font-size:11px">{ico(I['folder'], 22, 2)}Memoria o USB</span>
      <span class="sh" style="font-size:12px">Elegir imagen…</span></button>
  </div>
  <div class="hl"></div>
  {seg('Vidrio', ['Suave', 'Medio', 'Fuerte'], 'Medio')}
  {seg('Oscurecer el fondo', ['No', 'Un poco', 'Más'], 'Un poco')}
  {seg('Modo', ['Oscuro', 'Claro', 'Automático'], 'Oscuro')}
  <div style="flex:1"></div>
  <div style="display:flex;justify-content:flex-end;gap:10px">
    <button style="border:0;border-radius:999px;padding:12px 24px;font-size:15px;font-weight:500;color:#fff;background:rgba(255,255,255,.16)">Cancelar</button>
    <button style="border:0;border-radius:999px;padding:12px 28px;font-size:15px;font-weight:700;color:#fff;background:{{{{acento}}}}">Aplicar</button>
  </div>
</div>"""
    return page(f"{NAME} · elegir el fondo", "wp-atardecer", "", body)


FILES = {
    "MirageA-Vertical.dc.html": lambda: mg_vertical("mixto", title=f"{NAME} · celular vertical (velocímetro mixto)"),
    "MirageA-Horizontal.dc.html": mg_horizontal,
    "Mirage-SinCelular.dc.html": lambda: mg_vertical("analogico", "map", "Sin celular · mapa en vivo", False, "dunas",
                                                   f"{NAME} · sin celular: mapa en vivo (velocímetro analógico)"),
    "Mirage-Fondo.dc.html": mg_elegir_fondo,
    "Mirage-Velocimetro.dc.html": mg_velocimetros,
    "Mirage-Fondos.dc.html": mg_fondos,
}
for name, fn in FILES.items():
    with open(os.path.join(OUT, name), "w") as f:
        f.write(fn())
    print(name)
