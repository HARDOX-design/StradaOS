import sys, asyncio, subprocess, time
from playwright.async_api import async_playwright
from PIL import Image
jobs=[('land','en',1600,900,1.25,'reddit-en'),('port','es',1080,1350,4/3,'facebook-es'),('story','es',1080,1920,1,'tiktok-historia-es')]
async def main():
    async with async_playwright() as p:
        b=await p.chromium.launch()
        for fmt,L,w,h,sc,name in jobs:
            pg=await b.new_page(viewport={'width':w,'height':h},device_scale_factor=sc)
            errs=[]; pg.on('pageerror',lambda e: errs.append(str(e)))
            await pg.goto(f'http://localhost:8767/testers.html?fmt={fmt}&lang={L}')
            await pg.wait_for_load_state('networkidle'); await pg.wait_for_timeout(500)
            boxes=await pg.evaluate("""()=>[...document.querySelectorAll('#c > *, .bul, .dev, h1, .cta, .stats')].map(e=>{const r=e.getBoundingClientRect();return e.className+':'+Math.round(r.top)+'-'+Math.round(r.bottom)+' x'+Math.round(r.left)+'-'+Math.round(r.right)})""")
            png=f'out/{name}.png'
            await pg.screenshot(path=png,clip={'x':0,'y':0,'width':w,'height':h})
            Image.open(png).convert('RGB').save(png.replace('.png','.jpg'),quality=92,optimize=True)
            await pg.close(); print(name, errs, boxes)
        await b.close()
asyncio.run(main())
