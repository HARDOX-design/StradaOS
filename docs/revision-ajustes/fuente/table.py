# Tabla tema × opción, revisada en el código de main (2.41.0, 47e23ec)
# Estados: ok = funciona · par = parcial · no = se ve en Ajustes y no hace nada · na = no aplica (diseño del tema)
# add = se puede agregar (se marca junto al estado)
THEMES = [("clasico", "Clásico", "y sus 3 variantes gratis"), ("aurora", "Aurora", "gratis"), ("cobalto", "Cobalto", "gratis"),
          ("faro", "Faro", "premium"), ("carbono", "Carbono", "premium"), ("cards", "Premium Cards", "premium"),
          ("cockpit", "Sport Cockpit", "premium")]

R = []
def row(group, name, where, *cells):
    R.append((group, name, where, cells))

# (estado, nota, se_puede_agregar)
row("Tarjetas", "Reproductor izquierda / derecha", "Pantalla de inicio → Tarjetas",
    ("ok", "", 0), ("no", "orden fijo", 1), ("no", "orden fijo", 1), ("no", "columnas fijas", 1),
    ("no", "flota sobre el mapa", 1), ("no", "issue #91", 1), ("ok", "ajuste propio arriba", 0))
row("Tarjetas", "Tarjeta del reproductor", "Pantalla de inicio → Tarjetas",
    ("ok", "", 0), ("no", "siempre se ve", 1), ("no", "siempre se ve", 1), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0))
row("Tarjetas", "Tarjeta del vehículo", "Pantalla de inicio → Tarjetas",
    ("ok", "", 0), ("no", "siempre se ve", 1), ("no", "columna fija", 1), ("na", "el carro es el tema", 0),
    ("na", "el carro es el tema", 0), ("na", "no tiene", 0), ("na", "no tiene", 0))
row("Tarjetas", "Velocidad y servicio", "Pantalla de inicio → Tarjetas",
    ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "arriba", 0), ("par", "solo atenúa el velocímetro", 0))
row("Tarjetas", "Velocímetro digital / analógico / mixto", "Pantalla de inicio → Tarjetas",
    ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("na", "velocímetro propio", 0), ("na", "solo el número", 0), ("na", "velocímetro propio", 0))
row("Tarjetas", "Revoluciones junto al velocímetro", "Pantalla de inicio → Tarjetas",
    ("ok", "analógico o mixto", 0), ("ok", "analógico o mixto", 0), ("ok", "analógico o mixto", 0), ("ok", "", 0), ("ok", "", 0), ("na", "no aparece", 0), ("ok", "", 0))
row("Mapa", "Botones de conexión (AA / CarPlay)", "Pantalla de inicio → Mapa",
    ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "arriba", 0), ("ok", "arriba", 0), ("ok", "arriba", 0))
row("Mapa", "Botón del navegador (tamaño y lado)", "Pantalla de inicio → Mapa",
    ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("no", "se usa el buscador", 0), ("no", "se usa el buscador", 0), ("no", "se usa el buscador", 0), ("no", "se usa el buscador", 0))
row("Mapa", "Velocímetro sobre el mapa", "Pantalla de inicio → Mapa",
    ("ok", "sin tarjeta del vehículo", 0), ("na", "«Solo mapa» trae el suyo", 0), ("na", "", 0), ("na", "", 0), ("na", "", 0), ("na", "", 0), ("na", "", 0))
row("Barra de arriba", "Íconos de Wi-Fi y Bluetooth · formato de hora", "Pantalla de inicio → Barra de arriba",
    ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0))
row("Barra de apps", "Normal / Compacta / Lateral / Oculta", "Barra de apps → Diseño",
    ("ok", "", 0), ("par", "solo Normal u Oculta", 0), ("par", "solo Normal u Oculta", 0), ("par", "solo Normal u Oculta", 0),
    ("par", "solo Normal u Oculta", 0), ("par", "solo Normal u Oculta", 0), ("par", "solo Normal u Oculta", 0))
row("Barra de apps", "Lado de la barra", "Barra de apps (Clásico) · Pantalla de inicio → Tema premium (Cards, Cockpit)",
    ("ok", "con la Lateral", 0), ("na", "píldora abajo", 0), ("na", "píldora abajo", 0), ("na", "bajo el reproductor", 0),
    ("no", "solo izquierda · #91", 1), ("ok", "escondido en Pantalla de inicio", 0), ("ok", "escondido en Pantalla de inicio", 0))
row("Barra de apps", "Nombres de los botones", "Barra de apps → Diseño",
    ("ok", "", 0), ("no", "píldora sin nombres", 0), ("no", "píldora sin nombres", 0), ("no", "píldora sin nombres", 0),
    ("no", "píldora sin nombres", 0), ("ok", "", 0), ("ok", "", 0))
row("Barra de apps", "Cantidad de botones", "Barra de apps → Diseño",
    ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0))
row("Barra de apps", "Tamaño de los íconos", "Barra de apps → Diseño",
    ("ok", "", 0), ("par", "Muy grande y Enorme = Grande", 0), ("par", "Muy grande y Enorme = Grande", 0), ("par", "Muy grande y Enorme = Grande", 0),
    ("par", "Muy grande y Enorme = Grande", 0), ("ok", "", 0), ("ok", "", 0))
