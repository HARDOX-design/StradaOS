"""Imagen «prueba los temas de pago gratis» (2.61), para sumar al anuncio de fin de año entre la 2 y la 3.
Uso: python3 docs/promo/2.57/fuente/prueba.py   → ../<red>-prueba.jpg   (capturas reales de site/img y cap/)"""
import os, sys, cv2
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
import gen as G
from playwright.sync_api import sync_playwright
H,R,O,SZ=G.H,G.R,G.O,G.SZ
T={"es":dict(h="Prueba los temas de pago antes de decidir",p="Sin tarjeta y sin internet. Una vez por tema.",m="minutos",f="gratis con<br>cada tema",r="Ajustes → Personalización → Temas premium",v="Desde la versión 2.61"),
   "en":dict(h="Try the paid themes before you decide",p="No card, no internet needed. Once per theme.",m="minutes",f="free with<br>each theme",r="Settings → Personalization → Premium themes",v="From version 2.61")}
S=[("Cristal","cristal-oscuro"),("Mirage Glass","mirage-oscuro"),("Sport Cockpit","cockpit-oscuro"),("Faro","faro-claro"),("Carbono","carbono-oscuro"),("Premium Cards","cards-claro")]
CSS=G.CSS+"body{background:#fff;color:#0b0b0d}.d{box-shadow:0 0 0 1.5px #2b2d31,0 16px 34px #0004}.s .d{padding:6px;border-radius:15px}.s .d img{border-radius:10px}.m img{box-shadow:none!important}"
def grid(L,x,y,w,gx,gy,fs,t):
    cap=lambda X,Y,n:f'<div class="cp" style="position:absolute;left:{X+4:.0f}px;top:{Y+8:.0f}px;font-size:{fs}px;font-weight:700">{n}</div>'
    W=2*w+gx; h=W*.592; o=G.dev(f"{H}/cap/{L}-mapa-musica-tarde.webp",x,y,W)+cap(x,y+h,"Halo")
    X=x+2*(w+gx); o+=f'<div class="b" style="position:absolute;left:{X:.0f}px;top:{y}px;width:{w}px;height:{h:.0f}px;background:#E92B0C;color:#fff;border-radius:24px;padding:{w*.09:.0f}px;display:flex;flex-direction:column;justify-content:space-between"><div><div style="font-weight:900;font-size:{w*.66:.0f}px;line-height:.8;letter-spacing:-.06em;margin:{w*.03:.0f}px 0 0 -{w*.03:.0f}px">20</div><div style="font-weight:900;font-size:{w*.185:.0f}px;letter-spacing:-.03em;margin-top:{w*.05:.0f}px">{t["m"]}</div></div><div style="font-weight:700;font-size:{w*.105:.0f}px;line-height:1.2">{t["f"]}</div></div><div class="s">'
    y+=h+gy
    for i,(n,c) in enumerate(S):
        a=x+(i%3)*(w+gx); b=y+(i//3)*(w*.592+gy); o+=G.dev(f"{R}/site/img/tema-{c}-{L}.webp",a,b,w)+cap(a,b+w*.592,n)
    return o+"</div>"
def pieza(L,f,t):
    tx=lambda s,ps,m:f'{G.marca(m)}<h1 style="font-size:{s}px;margin:{m*.4:.0f}px 0 {s*.2:.0f}px">{t["h"]}</h1><p style="font-size:{ps}px;font-weight:500">{t["p"]}</p>'
    if f=="land":
        return f'<div class="t" style="left:70px;top:0;bottom:0;width:500px;justify-content:center">{tx(70,29,58)}<p style="font-size:23px;margin-top:34px;color:#4a4d54">{t["r"]}<br>{t["v"]}</p></div>'+grid(L,640,46,286,18,42,22,t)
    s=f=="story"; g=(620,304,20,74,30) if s else (424,304,20,46,25)
    return f'<div class="t" style="left:64px;right:64px;top:{170 if s else 52}px">{tx(98 if s else 84,37 if s else 33,70 if s else 62)}</div>'+grid(L,64,*g,t)+f'<div class="n" style="left:64px;right:64px;{"top:1556px" if s else "bottom:22px"};font-size:{27 if s else 21}px;color:#4a4d54">{t["r"]} · {t["v"]}</div>'
if __name__=="__main__":
    with sync_playwright() as p:
        b=p.chromium.launch(executable_path=os.environ.get("CHROME","/usr/bin/google-chrome"))
        for k,L,f in G.J:
            W,Hh,q=SZ[f]; pg=b.new_page(viewport={"width":W,"height":Hh},device_scale_factor=q)
            open(H+"/_p.html","w",encoding="utf8").write(f"<meta charset=utf8><style>{CSS}</style>"+pieza(L,f,T[L])); pg.goto(f"file://{H}/_p.html"); pg.evaluate("document.fonts.ready"); pg.wait_for_timeout(300)
            bad=pg.evaluate("""()=>{const r=x=>x.getBoundingClientRect(),o=[],t=[...document.querySelectorAll('.t>*,.n,.cp,.b,.d')];t.forEach((x,i)=>{const a=r(x);if(a.left<20||a.right>innerWidth-20||a.top<20||a.bottom>innerHeight-14)o.push('fuera '+x.innerText+a.bottom);if(x.scrollWidth>x.clientWidth+1&&x.className!='d')o.push('desborda '+x.innerText);t.slice(i+1).forEach(y=>{const c=r(y);if(a.left<c.right-1&&c.left<a.right-1&&a.top<c.bottom-1&&c.top<a.bottom-1)o.push('choca '+x.innerText+'|'+y.innerText)})});document.querySelectorAll('img').forEach(i=>i.naturalWidth||o.push('falta '+i.src));return o}""")
            pg.screenshot(path=H+"/_o.png"); pg.close(); cv2.imwrite(f"{O}/{k}-prueba.jpg",cv2.imread(H+"/_o.png"),[1,93]); print(k,bad)
        b.close()
    for x in ("_p.html","_o.png"): os.path.exists(f"{H}/{x}") and os.remove(f"{H}/{x}")
