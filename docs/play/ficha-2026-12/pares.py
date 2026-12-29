from gen import *
T={"es":["Una nueva vida para la pantalla de tu carro","Dos apps a la vez en tu inicio","Música, mapa y clima de un vistazo","Claro de día, oscuro de noche","También en pantallas verticales","Los datos del motor, en vivo","Elige el tema que va contigo","Te recuerda cada mantenimiento"],
   "en":["A new life for your car screen","Two apps at once on your home screen","Music, maps and weather at a glance","Light by day, dark by night","Made for vertical screens too","Live data from your engine","Pick the theme that fits you","Remembers every service for you"],
   "pt":["Vida nova para a tela do seu carro","Dois apps ao mesmo tempo na tela inicial","Música, mapa e clima num relance","Claro de dia, escuro de noite","Também em telas verticais","Dados do motor ao vivo","Escolha o tema que combina com você","Lembra você de cada manutenção"],
   "it":["Una nuova vita per lo schermo della tua auto","Due app insieme nella schermata iniziale","Musica, mappa e meteo a colpo d’occhio","Chiaro di giorno, scuro di notte","Anche su schermi verticali","I dati del motore in tempo reale","Scegli il tema che fa per te","Ti ricorda ogni manutenzione"]}
S={"es":["Con un escáner OBD-II","Algunos temas se compran aparte"],"en":["With an OBD-II scanner","Some themes are sold separately"],
   "pt":["Com um scanner OBD-II","Alguns temas são vendidos à parte"],"it":["Con uno scanner OBD-II","Alcuni temi si acquistano a parte"]}
# Las dos primeras enseñan temas de pago (Cristal y Halo): se dice ahí mismo
P={"es":["Te guía con voz, también sin internet.<br>Tema Cristal, se compra aparte.","Tema Halo, se compra aparte.<br>Android 9 o más, en pantallas compatibles."],
   "en":["Voice guidance, even offline.<br>Cristal theme, sold separately.","Halo theme, sold separately.<br>Android 9 or newer, on supported screens."],
   "pt":["Guia por voz, mesmo sem internet.<br>Tema Cristal, vendido à parte.","Tema Halo, vendido à parte.<br>Android 9 ou superior, em telas compatíveis."],
   "it":["Guida vocale, anche senza internet.<br>Tema Cristal, si acquista a parte.","Tema Halo, si acquista a parte.<br>Android 9 o successivo, su schermi compatibili."]}
def sub(t,card,top,color): return f'<p style="position:absolute;left:{79+card*W}px;top:{top}px;color:{color};font-size:42px;line-height:1.28;font-weight:500">{t}</p>'
def h1s(t,u,card,top,color): return (f'<div style="position:absolute;left:{75+card*W}px;top:{top}px;width:950px"><h1 style="position:static;color:{color}">{t}</h1>'
    f'<p style="margin:26px 4px 0;color:{color};font-size:42px;line-height:1.28;font-weight:500">{u}</p></div>')
def bg(name,shade): return f'<div class="bg" style="background:url(bg/_{name}.jpg)"></div><div class="sh" style="background:{shade}"></div>'
def enmarcada(img,r,ratio):
    # pantalla montada en el tablero: cubre por completo el hueco verde de la foto
    x,y,w,h=r; cx,cy=x+w/2,y+h/2; w2=max(w,h*ratio)*1.055; h2=w2/ratio
    return dev(img,cx-w2/2,cy-h2/2,w2,b=15,r=24,cls="in")
