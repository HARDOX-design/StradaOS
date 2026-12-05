"""Los 9 fondos de Mirage Glass para la app (app/src/main/assets/mirage/).

Los 3 primeros (Atardecer, Líquido, Ciudad) salen de fondos.py, que dibuja a 1024x600 fijo: se generan así y se
agrandan con LANCZOS (son suaves y con grano, no pierden). Los otros 6 salen de fondos2.py al tamaño pedido.
Uso: python3 fondos_app.py [ANCHO ALTO CARPETA]   (por defecto 1280 750 app/src/main/assets/mirage)
"""
import os
import subprocess
import sys
import tempfile

from PIL import Image

W = int(sys.argv[1]) if len(sys.argv) > 1 else 1280
H = int(sys.argv[2]) if len(sys.argv) > 2 else 750
OUT = sys.argv[3] if len(sys.argv) > 3 else os.path.join(os.path.dirname(__file__), "..", "..", "app", "src", "main", "assets", "mirage")
HERE = os.path.dirname(os.path.abspath(__file__))
os.makedirs(OUT, exist_ok=True)

with tempfile.TemporaryDirectory() as tmp:
    os.makedirs("/tmp/mirage", exist_ok=True)
    subprocess.check_call([sys.executable, os.path.join(HERE, "fondos.py")], cwd=tmp)
    for n in ("atardecer", "liquido", "ciudad"):
        Image.open(f"/tmp/mirage/fondo-{n}.jpg").resize((W, H), Image.LANCZOS).save(os.path.join(OUT, f"{n}.jpg"), quality=84, optimize=True, progressive=False)
        print(n)
    subprocess.check_call([sys.executable, os.path.join(HERE, "fondos2.py"), str(W), str(H), tmp])
    for n in ("boreal", "oceano", "dunas", "neon", "grafito", "bosque"):
        Image.open(os.path.join(tmp, f"fondo-{n}.jpg")).save(os.path.join(OUT, f"{n}.jpg"), quality=84, optimize=True, progressive=False)
