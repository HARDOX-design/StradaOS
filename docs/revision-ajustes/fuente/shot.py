import sys
from playwright.sync_api import sync_playwright
# uso: shot.py archivo.html salida.png ancho alto(0=página completa) escala
f,o,w,h,sc=sys.argv[1],sys.argv[2],int(sys.argv[3]),int(sys.argv[4]),float(sys.argv[5])
with sync_playwright() as p:
    b=p.chromium.launch(); pg=b.new_page(viewport={'width':w,'height':max(h,300)},device_scale_factor=sc)
    pg.goto('file://'+f); pg.wait_for_timeout(400)
    pg.screenshot(path=o,full_page=(h==0)); b.close()
