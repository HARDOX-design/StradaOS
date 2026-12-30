import sys,json,subprocess,os,re,numpy as np,soundfile as sf
from scipy.signal import resample_poly,lfilter
AQUI=os.path.dirname(os.path.abspath(__file__));RAIZ=os.path.abspath(AQUI+'/../../..')
TRAB=os.environ.get('TRABAJO','/home/claude/tk/v');TTS=os.environ.get('TTS','/home/claude/prom/tts')
V=os.environ.get('CLIPS',"/mnt/user-data/uploads/StradaOS - Promo Video/Biblioteca de vídeos para TikTok (inglés)/Vídeos reales - Picanto").rstrip('/')+'/'
TM="scale=1080:1920:flags=lanczos,zscale=t=linear:npl=203,format=gbrpf32le,tonemap=mobius:desat=0,zscale=p=bt2020:t=bt709:m=bt709:r=tv,format=yuv420p,setparams=color_primaries=bt709,format=gbrp,colorchannelmixer=rr=.95:bb=1.05,eq=saturation=1.04,format=yuv420p"
sr=48000;name=sys.argv[1];P=json.load(open(f'{AQUI}/{name}.json'));vista='vista' in sys.argv
W=TRAB+'/'+name;os.makedirs(W,exist_ok=True)
def run(a): subprocess.run(['ffmpeg','-y','-loglevel','error']+a,check=True)
# voz, frase por frase
key=json.dumps([[f['voz'] for f in P['frases']],P.get('vel',1.08)])
if not os.path.exists(W+'/voz.json') or json.load(open(W+'/voz.json'))['key']!=key:
    from kokoro_onnx import Kokoro
    k=Kokoro(TTS+'/k.onnx',TTS+'/voices-v1.0.bin');D=[]
    for i,f in enumerate(P['frases']):
        a,s0=k.create(f['voz'],voice='af_heart',speed=P.get('vel',1.08),lang='en-us');z=np.where(np.abs(a)>.012)[0];a=a[max(0,z[0]-400):z[-1]+1400]
        sf.write(f'{W}/f{i}.wav',a,s0);D.append(len(a)/s0)
    json.dump({'key':key,'d':D},open(W+'/voz.json','w'))
D=json.load(open(W+'/voz.json'))['d'];t=.12;ST=[]
for d,f in zip(D,P['frases']): ST.append(t);t+=d+f.get('pausa',.14)
FIN=t+P.get('cola',1.1)
# tomas: cada una dura hasta la siguiente
tom=P['tomas'];ini=[ (0 if i==0 else ST[c['frase']]+c.get('mas',0)*D[c['frase']]-.06) for i,c in enumerate(tom)]+[FIN]
n=[round(x*30) for x in ini];files=[]
for i,c in enumerate(tom):
    N=n[i+1]-n[i];o=f'{W}/s{i}.mp4';files.append(o);sig=json.dumps([c,N,TM if c['clip']!='fin' else P['fin']]);
    if os.path.exists(o) and os.path.exists(o+'.k') and open(o+'.k').read()==sig: continue
    if c['clip']=='fin':
        from playwright.sync_api import sync_playwright
        h=open(AQUI+'/fin.html').read().replace('/home/claude/smain',RAIZ).replace('L1',P['fin'][0]).replace('L2',P['fin'][1])
        open(W+'/_fin.html','w').write(h)
        with sync_playwright() as p:
            b=p.chromium.launch(executable_path='/usr/bin/google-chrome');g=b.new_page(viewport={'width':1080,'height':1920});g.goto('file://'+W+'/_fin.html');g.wait_for_timeout(500)
            q=subprocess.Popen(['ffmpeg','-y','-loglevel','error','-f','image2pipe','-framerate','30','-c:v','mjpeg','-i','-','-c:v','libx264','-crf','18','-preset','veryfast','-pix_fmt','yuv420p','-video_track_timescale','15360',o],stdin=subprocess.PIPE)
            for j in range(N):
                if j<40: g.evaluate(f'seek({j/30})');im=g.screenshot(type='jpeg',quality=92)
                q.stdin.write(im)
            q.stdin.close();q.wait();b.close()
    else:
        sp=c.get('vel',1);z0,z1=c.get('zoom',[1,1.06]);cx,cy=c.get('c',[.5,.45])
        vf=f"setpts=(PTS-STARTPTS)/{sp},fps=30,{TM},scale=w='2*trunc(1080*({z0}+({z1}-{z0})*min(1,n/{N}))/2)':h='2*trunc(1920*({z0}+({z1}-{z0})*min(1,n/{N}))/2)':eval=frame,crop=1080:1920:'(iw-1080)*{cx}':'(ih-1920)*{cy}',setsar=1"
        for r in c.get('tapar',[]): vf=vf.replace(',setsar=1',f",setsar=1,split[a][b];[b]crop={r[2]}:{r[3]}:{r[0]}:'{r[1]}+{r[4]}*t',boxblur=lr=12:lp=4:cr=7:cp=4[c];[a][c]overlay=x={r[0]}:y='{r[1]}+{r[4]}*t',setsar=1",1)
        run(['-ss',str(c.get('de',0)),'-i',V+c['clip']+'.mp4','-an','-vf',vf+',tpad=stop_mode=clone:stop_duration=6','-frames:v',str(N),'-c:v','libx264','-crf','17','-preset','veryfast','-pix_fmt','yuv420p','-color_trc','bt709','-colorspace','bt709','-color_primaries','bt709','-video_track_timescale','15360',o])
    open(o+'.k','w').write(sig)