HR=2048/1200; VR=1200/2048
def build(L):
    t,s=T[L],S[L]; out=[]
    r=pano("noche",895,540,1110)
    out.append(bg("noche","linear-gradient(#000c 0,#0009 420px,#0000 760px)")
      +h1s(t[0],P[L][0],0,120,"#fff")+h1s(t[1],P[L][1],1,120,"#fff")
      +enmarcada(f"{L}-h-nav-cristal",r,HR)+dev(f"{L}-h-halo-apps",W+65,r[1]+r[3]/2-950/HR/2,950))
    r=pano("dia",895,540,1110)
    w=930; h=w/HR
    out.append(bg("dia","linear-gradient(#fffd 0,#fff9 420px,#fff0 760px)")
      +h1(t[2],0,120,"#0b0b0d")+h1(t[3],1,120,"#0b0b0d")
      +enmarcada(f"{L}-h-cristal-claro",r,HR)
      +dev(f"{L}-h-mirage-claro",W+75,500,w)+dev(f"{L}-h-mirage-oscuro",W+75,500+h+66,w))
    r=pano("tarde",700,540,1170)
    out.append(bg("tarde","linear-gradient(#0009 0,#0005 420px,#0000 800px)")
      +h1(t[4],0,120,"#fff")+h1(t[5],1,120,"#fff")+sub(s[0],1,345,"#fff")
      +enmarcada(f"{L}-v-cristal-oscuro",r,VR)+dev(f"{L}-h-obdp",W+65,1130-475/(1536/900),950))
    road=('<svg style="position:absolute;inset:0" width="2160" height="1920" viewBox="0 0 2160 1920" fill="none">'
      '<path d="M-300 1960C100 1900 330 1560 700 1300S1180 1010 1420 1240 1800 1720 2500 1560" stroke="#0a0a0b" stroke-width="560"/>'
      '<path d="M-300 1960C100 1900 330 1560 700 1300S1180 1010 1420 1240 1800 1720 2500 1560" stroke="#fff" stroke-width="16" stroke-dasharray="150 110"/></svg>')
    vw=455; vh=vw/VR; hw=950; hh=hw/HR
    out.append('<div class="bg" style="background:#FE3211"></div>'+road
      +h1(t[6],0,110,"#fff")+sub(s[1],0,335,"#fff")+h1(t[7],1,110,"#fff")
      +dev(f"{L}-h-faro-oscuro",65,430,hw)+dev(f"{L}-v-arco-claro",65,430+hh+48,vw)+dev(f"{L}-v-mirage-oscuro",65+hw-vw,430+hh+48,vw)
      +dev(f"{L}-h-faro-claro",W+65,470,hw)+dev(f"{L}-h-"+("arco-mapa-oscuro" if L=="en" else "cristal-mant"),W+65,470+hh+64,hw))
    return out

F={"es":"El inicio de tu carro, a tu manera","en":"Your car’s home screen, your way","pt":"A tela inicial do seu carro, do seu jeito","it":"La schermata iniziale della tua auto, a modo tuo"}
def feature(L):
    f=find("bg/noche") or find("bg/noche-mini"); im=cv2.imread(f)
    m=cv2.inRange(cv2.cvtColor(im,cv2.COLOR_BGR2HSV),(50,170,120),(70,255,255))
    n,_,st,_=cv2.connectedComponentsWithStats(m); k=1+int(np.argmax(st[1:,4])); x,y,w,h=st[k][:4]
    im[cv2.dilate(m,np.ones((max(3,im.shape[1]//250),)*2))>0]=(8,8,8)
    q=2*490/w; ox,oy=max(0,(x+w/2)*q-2*295),(y+h/2)*q-2*268
    cv2.imwrite(f"{HERE}/bg/_f.jpg",cv2.warpAffine(im,np.float32([[q,0,-ox],[0,q,-oy]]),(2048,1000),flags=cv2.INTER_CUBIC,borderMode=cv2.BORDER_REPLICATE),[1,95])
    cx,cy=((x+w/2)*q-ox)/2,268; dw=506
    return (f'<style>body{{width:1024px!important;height:500px!important}}</style><div class="bg" style="background:url(bg/_f.jpg) 0 0/1024px 500px"></div>'
      '<div class="sh" style="background:linear-gradient(90deg,#0000 48%,#000c 66%)"></div>'
      +dev(f"{L}-h-"+("arco-oscuro" if L in("es","en") else "nav-cristal"),cx-dw/2,cy-dw/HR/2,dw,b=8,r=14,cls="in")
      +f'<img src="logo-512.png" style="position:absolute;left:606px;top:118px;width:92px;height:92px;border-radius:21px"><b style="position:absolute;left:603px;top:222px;font-weight:900;font-size:76px;letter-spacing:-2.4px;line-height:1;color:#fff">StradaOS</b>'
      f'<p style="position:absolute;left:607px;top:312px;width:370px;font-size:31px;line-height:1.22;font-weight:500;color:#fff;text-wrap:balance">{F[L]}</p>')
