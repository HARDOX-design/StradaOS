import numpy as np,soundfile as sf,json
sr=48000;D=json.load(open('tts/d.json'));ST=json.load(open('starts.json'));T=29.09;n=int(T*sr);t=np.arange(n)/sr
rng=np.random.default_rng(4);bpm=104;b=60/bpm;mx=np.zeros((n,2))
def lp(x,a):
    y=np.empty_like(x);s=0
    from scipy.signal import lfilter
    return lfilter([a],[1,a-1],x)
def add(x,at,g,pan=0):
    i=int(at*sr);j=min(n,i+len(x))
    if i<n: mx[i:j,0]+=x[:j-i]*g*(1-pan)*.7;mx[i:j,1]+=x[:j-i]*g*(1+pan)*.7
f=lambda m:440*2**((m-69)/12)
CH=[[45,57,60,64,67],[41,57,60,64,65],[48,55,60,64,67],[43,55,59,62,67]]
bar=4*b
for k in range(int(T/bar)+1):
    c=CH[k%4];L=int(bar*1.08*sr);tt=np.arange(L)/sr;env=np.minimum(1,tt/.5)*np.minimum(1,(bar*1.08-tt)/.35)
    for i,m in enumerate(c[1:]):
        x=sum(((tt*f(m)*(1+d))%1-.5) for d in (-.003,0,.0035));add(lp(x,.07)*env,k*bar,.10,(-.6,.6,-.3,.3)[i])
    if k>0:
        for q in range(8):
            L2=int(b*.5*sr);t2=np.arange(L2)/sr;x=np.sin(2*np.pi*f(c[0]-(0 if c[0]<46 else 12))*t2)*np.exp(-t2*5);add(x,k*bar+q*b/2,.30)
        for q,m in enumerate([72,76,79,76,84,79,76,72]):
            t2=np.arange(int(.5*sr))/sr;mm=min([y+12*o for y in c[1:] for o in (1,2)],key=lambda z:abs(z-m));x=np.sin(2*np.pi*f(mm)*t2+1.2*np.sin(4*np.pi*f(mm)*t2)*np.exp(-t2*14))*np.exp(-t2*9);add(x,k*bar+q*b/2,.075,.5*(-1)**q)
        for q in range(4):
            t2=np.arange(int(.3*sr))/sr;x=np.sin(2*np.pi*(48*t2+22*(1-np.exp(-t2*28))/7))*np.exp(-t2*11);add(x,k*bar+q*b,.55)
            h=rng.standard_normal(int(.05*sr))*np.exp(-np.arange(int(.05*sr))/sr*90);h=np.diff(h,prepend=0);add(h,k*bar+q*b+b/2,.10,.2)
        for q in (1,3):
            h=rng.standard_normal(int(.18*sr))*np.exp(-np.arange(int(.18*sr))/sr*24);add(np.diff(lp(h,.5),prepend=0),k*bar+q*b,.17,-.1)
# paso de aire en cada cambio de escena
for k in 'bcdefg':
    L=int(.55*sr);x=rng.standard_normal(L)*np.sin(np.linspace(0,np.pi,L))**2;add(lp(x,.12),ST[k]-.42,.42)
from scipy.signal import resample_poly
v=np.zeros(n)
for k in 'abcdefg':
    a,s0=sf.read(f'tts/{k}.wav');a=resample_poly(a,sr,s0);i=int(ST[k]*sr);v[i:i+len(a)]+=a[:max(0,n-i)]
env=np.convolve(np.abs(v),np.ones(4800)/4800,'same');duck=1-.55*np.clip(env/.03,0,1);duck=np.convolve(duck,np.ones(7200)/7200,'same')
mx/=np.abs(mx).max();mx*=np.minimum(1,t/.4)[:,None]*np.clip((T-t)/1.2,0,1)[:,None]
o=mx*.42*duck[:,None]+(v/np.abs(v).max()*.86)[:,None];o/=max(1,np.abs(o).max()/.97);sf.write('audio.wav',o,sr)
