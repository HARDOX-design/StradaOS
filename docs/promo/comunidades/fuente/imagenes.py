import sys,importlib.util,cv2
from playwright.sync_api import sync_playwright
src=open('/home/claude/smain/docs/promo/2.57/fuente/gen.py').read()
import types;m=types.ModuleType('g57');m.__file__='/home/claude/smain/docs/promo/2.57/fuente/gen.py';exec(compile(src,m.__file__,'exec'),m.__dict__)
I='/home/claude/prom/img';m.C=I+'/cap'
T={'en':dict(h1="Two apps. One car screen.",p1="Halo, a theme for StradaOS, the open source launcher for Android head units.",n1="Two apps at once: Android 9 or newer, if your screen allows free-form windows. Demo apps shown.",k="Optional paid theme"),
'es':dict(h1="Dos apps en la pantalla de tu carro",p1="Halo, un tema de StradaOS, el launcher de código abierto para pantallas Android.",n1="Dos apps a la vez: Android 9 o más nuevo, si tu pantalla permite ventanas libres. Apps de muestra.",k="Tema de pago opcional"),
'it':dict(h1="Due app, un solo schermo",p1="Halo, un tema di StradaOS, il launcher open source per autoradio Android.",n1="Due app insieme: Android 9 o successivo, se il tuo schermo permette le finestre libere. App dimostrative.",k="Tema a pagamento, facoltativo"),
'pt':dict(h1="Dois apps na mesma tela",p1="Halo, um tema do StradaOS, o launcher de código aberto para centrais Android.",n1="Dois apps ao mesmo tempo: Android 9 ou mais novo, se a sua tela permitir janelas livres. Apps de demonstração.",k="Tema pago opcional")}
with sync_playwright() as p:
    b=p.chromium.launch(executable_path='/usr/bin/google-chrome')
    for L in T:
        for f in ('land','port'):
            W,H,q=m.SZ[f];pg=b.new_page(viewport={'width':W,'height':H},device_scale_factor=q);h=m.p1(L,f,T[L]).replace('url(_bg.jpg)',f'url(file://{m.H}/_bg.jpg)')
            open(I+'/_p.html','w').write(f'<meta charset=utf8><style>{m.CSS}</style>'+h);pg.goto(f'file://{I}/_p.html');pg.evaluate('document.fonts.ready');pg.wait_for_timeout(400);pg.screenshot(path=f'{I}/{L}-{f}.jpg',type='jpeg',quality=93);pg.close()
    b.close()
import os;os.remove(m.H+'/_bg.jpg')
from PIL import Image
S=Image.new('RGB',(1640,1500),'#777')
for i,L in enumerate(T):
    a=Image.open(f'{I}/{L}-land.jpg');a=a.resize((800,450));S.paste(a,((i%2)*820,(i//2)*460));a=Image.open(f'{I}/{L}-port.jpg').resize((400,500));S.paste(a,(i*410,940))
S.save(I+'/_hoja.jpg',quality=88)
