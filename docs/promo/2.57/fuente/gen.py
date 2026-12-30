"""Imágenes del anuncio de fin de año (StradaOS 2.57: Halo, Link en Google Play, StradaOS para quien llega, feliz 2027).
Uso: python3 docs/promo/2.57/fuente/gen.py [filtro]   (cap/ = capturas reales del modo halo-promo; las dos apps que se ven son inventadas)"""
import os, re, sys, cv2, importlib.util
from playwright.sync_api import sync_playwright
H=os.path.dirname(os.path.abspath(__file__)); R=os.path.abspath(H+"/../../../.."); O=os.path.dirname(H)
def mod(n,p):
    s=importlib.util.spec_from_file_location(n,p); m=importlib.util.module_from_spec(s); s.loader.exec_module(m); return m
g=mod("play",R+"/docs/promo/play/fuente/gen.py"); lk=mod("link",R+"/docs/play/ficha-link-2026-12/gen.py")   # lk se cambia a su carpeta
dev,marca,play,SZ,CURVA=g.dev,g.marca,g.play,g.SZ,g.CURVA; C=H+"/cap"; V=R+"/docs/play/ficha-2026-12/cap"
T={"es":dict(h1="La multitarea llega a StradaOS",p1="Halo, el tema nuevo: dos apps a la vez, lado a lado.",n1="Dos apps: Android 9 o más nuevo, si tu pantalla permite ventanas libres. El mapa y tus videos: en cualquier pantalla.",k="Tema de pago, opcional",
  h2="Tú decides qué va en cada tarjeta",p2="Abre dos, deja una o escóndelas. El fondo cambia con la hora del día.",c=["Dos apps","Mapa y videos","Mapa y música","Sin tarjetas"],
  h3="StradaOS Link ya está en Google Play",p3="Pasa la pantalla de tu celular a la del carro, por Wi-Fi y sin cables. Es gratis.",n3="En la foto, con el tema Mirage Glass (de pago). El panel gratis viene con StradaOS.",
  h4="¿Primera vez que ves StradaOS?",p4="Cambia el menú viejo de tu pantalla Android de carro por uno moderno.",f=["Mapa en vivo y sin internet, con voz","Tu música y tus videos","Velocímetro y mantenimientos","Android Auto y CarPlay a un toque*"],z="Gratis, sin anuncios y de código abierto",n4="*Si tu pantalla ya trae la app para usarlos. APK desde Android 4.1; Google Play, Android 6 o más nuevo.",
  h5="¡Feliz 2027!",p5="Más de 60.000 descargas en GitHub en 2026. Gracias por llevar StradaOS en tu carro.",g=g.T["es"]["g"]),
 "en":dict(h1="Multitasking comes to StradaOS",p1="Halo, the new theme: two apps at once, side by side.",n1="Two apps: Android 9 or newer, if your screen allows free-form windows. The map and your videos: any screen.",k="Paid theme, optional",
  h2="You choose what goes in each card",p2="Open two, keep one or hide them. The background changes with the time of day.",c=["Two apps","Map and videos","Map and music","No cards"],
  h3="StradaOS Link is on Google Play",p3="Cast your phone screen to your car screen over Wi-Fi, no cables. It's free.",n3="Shown with the Mirage Glass theme (paid). The free panel comes with StradaOS.",
  h4="New to StradaOS?",p4="Swap the dated menu on your Android car screen for a modern one.",f=["Live and offline map with voice","Your music and your videos","Speedometer and maintenance","Android Auto and CarPlay, one tap away*"],z="Free, no ads, open source",n4="*If your screen already has the app for them. APK from Android 4.1; Google Play, Android 6 or newer.",
  h5="Happy 2027!",p5="Over 60,000 GitHub downloads in 2026. Thank you for having StradaOS in your car.",g=g.T["en"]["g"])}
