import html,base64,io,re
from PIL import Image
import os,sys;sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)));from textos import X   # correr desde docs/promo/2.57
def th(k,i):
    im=Image.open(f"{k}-{i}.jpg").convert("RGB"); im.thumbnail((420,420)); b=io.BytesIO(); im.save(b,"JPEG",quality=80); return "data:image/jpeg;base64,"+base64.b64encode(b.getvalue()).decode()
def pres(t): return f"<pre>{html.escape(t)}</pre>"
nav="".join(f'<a href="#{i}">{n}</a>' for i,n,_,_,_ in X); o=[]
for i,n,k,nt,ts in X:
    im="" if not k else '<div class="im">'+"".join(f'<figure><img src="{th(k,j)}" alt="{k}-{j}"><figcaption>{j}</figcaption></figure>' for j in (1,2,"prueba",3,4,5))+"</div>"
    b="".join(f'<article><header><h3>{html.escape(a)}</h3><button type="button">Copiar</button></header>{pres(t)}</article>' for a,t in ts)
    o.append(f'<section id="{i}"><h2>{n}</h2><p class="n">{nt}</p>{im}{b}</section>')
open("/home/claude/hoja/index.html","w",encoding="utf8").write('''<!DOCTYPE html><html lang="es"><head><meta charset="utf-8"><title>Anuncio de Halo y fin de año</title>
<meta name="claude:search" content="Hoja para copiar y pegar el anuncio de fin de año de StradaOS: tema Halo, StradaOS Link en Google Play y feliz 2027, para Facebook, Reddit, X y TikTok. Cada texto tiene su botón Copiar.">
<meta name="viewport" content="width=device-width,initial-scale=1"><link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Roboto:wght@400;500;700;900&display=swap">
<style>:root{color-scheme:light dark;--bg:light-dark(#fff,#0b0b0d);--ink:light-dark(#121316,#f2f3f5);--m:light-dark(#565b64,#a7adb7);--c:light-dark(#f3f3f4,#17191f);--a:#E92B0C}
:root[data-theme=light]{color-scheme:light}:root[data-theme=dark]{color-scheme:dark}*{box-sizing:border-box;min-width:0}html{scroll-padding-top:70px;scroll-behavior:smooth}
body{margin:0;background:var(--bg);color:var(--ink);font:16px/1.5 Roboto,system-ui,sans-serif;overflow-x:clip}.w{max-width:860px;margin:auto;padding:0 18px}
.h{background:var(--a);color:#fff;padding:44px 0 36px}h1{font-weight:900;font-size:clamp(32px,6vw,50px);line-height:1.05;letter-spacing:-.03em;margin:0 0 14px;text-wrap:balance}.h p{margin:0;max-width:60ch}
nav{position:sticky;top:0;background:var(--bg);border-bottom:1px solid light-dark(#0002,#fff2);z-index:2}nav div{display:flex;gap:6px;overflow-x:auto;padding-block:8px}nav a{flex:none;color:inherit;text-decoration:none;font-weight:500;padding:10px 14px;border-radius:22px;background:var(--c)}
h2{font-weight:900;font-size:30px;letter-spacing:-.02em;margin:46px 0 6px}.n{color:var(--m);margin:0 0 18px;max-width:68ch}
.im{display:flex;gap:10px;overflow-x:auto;margin-bottom:18px}figure{margin:0;flex:none}.im img{height:170px;display:block;border-radius:10px}figcaption{font-size:14px;color:var(--m)}
article{background:var(--c);border-radius:18px;margin-bottom:16px;overflow:hidden}header{display:flex;justify-content:space-between;align-items:center;gap:12px;padding:12px 12px 0 18px}h3{font-size:16px;margin:0}
button{flex:none;font:700 16px Roboto,sans-serif;background:var(--a);color:#fff;border:0;border-radius:22px;min-height:44px;padding:0 22px;cursor:pointer}button.ok{background:#17803d}:focus-visible{outline:3px solid light-dark(#121316,#fff);outline-offset:2px}
pre{white-space:pre-wrap;overflow-wrap:anywhere;font:inherit;margin:0;padding:10px 18px 18px}footer{height:60px}</style></head><body>
<div class="h"><div class="w"><h1>Anuncio de Halo y fin de año</h1><p><b>Publica solo cuando Google Play ya muestre la 2.61:</b> los textos anuncian la prueba gratis de 20 minutos, que empieza en esa versión. Idealmente, el 30 o 31 de diciembre.</p></div></div>
<nav><div class="w">'''+nav+'</div></nav><main class="w">'+"".join(o)+'''</main><footer></footer>
<script>{document.querySelectorAll('article button').forEach(b=>b.onclick=async()=>{const p=b.closest('article').querySelector('pre');try{await navigator.clipboard.writeText(p.textContent);b.textContent='Copiado';b.className='ok';setTimeout(()=>{b.textContent='Copiar';b.className=''},1800)}catch(e){getSelection().selectAllChildren(p);b.textContent='Texto seleccionado'}})}</script></body></html>''')
