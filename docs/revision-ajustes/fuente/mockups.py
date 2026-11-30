H = "/home/claude/rev/html/"
CATS = [("arrow_back", "Volver al inicio"), ("star", "Personalización"), ("directions_car", "Tu vehículo"), ("car_repair", "Mantenimientos"),
        ("dehaze", "Pantalla de inicio"), ("apps", "Barra de apps"), ("palette", "Apariencia"), ("usb", "Conexión"), ("map", "Mapa y clima"),
        ("music_note", "Música"), ("tune", "Sistema"), ("info", "Acerca de")]


def side(sel, groups=None, top=16, left=16):
    out = [f'<div class="side" style="left:{left}px;top:{top}px"><div class="brand"><img src="logo.png">StradaOS</div>']
    if groups is None:
        for i, (ic, n) in enumerate(CATS):
            out.append(f'<div class="it{" sel" if n == sel else ""}"><img src="ic/{ic}.png">{n}</div>')
            if i == 0: out.append('<div class="div"></div>')
    else:
        out.append(f'<div class="it"><img src="ic/arrow_back.png">Volver al inicio</div><div class="div"></div>')
        for g, items in groups:
            out.append(f'<div class="grp">{g}</div>')
            for ic, n in items:
                out.append(f'<div class="it{" sel" if n == sel else ""}" style="height:33px"><img src="ic/{ic}.png">{n}</div>')
    out.append("</div>")
    return "".join(out)


def page(body, title):
    return f'<!doctype html><html><head><meta charset="utf-8"><link rel="stylesheet" href="base.css"><title>{title}</title></head><body>{body}</body></html>'


def seg(opts, on):
    return '<div class="seg">' + "".join(f'<i class="{"on" if i == on else ""}">{o}</i>' for i, o in enumerate(opts)) + "</div>"


def row(t, s, ctrl, off=False, why=None, new=False):
    n = '<span class="new" style="display:inline">NUEVO</span>' if new else ""
    w = f'<em class="why">{why}</em>' if why else ""
    sub = f"<span>{s}</span>" if s else ""
    return f'<div class="row{" off" if off else ""}"><div class="t"><b>{t}{n}</b>{sub}{w}</div>{ctrl}</div>'


SW_ON, SW_OFF = '<div class="sw on"></div>', '<div class="sw"></div>'
def val(v): return f'<span class="val">{v}</span><img class="chev" src="ic/chevron_right.png">'

banner = ('<div class="banner"><img class="th" src="carbono.png"><div class="t"><b>Tema en uso: Carbono</b>'
          '<span>Las opciones atenuadas no cambian nada con este tema. Vuelven a funcionar si cambias de tema.</span></div>'
          '<div class="btn g">Cambiar tema</div></div>')

# 1) Pantalla de inicio con Carbono puesto
b1 = side("Pantalla de inicio") + '<div class="main"><h1>Pantalla de inicio</h1>' + banner
b1 += '<div class="h2">Tarjetas</div><div class="card">'
b1 += row("Reproductor de música", "Ponlo del lado del conductor para tenerlo a la mano", seg(["Izquierda", "Derecha"], 1), off=True, why="En Carbono el reproductor va sobre el mapa")
b1 += row("Tarjeta del reproductor", "Si la ocultas, el mapa gana espacio", SW_ON)
b1 += row("Tarjeta del vehículo", "Si la ocultas, la velocidad pasa arriba", SW_ON, off=True, why="Carbono siempre muestra tu vehículo")
b1 += row("Velocidad y servicio", "En la tarjeta del vehículo", SW_ON)
b1 += row("Revoluciones junto al velocímetro", "Con las RPM del escáner OBD", SW_OFF)
b1 += '</div><div class="h2">Mapa</div><div class="card">'
b1 += row("Botones de conexión", None, val("Android Auto y CarPlay"))
b1 += row("Botón del navegador", None, val("Normal"), off=True, why="En Carbono se navega con «Ir a…» del mapa")
b1 += "</div></div><div class='tag'>PROPUESTA</div>"
open(H + "m-inicio.html", "w").write(page(b1, "inicio"))

# 2) Barra de apps con Carbono puesto (#91)
b2 = side("Barra de apps") + '<div class="main"><h1>Barra de apps</h1>' + banner
b2 += '<div class="h2">Diseño de la barra</div><div class="card">'
b2 += row("Barra de botones", "En Carbono la barra es una píldora: se ve o se oculta", seg(["Visible", "Oculta"], 0))
b2 += row("Lado de la barra", "Del lado del conductor (volante a la derecha: Derecha)", seg(["Izquierda", "Derecha"], 1), new=True)
b2 += row("Nombres de los botones", "Debajo de cada ícono", SW_ON, off=True, why="La píldora de Carbono no tiene espacio para nombres")
b2 += row("Cantidad de botones", "«Apps» siempre queda al final", val("7"))
b2 += row("Tamaño de los íconos", "En Carbono, Muy grande y Enorme se ven como Grande", val("Grande"))
b2 += row("Íconos de la barra", "Apps: el ícono de la app que abre cada botón", seg(["StradaOS", "Apps"], 0))
b2 += "</div></div><div class='tag'>PROPUESTA</div>"
open(H + "m-barra.html", "w").write(page(b2, "barra"))