open(W+'/l.txt','w').write(''.join(f"file '{f}'\n" for f in files));run(['-f','concat','-safe','0','-i',W+'/l.txt','-c','copy',W+'/c.mp4'])
# subtítulos: grupos cortos, la palabra que suena en amarillo
ts=lambda x:f"{int(x//3600)}:{int(x%3600//60):02d}:{x%60:05.2f}"
A=["[Script Info]\nPlayResX: 1080\nPlayResY: 1920\nWrapStyle: 2\nScaledBorderAndShadow: yes\n[V4+ Styles]\nFormat: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding",
"Style: S,Inter Black,92,&H00FFFFFF,&H0,&H00101010,&H90000000,0,0,0,0,100,100,-2,0,1,9,3,5,90,150,0,1","Style: G,Inter Black,86,&H00101010,&H0,&H0000E6FF,&H0,0,0,0,0,100,100,-2,0,3,20,0,8,60,60,0,1","Style: N,Inter,36,&H00FFFFFF,&H0,&H30101010,&H0,-1,0,0,0,100,100,0,0,3,12,0,5,90,150,0,1",
"[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text"]
Y=P.get('y',1330)
for i,f in enumerate(P['frases']):
    w=f.get('texto',f['voz']).split();L=[len(re.sub(r'\W','',x))+1.6+(2.2 if x[-1] in ',.?!' else 0) for x in w];s=sum(L)-(2.2 if w[-1][-1] in ',.?!' else 0);T=[ST[i]];
    for l in L: T.append(T[-1]+l/s*D[i])
    g=[];c=[]
    for j,x in enumerate(w):
        c.append(j)
        if len(c)>=3 or x[-1] in ',.?!' or sum(len(w[q]) for q in c)>=14: g.append(c);c=[]
    if c: g.append(c)
    k=1
    while k<len(g):
        if len(g[k])==1 and len(w[g[k][0]])<8 and w[g[k-1][-1]][-1] not in ',.?!':
            if len(g[k-1])<3 or sum(len(w[q]) for q in g[k-1]+g[k])<=16: g[k-1]+=g.pop(k);continue
            g[k].insert(0,g[k-1].pop())
        k+=1
    if f.get('sin'): continue
    for q,c in enumerate(g):
        end=(T[g[q+1][0]] if q+1<len(g) else min(T[-1]+.12,ST[i+1] if i+1<len(ST) else 99))-.035
        for m,j in enumerate(c):
            e=T[c[m+1]] if m+1<len(c) else end
            br=1 if sum(len(w[z]) for z in c)>13 and len(c)>1 else 0
            tx=''.join(('\\N' if br and z==c[-1] else ' ' if z!=c[0] else '')+('{\\c&H00E6FF&}' if z==j else '{\\c&HFFFFFF&}')+w[z].strip('.,').upper() for z in c)
            pop='{\\fscx82\\fscy82\\t(0,90,\\fscx104\\fscy104)\\t(90,150,\\fscx100\\fscy100)}' if m==0 else ''
            A.append(f"Dialogue: 1,{ts(T[j] if m else T[j]-.03 if T[j]>.03 else 0)},{ts(e)},S,,0,0,0,,{{\\pos(520,{Y})}}{pop}{tx}")