CSS=g.CSS+""".ch{display:inline-block;border:2px solid #ffffff80;border-radius:40px;padding:.42em 1em;font-weight:500}.n{position:absolute;color:#ffffffc9;line-height:1.35}
.f{display:flex;flex-direction:column;width:100%}.f div{border-top:2px solid #ffffff2e;padding:.52em 0;font-weight:500;line-height:1.2}"""
def noche(W,Hh,q,dw,X,Y,cap,ov):
    cx,cy=g.fondo(int(W*q),int(Hh*q),dw*q*.86,q*X,q*Y,H+"/_bg.jpg")
    return f'<div style="position:absolute;inset:0;background:url(_bg.jpg) 0 0/100% 100%"></div><div style="position:absolute;inset:0;background:{ov}"></div>'+dev(cap,cx/q-dw/2,cy/q-dw*.293,dw),cy/q-dw*.293
def tx(t,s,h,ps,extra="",m=70): return f'{marca(m)}<h1 style="font-size:{s}px;margin:{m*.4:.0f}px 0 {s*.2:.0f}px">{t}</h1><p style="font-size:{ps}px;font-weight:500">{h}</p>{extra}'
def p1(L,f,t):
    W,Hh,q=SZ[f]; cap=f"{C}/{L}-apps-oscuro.webp"; ch=lambda z:f'<span class="ch" style="font-size:{z}px">{t["k"]}</span>'
    if f=="land":
        b,_=noche(W,Hh,q,880,490,455,cap,"linear-gradient(90deg,#0000 46%,#000d 64%)")
        return b+f'<div class="t" style="left:984px;top:0;bottom:90px;width:560px;justify-content:center">{tx(t["h1"],78,t["p1"],30,f"<div style=margin-top:26px>{ch(22)}</div>",62)}</div><div class="n" style="left:984px;width:560px;bottom:44px;font-size:20px">{t["n1"]}</div>'
    s=f=="story"; dw=980; b,y=noche(W,Hh,q,dw,540,1010 if s else 850,cap,"linear-gradient(180deg,#000c 0,#0009 32%,#0000 52%,#0000 66%,#000b 88%)"); yb=y+dw*.6+(50 if s else 26)
    return b+f'<div class="t" style="left:64px;right:64px;top:{170 if s else 64}px">{tx(t["h1"],104 if s else 96,t["p1"],38 if s else 36)}</div><div class="t" style="left:64px;right:64px;top:{yb:.0f}px;gap:{20 if s else 14}px">{ch(28 if s else 25)}<p style="font-size:{30 if s else 27}px;color:#ffffffd9">{t["n1"]}</p></div>'
