import json,sys,subprocess,re,time
from playwright.sync_api import sync_playwright
D=json.load(open('tts/d.json')); T={'a':"Still stuck with this menu on your car screen?",'b':"Meet Strada O S. A new home screen for Android head units and tablets.",'c':"With the Halo theme, you keep two apps open, side by side. Navigation here, music there.",'d':"The background follows the time of day.",'e':"Like a bigger map? Cristal puts it full screen, under glass panels.",'f':"Strada O S is free and open source. Halo and Cristal are optional paid themes.",'g':"Search for Strada O S on Google Play."}
R='/home/claude/smain/docs'
import glob
logo=[x for x in glob.glob('/home/claude/smain/**/logo-512.png',recursive=True)][0]
h=open('pieza.html').read().replace('DUR',json.dumps(D),1).replace('TXT',json.dumps(T),1).replace('LOGO','file://'+logo).replace('PLAY',f'file://{R}/readme/google-play-en.svg').replace("Works on head units and tablets, with or without internet.","The map also works offline.")
open('_p.html','w').write(h)
with sync_playwright() as p:
    b=p.chromium.launch(executable_path='/usr/bin/google-chrome'); pg=b.new_page(viewport={'width':1080,'height':1920}); er=[]; pg.on('pageerror',lambda e:er.append(str(e)))
    pg.goto('file:///home/claude/prom/_p.html'); pg.evaluate("document.fonts.ready"); pg.wait_for_timeout(1500)
    tot=pg.evaluate('TOTAL'); S=pg.evaluate('S'); json.dump({k:v[0] for k,v in S.items()},open('starts.json','w')); print('total',tot,er)
    if sys.argv[1]=='mira':
        ts=[float(x) for x in sys.argv[2].split(',')]
        for i,t in enumerate(ts): pg.evaluate(f'seek({t})'); pg.screenshot(path=f'_f{i:02d}.jpg',type='jpeg',quality=85)
        from PIL import Image
        W=360;ims=[Image.open(f'_f{i:02d}.jpg').resize((W,640)) for i in range(len(ts))];n=5;S_=Image.new('RGB',(W*n+10*(n-1),650*((len(ims)+n-1)//n)),'#777')
        for i,m in enumerate(ims): S_.paste(m,((i%n)*(W+10),(i//n)*650))
        S_.save('mira.jpg',quality=88)
    else:
        N=int(tot*30); f=subprocess.Popen(['ffmpeg','-y','-loglevel','error','-f','image2pipe','-framerate','30','-c:v','mjpeg','-i','-','-c:v','libx264','-crf','18','-preset','veryfast','-pix_fmt','yuv420p','v_tmp.mp4'],stdin=subprocess.PIPE); a=time.time()
        for i in range(N): pg.evaluate(f'seek({i/30})'); f.stdin.write(pg.screenshot(type='jpeg',quality=92))
        f.stdin.close(); print('ffmpeg',f.wait(),N,round(time.time()-a))
        import os; os.rename('v_tmp.mp4','v.mp4')
    print(er); b.close()
