import sys
from PIL import Image, ImageDraw, ImageFont, ImageOps
S='/home/claude/rev/src/'; O='/home/claude/rev/'
F='/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
# Carbono: barra de apps a la derecha
c=Image.open(S+'carbono.png').convert('RGB'); W,H=c.size
n=c.copy()
# fondo: columna pura del borde izquierdo (sin la píldora) estirada a lo ancho
bgcol=c.crop((4,0,8,H)).resize((W,H))
n.paste(bgcol.crop((0,75,W,H)),(0,75))
n.paste(c.crop((120,75,1526,H)),(12,75))      # vehículo + mapa corridos a la izquierda
n.paste(bgcol.crop((0,75,W-1418,H)),(1418,75))
pill=c.crop((14,158,116,800))
n.paste(pill,(W-14-102,158))
# barra de arriba igual
n.paste(c.crop((0,0,W,75)),(0,0))
n.save(O+'carbono-barra-derecha.png')
# Cards: reproductor a la derecha
d=Image.open(S+'cards.png').convert('RGB')
m=d.copy()
player=d.crop((14,78,466,786)); right=d.crop((1069,78,1522,786))
m.paste(right,(14,78))
pl=player.copy()
# la flechita de esconder apunta hacia el borde (ahora el derecho)
arrow=pl.crop((384,16,436,68)); pl.paste(ImageOps.mirror(arrow),(16,16))
pl.paste(player.crop((16,16,68,68)),(384,16))
m.paste(pl,(1070,78))
m.save(O+'cards-reproductor-derecha.png')
def pair(a,b,ta,tb,out):
    A=Image.open(a).convert('RGB'); B=Image.open(b).convert('RGB')
    w=760; h=int(A.size[1]*w/A.size[0])
    A=A.resize((w,h),Image.LANCZOS); B=B.resize((w,h),Image.LANCZOS)
    img=Image.new('RGB',(2*w+60,h+80),(21,23,28))
    dr=ImageDraw.Draw(img); f=ImageFont.truetype(F,26)
    img.paste(A,(20,60)); img.paste(B,(w+40,60))
    dr.text((20,16),ta,font=f,fill=(197,200,206)); dr.text((w+40,16),tb,font=f,fill=(254,50,17))
    img.save(out)
pair(S+'carbono.png',O+'carbono-barra-derecha.png','Carbono hoy: barra solo a la izquierda','Propuesta: barra a la derecha (RHD)',O+'img-carbono.png')
pair(S+'cards.png',O+'cards-reproductor-derecha.png','Premium Cards hoy: reproductor a la izquierda','Propuesta: reproductor a la derecha',O+'img-cards.png')
