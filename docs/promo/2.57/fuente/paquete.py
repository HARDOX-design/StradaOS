"""Arma el .zip del anuncio: una carpeta por red con sus imágenes en orden y sus textos. Uso: python3 docs/promo/2.57/fuente/paquete.py salida.zip"""
import os,sys,zipfile
H=os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0,H); from textos import X
O=os.path.dirname(H); T="StradaOS Anuncio Halo 2027"
AVISO="Publica cuando Google Play ya muestre la 2.61: los textos anuncian la prueba gratis, que empieza en esa versión."
N={"facebook":"Facebook en español","facebook-en":"Facebook en inglés","reddit-en":"Reddit en inglés","reddit-es":"Reddit en español","x":"X","tiktok":"TikTok","solo-prueba":"Otro día - solo la prueba gratis"}
SP=[("facebook-es-3","Facebook en español"),("facebook-en-3","Facebook en inglés"),("en-3","Reddit en inglés"),("tiktok-es-3","TikTok")]
with zipfile.ZipFile(sys.argv[1],"w",zipfile.ZIP_DEFLATED) as z:
    for i,(k,n,im,nota,ts) in enumerate(X,1):
        d=f"{T}/{i} {N[k]}"
        for j in range(1,7) if im else (): z.write(f"{O}/{im}-{j}.jpg",f"{d}/imagen {j}.jpg")
        if k=="solo-prueba":
            for f,t in SP: z.write(f"{O}/{f}.jpg",f"{d}/{t}.jpg")
        L="="*46; t=f"{n}\n{nota}\n{AVISO}\n"+"".join(f"\n{L}\n{a.upper()}\n{L}\n\n{b}\n" for a,b in ts)
        z.writestr(f"{d}/Textos para copiar.txt",("\ufeff"+t.replace("\n","\r\n")).encode("utf-8"))
