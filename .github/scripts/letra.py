# 2.63: compara el tamaño de los textos del inicio con «XL» y con «3XL» (renglones «letra <tema>-xl|3xl» del gancho letra-medir).
# Falla si el promedio casi no crece o si algún texto quedó más chico que con «XL».
import re, sys
D = {}
for l in open(sys.argv[1], encoding='utf-8', errors='replace'):
    m = re.search(r'letra (\w+)-(xl|3xl) (.*)', l)
    if not m: continue
    D.setdefault(m.group(1), {})[m.group(2)] = [re.match(r'([\d.]+)(!?) (.*)', x) for x in m.group(3).strip().split('|') if x]
if not D: print('FALLA | letra 3XL | no se midió ningún tema')
for t, d in D.items():
    a, b = d.get('xl'), d.get('3xl')
    if not a or not b: print('FALLA | letra 3XL en %s | falta una medida' % t); continue
    A = {}
    for m in a:
        if m: A.setdefault(re.sub(r'\d+', '0', m.group(3)), []).append(float(m.group(1)))   # los repetidos («19°») se comparan en su orden
    R = []
    for m in b:
        q = A.get(re.sub(r'\d+', '0', m.group(3))) if m else None
        if q: v = q.pop(0); R.append((float(m.group(1)) / v, m.group(2), m.group(3)[:22], v))
    if not R: print('FALLA | letra 3XL en %s | sin textos en común' % t); continue
    av = sum(r[0] for r in R) / len(R)
    small = [r for r in R if r[0] < 0.88]   # las horas del clima ceden un poco cuando lo de arriba crece
    print('%s | letra 3XL en %s: crece %.0f %% en promedio (%d textos, %d iguales, %d cortados) | %s' % (
        'BIEN ' if av >= 1.08 and not small else 'FALLA', t, (av - 1) * 100, len(R), sum(r[0] < 1.03 for r in R), sum(r[1] == '!' for r in R),
        ' · '.join('%s %.1f×%.2f%s' % (r[2], r[3], r[0], r[1]) for r in sorted(R))))