# 3) Personalización con pestañas Gratis | Premium y 2 por fila
PREM = [("aurora", "Aurora", "Gratis", "Arco de color difuminado, la hora en grande con música, vehículo y clima arriba y el mapa a lo ancho."),
        ("cobalto", "Cobalto", "Gratis", "Azul noche en tres columnas: el mapa se difumina hasta el reproductor de carátula redonda."),
        ("faro", "Faro", "Premium", "Fondo carbón con un haz de luz. Velocímetro y carro visto desde arriba que enciende los faros."),
        ("carbono", "Carbono", "En uso", "Tu vehículo en grande con el velocímetro y el mapa con el reproductor y el clima flotando."),
        ("cards", "Premium Cards", "Premium", "Tarjetas sobrias en tres columnas: reproductor alto, mapa, la hora en grande y el clima."),
        ("cockpit", "Sport Cockpit", "Premium", "Tablero en píldora: velocímetro deportivo y mapa redondos con el logo al medio.")]
cells = []
for k, n, badge, d in PREM:
    use = badge == "En uso"
    bstyle = "background:#FE3211;color:#fff" if use else "background:#2A1416;color:#FE3211"
    btn = '<div class="btn g">Quitar</div>' if use else ('<div class="btn">Aplicar</div>' if badge == "Gratis" else '<div class="btn">Desbloquear</div>')
    cells.append(f'''<div style="background:{'#2A1416' if use else '#1E2128'};border-radius:16px;padding:9px;{'outline:2px solid #FE3211;' if use else ''}">
<div style="position:relative"><img src="{k}.png" style="width:100%;border-radius:10px;display:block">
<div style="position:absolute;right:6px;bottom:6px;display:flex;background:#000a;border-radius:12px;padding:2px">
<i style="font:700 10.5px R;color:#fff;background:#FE3211;border-radius:10px;padding:2px 8px;font-style:normal">Oscuro</i><i style="font:400 10.5px R;color:#ddd;padding:2px 8px;font-style:normal">Claro</i></div></div>
<div style="display:flex;align-items:center;margin:8px 2px 2px"><b style="flex:1;font-size:15px">{n}</b><span style="{bstyle};font:700 11px R;border-radius:10px;padding:2px 8px">{badge}</span></div>
<div style="color:#8B9099;font-size:11.5px;line-height:1.35;height:31px;overflow:hidden;margin:0 2px 8px">{d}</div>
<div style="display:flex;gap:8px;align-items:center">{btn}<span style="color:#8B9099;font-size:11.5px">Ver más</span></div></div>''')
grid = '<div style="display:grid;grid-template-columns:1fr 1fr;gap:12px">' + "".join(cells) + "</div>"
b3 = side("Personalización") + '<div class="main"><h1>Personalización</h1>'
b3 += ('<div style="display:flex;align-items:center;gap:12px;margin:0 0 12px 2px">' + seg(["Gratis · 4", "Premium · 6"], 1)
       + '<span style="flex:1"></span>' + seg(["Horizontal", "Vertical"], 0) + "</div>")
b3 += grid + "</div><div class='tag'>PROPUESTA</div>"
open(H + "m-personalizacion.html", "w").write(page(b3, "personalizacion"))

# 4) Organización de Ajustes: hoy vs propuesta
NEW = [("PANTALLA", [("star", "Personalización"), ("palette", "Apariencia"), ("dehaze", "Pantalla de inicio"), ("apps", "Barra de apps")]),
       ("TU CARRO", [("directions_car", "Tu vehículo"), ("car_repair", "Mantenimientos"), ("map", "Mapa y clima"), ("music_note", "Música"), ("usb", "Conexión")]),
       ("STRADAOS", [("tune", "Sistema"), ("info", "Acerca de")])]
moves = [("Personalización", "suma «Ajustes de este tema» (color del carro, intensidad del mapa, lado de la barra y del reproductor del tema). Hoy están escondidos en Pantalla de inicio → Tema premium."),
         ("Pantalla de inicio", "solo Tarjetas, Barra de arriba y Diseño, y solo con lo que el tema usa (el resto atenuado)."),
         ("Mapa y clima", "recibe los botones del mapa: conexión, botón del navegador y velocímetro sobre el mapa."),
         ("Barra de apps", "recibe «Íconos de la barra» y el pack de íconos (hoy en Apariencia) y el lado de la barra para todos los temas."),
         ("Sistema", "recibe Pantalla en reposo y Pantalla completa (hoy al final de Pantalla de inicio)."),
         ("Grupos", "Pantalla · Tu carro · StradaOS: el orden de la barra lateral dice qué hay en cada parte.")]
mv = "".join(f'<div style="margin-bottom:9px"><b style="color:#FE3211;font-size:13px">{a}</b><div style="color:#C5C8CE;font-size:12.5px;line-height:1.35">{b}</div></div>' for a, b in moves)
b4 = ('<div style="position:absolute;left:16px;top:6px;color:#8B9099;font:700 12px R;letter-spacing:.06em">HOY</div>' + side("Personalización", top=26)
      + '<div style="position:absolute;left:272px;top:6px;color:#FE3211;font:700 12px R;letter-spacing:.06em">PROPUESTA</div>' + side("Personalización", NEW, top=26, left=272)
      + f'<div class="card" style="position:absolute;left:528px;top:26px;width:480px;height:558px;padding:14px 18px"><div style="font:700 18px R;margin-bottom:10px">Qué cambia de lugar</div>{mv}'
      + '<div style="color:#8B9099;font-size:11.5px;margin-top:6px">Los números internos de cada sección no cambian (los usan los ganchos «ajustes:N» de la regresión).</div></div>')
open(H + "m-organizacion.html", "w").write(page(b4, "organizacion"))