for g in P.get('titulos',[]): A.append(f"Dialogue: 2,{ts(g[0] if g[0]<1 else g[0])},{ts(g[1])},G,,0,0,0,,{{\\pos(540,{g[3] if len(g)>3 else 210})\\fscx70\\fscy70\\t(0,120,\\fscx104\\fscy104)\\t(120,190,\\fscx100\\fscy100)}}{g[2]}")
for g in P.get('notas',[]): A.append(f"Dialogue: 2,{ts(ST[g[0]])},{ts(ST[g[1]]+D[g[1]])},N,,0,0,0,,{{\\pos(520,{Y+190})\\fad(150,100)}}{g[2]}")
open(W+'/s.ass','w').write('\n'.join(A))
# música propia, golpes de aire y voz
T_=FIN;m=int(T_*sr);tt=np.arange(m)/sr;rng=np.random.default_rng(P.get('semilla',7));mx=np.zeros((m,2));b=60/P.get('bpm',108);lp=lambda x,a:lfilter([a],[1,a-1],x);fr=lambda q:440*2**((q-69)/12)
def add(x,at,g,p=0):
    i=int(at*sr)
    if i<0: x=x[-i:];i=0
    j=min(m,i+len(x))
    if i<m: mx[i:j,0]+=x[:j-i]*g*(1-p);mx[i:j,1]+=x[:j-i]*g*(1+p)
CH=P.get('acordes',[[45,57,60,64],[41,57,60,65],[48,55,60,64],[43,55,59,62]])
for k in range(int(T_/(4*b))+1):
    c=CH[k%len(CH)];L=int(4.2*b*sr);u=np.arange(L)/sr;e=np.minimum(1,u/.25)*np.minimum(1,(4.2*b-u)/.3)
    for i,q in enumerate(c[1:]): add(lp(sum(((u*fr(q)*(1+d))%1-.5) for d in(-.004,0,.004)),.06)*e,k*4*b,.09,(-.5,.5,0)[i])
    for q in range(8):
        u=np.arange(int(b*.45*sr))/sr;add(np.sin(2*np.pi*fr(c[0]-(12 if c[0]>45 else 0))*u)*np.exp(-u*6),k*4*b+q*b/2+(0.03 if q%2 else 0),.26)
        h=np.diff(rng.standard_normal(int(.04*sr))*np.exp(-np.arange(int(.04*sr))/sr*100),prepend=0);add(h,k*4*b+q*b/2,.07 if q%2 else .035,.25)
    for q in range(4):
        u=np.arange(int(.28*sr))/sr;add(np.sin(2*np.pi*(46*u+3.4*(1-np.exp(-u*30))))*np.exp(-u*12),k*4*b+q*b,.5)
        if q%2: add(np.diff(lp(rng.standard_normal(int(.16*sr))*np.exp(-np.arange(int(.16*sr))/sr*26),.5),prepend=0),k*4*b+q*b,.2)
for i in range(1,len(tom)):
    L=int(.42*sr);x=lp(rng.standard_normal(L)*np.sin(np.linspace(0,np.pi,L))**2,.18);add(x,ini[i]-.24,.75 if tom[i].get('golpe') else .3)
    if tom[i].get('golpe'): u=np.arange(int(.7*sr))/sr;add(np.sin(2*np.pi*(42*u+6*(1-np.exp(-u*18))))*np.exp(-u*6),ini[i],1.1)
v=np.zeros(m)
for i in range(len(D)): a,s0=sf.read(f'{W}/f{i}.wav');a=resample_poly(a,sr,s0);q=int(ST[i]*sr);v[q:q+len(a)]+=a[:m-q]
e=np.convolve(np.abs(v),np.ones(4800)/4800,'same');du=np.convolve(1-.6*np.clip(e/.03,0,1),np.ones(6000)/6000,'same')
mx/=np.abs(mx).max();mx*=np.minimum(1,tt/.05)[:,None]*np.clip((T_-tt)/.8,0,1)[:,None];o=mx*.4*du[:,None]+(v/np.abs(v).max()*.85)[:,None];o/=max(1,np.abs(o).max()/.97);sf.write(W+'/a.wav',o,sr)
out=f'{TRAB}/{P["salida"]}.mp4'
run(['-i',W+'/c.mp4','-i',W+'/a.wav','-filter_complex',f"[0:v]ass={W}/s.ass[v];[1:a]loudnorm=I=-14:TP=-1.2:LRA=9,aresample=48000[a]",'-map','[v]','-map','[a]','-c:v','libx264','-crf','19','-preset','fast','-pix_fmt','yuv420p','-c:a','aac','-b:a','192k','-movflags','+faststart','-shortest',W+'/o.mp4']);os.replace(W+'/o.mp4',out)
print(out,round(FIN,2),[round(x,2) for x in ST]);run(['-i',out,'-vf','fps=4/3,scale=216:-1,tile=9x4:padding=4','-frames:v','1',W+'/hoja.jpg'])
