# portada.py 01 : usa "portada" del json {"clip","t","lineas":[..],"zoom","c":[x,y]} y saca un JPG de 1080x1920 (el título cae dentro del recorte 3:4 del perfil)
import sys,json,os,subprocess
from playwright.sync_api import sync_playwright
AQUI=os.path.dirname(os.path.abspath(__file__));RAIZ=os.path.abspath(AQUI+'/../../..');TRAB=os.environ.get('TRABAJO','/home/claude/tk/v')
V=os.environ.get('CLIPS',"/mnt/user-data/uploads/StradaOS - Promo Video/Biblioteca de vídeos para TikTok (inglés)/Vídeos reales - Picanto").rstrip('/')+'/'
TM=[l for l in open(AQUI+'/hacer.py') if l.startswith('TM=')][0].split('"')[1]
for n in sys.argv[1:]:
    P=json.load(open(f'{AQUI}/{n}.json'));p=P['portada'];z=p.get('zoom',1);x,y=p.get('c',[.5,.5]);f=f'{TRAB}/_p{n}.png'
    subprocess.run(['ffmpeg','-y','-loglevel','error','-ss',str(p['t']),'-i',V+p['clip']+'.mp4','-frames:v','1','-vf',f"{TM},scale={int(1080*z/2)*2}:{int(1920*z/2)*2}:flags=lanczos,crop=1080:1920:(iw-1080)*{x}:(ih-1920)*{y},unsharp=5:5:0.6",f],check=True)
    L=''.join(f'<div><span style="font-size:{p.get("tam",128)}px">{l}</span></div>' for l in p['lineas'])
    T=''.join(f'<i style="left:{r[0]}px;top:{r[1]}px;width:{r[2]}px;height:{r[3]}px"></i>' for r in p.get('tapar',[]))
    h=f'''<meta charset=utf8><style>*{{margin:0}}body{{width:1080px;height:1920px;overflow:hidden;font-family:"Inter Display",Inter;font-weight:900;background:url(file://{f})}}i{{position:absolute;backdrop-filter:blur(14px)}}
#s{{position:absolute;inset:0;background:linear-gradient(#0009,#0000 45%,#0000 70%,#000a)}}#t{{position:absolute;top:{p.get('y',300)}px;width:100%;text-align:center;line-height:1.06;letter-spacing:-.035em}}#t span{{display:inline-block;white-space:nowrap;background:#FFE600;color:#101010;padding:6px 30px 14px;margin-bottom:-4px}}
#m{{position:absolute;left:0;right:0;top:1500px;display:flex;justify-content:center;align-items:center;gap:22px;color:#fff;font-size:62px;letter-spacing:-.03em;text-shadow:0 3px 14px #000}}#m img{{width:92px;border-radius:22px}}</style>{T}<div id=s></div><div id=t>{L}</div>'''+(f'<div id=m><img src="file://{RAIZ}/site/img/logo-512.png">StradaOS</div>' if p.get('marca',True) else '')
    open(f'{TRAB}/_p{n}.html','w').write(h)
    with sync_playwright() as q:
        b=q.chromium.launch(executable_path='/usr/bin/google-chrome');g=b.new_page(viewport={'width':1080,'height':1920});g.goto(f'file://{TRAB}/_p{n}.html');g.wait_for_timeout(400);o=f"{TRAB}/{P['salida']}-portada.jpg";g.screenshot(path=o,type='jpeg',quality=93);b.close();print(o)
