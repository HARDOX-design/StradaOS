import sys,json,numpy as np,soundfile as sf
from kokoro_onnx import Kokoro
k=Kokoro('/home/claude/prom/tts/kokoro-v1.0.int8.onnx','/home/claude/prom/tts/voices-v1.0.bin')
L=[("a","Still stuck with this menu on your car screen?"),
("b","Meet Strada O S. A new home screen for Android head units and tablets."),
("c","With the Halo theme, you keep two apps open, side by side. Navigation here, music there."),
("d","The background follows the time of day."),
("e","Like a bigger map? Cristal puts it full screen, under glass panels."),
("f","Strada O S is free and open source. Halo and Cristal are optional paid themes."),
("g","Search for Strada O S on Google Play.")]
D={}
for n,t in L:
    a,sr=k.create(t,voice='am_michael',speed=1.12,lang='en-us')
    i=np.where(np.abs(a)>.01)[0]; a=a[max(0,i[0]-600):i[-1]+1800]
    sf.write(f'/home/claude/prom/tts/{n}.wav',a,sr); D[n]=round(len(a)/sr,2)
print(D,sum(D.values()))
json.dump(D,open('/home/claude/prom/tts/d.json','w'))