def p2(L,f,t):
    G=["apps-claro","video-tarde","mapa-musica","inicio-oscuro"]
    def grid(x,y,w,gx,gy,fs):
        return "".join(dev(f"{C}/{L}-{c}.webp",x+(i%2)*(w+gx),y+(i//2)*(w*.592+gy),w)+f'<div class="cp" style="position:absolute;left:{x+(i%2)*(w+gx)+8:.0f}px;top:{y+(i//2)*(w*.592+gy)+w*.592+12:.0f}px;font-size:{fs}px;font-weight:700">{t["c"][i]}</div>' for i,c in enumerate(G))
    red='<div style="position:absolute;inset:0;background:#E92B0C"></div>'
    if f=="land": return red+f'<div class="t" style="left:70px;top:0;bottom:0;width:490px;justify-content:center">{tx(t["h2"],72,t["p2"],29,"",58)}</div>'+grid(606,96,452,26,84,25)
    s=f=="story"; return red+f'<div class="t" style="left:64px;right:64px;top:{170 if s else 64}px">{tx(t["h2"],100 if s else 90,t["p2"],36 if s else 33)}</div>'+grid(64,830 if s else 604,464,24,92 if s else 80,30 if s else 28)
def p3(L,f,t):
    W,Hh,q=SZ[f]; w,h=ESC[L]; im=f'url({H}/_esc-{L}.jpg)'
    bt=lambda z:f'<div style="display:flex;align-items:center;gap:24px;margin-top:{z*.36:.0f}px">{play(L,z)}</div>'
    if f=="land":
        k=.80; return (f'<div style="position:absolute;left:0;top:0;width:1600px;height:900px;background:{im} -30px -{h*k*.265:.0f}px/{w*k:.0f}px auto"></div><div style="position:absolute;inset:0;background:linear-gradient(90deg,#0000 48%,#000d 63%)"></div>'
          f'<div class="t" style="left:984px;top:0;bottom:80px;width:560px;justify-content:center">{tx(t["h3"],72,t["p3"],29,bt(84),62).replace(H,H)}</div><div class="n" style="left:984px;width:560px;bottom:52px;font-size:19px">{t["n3"]}</div><div class="lg" style="left:984px;bottom:24px;font-size:14px">{t["g"]}</div>')
    s=f=="story"; k=1.0 if s else .95; y0=770 if s else 600     # y0 = borde de arriba de la pantalla del carro
    return (f'<div style="position:absolute;inset:0;background:#05070d"></div><div style="position:absolute;left:0;right:0;top:{y0-260}px;bottom:0;background:{im} {min(0,540-XC[L]*k):.0f}px {260-YC[L]*k:.0f}px/{w*k:.0f}px auto no-repeat"></div><div style="position:absolute;inset:0;background:linear-gradient(180deg,#05070d 0,#05070d {y0-260}px,#05070d99 {y0-110}px,#0000 {y0}px,#0000 {Hh-(560 if s else 260)}px,#000b {Hh-(330 if s else 60)}px)"></div>'
      f'<div class="t" style="left:64px;right:64px;top:{170 if s else 56}px">{tx(t["h3"],94 if s else 86,t["p3"],36 if s else 33,bt(92 if s else 84),70 if s else 64)}</div><div class="n" style="left:64px;width:{390 if s else 380}px;bottom:{400 if s else 62}px;font-size:23px;color:#fff">{t["n3"]}</div><div class="lg" style="left:64px;width:390px;bottom:{336 if s else 22}px;font-size:12px">{t["g"]}</div>')
def p4(L,f,t):
    cap=f"{V}/{L}-h-arco-oscuro.webp"; web='<span style="background:#FE3211;border-radius:40px;padding:.5em 1.1em;font-weight:700;display:inline-flex;align-items:center">stradaos.org</span>'
    li=lambda z:f'<div class="f" style="font-size:{z}px">'+"".join(f"<div>{x}</div>" for x in t["f"])+"</div>"
    if f=="land": return (dev(cap,60,120,800)+f'<div style="position:absolute;left:62px;top:636px;font-size:34px;font-weight:700" class="cp">{t["z"]}</div><div style="position:absolute;left:62px;top:706px;display:flex;gap:20px;font-size:28px;height:80px">{play(L,80)}{web}</div>'
        f'<div class="t" style="left:920px;top:0;bottom:70px;width:620px;justify-content:center">{tx(t["h4"],70,t["p4"],28,"<div style=height:22px></div>"+li(28),58)}</div><div class="n" style="left:62px;right:62px;bottom:34px;font-size:18px">{t["n4"]}<br>{t["g"]}</div>')
    s=f=="story"; top=170 if s else 58
    return (f'<div class="t" style="left:64px;right:64px;top:{top}px">{tx(t["h4"],94 if s else 82,t["p4"],36 if s else 32,"",66)}</div>'+dev(cap,64,610 if s else 440,560 if not s else 952)
      +(f'<div class="t" style="left:64px;right:64px;top:1206px">{li(34)}<p style="font-size:34px;font-weight:700;margin-top:4px">{t["z"]}</p></div><div class="n" style="left:64px;right:64px;bottom:322px;font-size:20px">{t["n4"]}</div>' if s else
        f'<div class="t" style="left:656px;right:64px;top:440px">{li(29)}</div><div class="t" style="left:64px;right:64px;top:880px"><b style="font-size:44px;font-weight:900;letter-spacing:-.02em;line-height:1.1">{t["z"]}</b><div style="display:flex;gap:24px;font-size:36px;height:100px;margin-top:34px">{play(L,100)}{web}</div></div><div class="n" style="left:64px;right:64px;bottom:40px;font-size:22px">{t["n4"]}<br>{t["g"]}</div>'))
def p5(L,f,t):
    W,Hh,_=SZ[f]; l=f=="land"; s=f=="story"; cap=f"{C}/{L}-mapa-musica-tarde.webp"
    b='<div style="position:absolute;inset:0;background:#FE3211"></div>'+CURVA(W,Hh*(.8 if l else .56))
    h=f'<h1 style="font-size:{170 if l else 172 if L=="en" else 184}px;margin:22px 0 20px;letter-spacing:-.045em;line-height:.92">{t["h5"]}</h1><p style="font-size:{31 if l else 42}px;font-weight:700;max-width:{520 if l else 940}px">{t["p5"]}</p>'
    if l: return b+f'<div class="t" style="left:70px;top:64px;right:70px">{marca(62)}{h}</div>'+dev(cap,720,372,800)
    return b+f'<div class="t" style="left:64px;right:64px;top:{180 if s else 66}px">{marca(74)}{h}</div>'+dev(cap,70,(840 if s else 650),940)
J=[("facebook-es","es","port"),("facebook-en","en","port"),("reddit-es","es","land"),("en","en","land"),("tiktok-es","es","story")]
ESC={};XC={};YC={};Y0={}
if __name__=="__main__":
    fl=sys.argv[1] if len(sys.argv)>1 else ""
    with sync_playwright() as p:
        b=p.chromium.launch(executable_path="/usr/bin/google-chrome")
        for L in ("es","en"):       # la escena de Link (mano, celular y pantalla) sale de la ficha de Google Play
            e,c=lk.escena(L,0); Y0[L]=float(re.search(r'class="car" style="left:[\d.-]+px;top:([\d.]+)px',e).group(1)); bw,bh=lk.cv2.imread(lk.H+"/_mano.jpg").shape[1::-1]; pg=b.new_page(viewport={"width":bw,"height":bh}); open(lk.H+"/_p.html","w",encoding="utf8").write(f"<meta charset=utf8><style>{lk.CSS}</style>"+e)
            pg.goto(f"file://{lk.H}/_p.html"); pg.wait_for_timeout(400); pg.screenshot(path=f"{H}/_esc-{L}.jpg",type="jpeg",quality=95); pg.close(); ESC[L]=(bw,bh); XC[L]=c; YC[L]=Y0[L]; print("escena",L,bw,bh,round(c))
        for x in ("_p.html","_mano.jpg","_tel-es.png","_tel-en.png"): os.path.exists(f"{lk.H}/{x}") and os.remove(f"{lk.H}/{x}")
        for k,L,f in J:
            for i,fn in enumerate((p1,p2,p3,p4,p5),1):
                nm=f"{k}-{(1,2,4,5,6)[i-1]}"   # la 3 (prueba gratis, 2.61) la hace prueba.py
                if fl not in nm: continue
                W,Hh,q=SZ[f]; pg=b.new_page(viewport={"width":W,"height":Hh},device_scale_factor=q)
                open(H+"/_p.html","w",encoding="utf8").write(f"<meta charset=utf8><style>{CSS}</style>"+fn(L,f,T[L])); pg.goto(f"file://{H}/_p.html"); pg.evaluate("document.fonts.ready"); pg.wait_for_timeout(300)
                bad=pg.evaluate("""()=>{const r=x=>x.getBoundingClientRect(),o=[],t=[...document.querySelectorAll('.t>*,.lg,.n,.cp')];t.concat([...document.querySelectorAll('.d')]).forEach(x=>{const a=r(x);if(a.width&&(a.left<20||a.right>innerWidth-20||a.top<20||a.bottom>innerHeight-14))o.push('fuera '+x.innerText.slice(0,40))});[...document.querySelectorAll('.d')].forEach(x=>t.forEach(y=>{const a=r(x),c=r(y);if(c.width&&a.left<c.right&&c.left<a.right&&a.top<c.bottom&&c.top<a.bottom)o.push('choca '+y.innerText.slice(0,40))}));t.forEach((x,i)=>t.slice(i+1).forEach(y=>{const a=r(x),c=r(y);if(a.width&&c.width&&a.left<c.right-1&&c.left<a.right-1&&a.top<c.bottom-1&&c.top<a.bottom-1)o.push('texto '+x.innerText.slice(0,20)+'|'+y.innerText.slice(0,20))}));document.querySelectorAll('img').forEach(i=>i.naturalWidth||o.push('falta '+i.src));return o}""")
                pg.screenshot(path=H+"/_o.png"); pg.close(); cv2.imwrite(f"{O}/{nm}.jpg",cv2.imread(H+"/_o.png"),[1,93]); print(nm,bad)
        b.close()
    for x in ("_bg.jpg","_p.html","_o.png","_esc-es.jpg","_esc-en.jpg"): os.path.exists(f"{H}/{x}") and os.remove(f"{H}/{x}")