row("Barra de apps", "Íconos StradaOS / de las apps · pack", "Apariencia → Íconos",
    ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0))
row("Otros", "Mantenimiento en el inicio", "Mantenimientos → En el inicio",
    ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("no", "tiene su tarjeta", 0), ("no", "tiene su tarjeta", 0), ("no", "tiene su tarjeta", 0), ("no", "tiene su tarjeta", 0))
row("Otros", "Mostrar el clima", "Mapa y clima → Clima",
    ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0))
row("Otros", "Diseño horizontal / vertical", "Pantalla de inicio → Diseño",
    ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0), ("ok", "", 0))

LBL = {"ok": ("✓", "#22c55e"), "par": ("◐", "#f59e0b"), "no": ("✗", "#ef4444"), "na": ("—", "#6b7280")}

def html():
    th = "".join(f'<th><img src="{k}.png"><b>{n}</b><span>{s}</span></th>' for k, n, s in THEMES)
    body = []
    last = None
    for g, name, where, cells in R:
        if g != last:
            body.append(f'<tr class="g"><td colspan="8">{g}</td></tr>'); last = g
        tds = []
        for st, note, add in cells:
            sym, col = LBL[st]
            plus = '<i class="add">+ se puede</i>' if add else ""
            tds.append(f'<td class="c {st}"><em style="color:{col}">{sym}</em><small>{note}</small>{plus}</td>')
        body.append(f'<tr><td class="o"><b>{name}</b><small>{where}</small></td>{"".join(tds)}</tr>')
    return f"""<!doctype html><html><head><meta charset="utf-8"><style>
@font-face{{font-family:R;src:url(roboto-latin-400-normal.woff2)}}@font-face{{font-family:R;font-weight:700;src:url(roboto-latin-700-normal.woff2)}}
body{{margin:0;background:#15171C;color:#F2F3F5;font-family:R;padding:28px 28px 22px;width:1500px}}
h1{{font-size:30px;margin:0 0 4px}} p.s{{color:#8B9099;margin:0 0 18px;font-size:15px}}
table{{border-collapse:separate;border-spacing:0;width:100%;background:#1E2128;border-radius:18px;overflow:hidden}}
th{{padding:12px 6px 10px;font-weight:400;vertical-align:bottom;width:150px;border-bottom:1px solid #2A2E37}}
th img{{width:142px;border-radius:8px;display:block;margin:0 auto 8px}} th b{{display:block;font-size:15px}} th span{{color:#8B9099;font-size:12px}}
th.o{{width:300px;text-align:left;padding-left:18px;color:#8B9099;font-size:13px}}
td{{border-bottom:1px solid #2A2E37;padding:7px 6px;text-align:center;vertical-align:middle}}
td.o{{text-align:left;padding-left:18px}} td.o b{{display:block;font-size:15px}} td.o small{{color:#8B9099;font-size:11.5px}}
td.c em{{font-style:normal;font-size:21px;font-weight:700;display:block;line-height:1.1}}
td.c small{{display:block;color:#8B9099;font-size:11px;line-height:1.25}}
td.no{{background:rgba(239,68,68,.07)}} td.par{{background:rgba(245,158,11,.06)}}
i.add{{display:inline-block;margin-top:3px;font-style:normal;font-size:10.5px;color:#60a5fa;border:1px solid #60a5fa55;border-radius:8px;padding:0 6px}}
tr.g td{{background:#262A33;color:#C5C8CE;font-weight:700;font-size:12px;letter-spacing:.08em;text-transform:uppercase;text-align:left;padding:6px 18px}}
.leg{{margin-top:14px;color:#C5C8CE;font-size:14px;display:flex;gap:26px}} .leg b{{font-size:18px;margin-right:6px}}
</style></head><body>
<h1>Qué opción sirve en cada tema</h1><p class="s">Revisado en el código de la 2.41.0. Una ✗ es un ajuste que se ve en Ajustes y no cambia nada con ese tema puesto.</p>
<table><tr><th class="o">Opción · dónde está hoy</th>{th}</tr>{''.join(body)}</table>
<div class="leg"><span><b style="color:#22c55e">✓</b>funciona</span><span><b style="color:#f59e0b">◐</b>funciona a medias</span><span><b style="color:#ef4444">✗</b>se ve y no hace nada</span><span><b style="color:#6b7280">—</b>no aplica por el diseño del tema</span><span><i class="add">+ se puede</i> se puede agregar al tema</span></div>
</body></html>"""

if __name__ == "__main__":
    open("/home/claude/rev/html/tabla.html", "w").write(html())
    # resumen en Markdown para el repo
    md = ["| Opción | " + " | ".join(n for _, n, _ in THEMES) + " |", "|---|" + "---|" * len(THEMES)]
    sym = {"ok": "✓", "par": "◐", "no": "✗", "na": "—"}
    for g, name, where, cells in R:
        cs = []
        for st, note, add in cells:
            t = sym[st] + (f" {note}" if note else "") + (" (+)" if add else "")
            cs.append(t)
        md.append(f"| **{name}** ({where}) | " + " | ".join(cs) + " |")
    open("/home/claude/rev/tabla.md", "w").write("\n".join(md) + "\n")
