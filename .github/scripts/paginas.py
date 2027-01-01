#!/usr/bin/env python3
"""Arma las páginas de contenido de stradaos.org en varios idiomas.

- Cada idioma tiene su propia dirección (como SimpMusic): español en la raíz (/guia.html) y los demás con prefijo
  (/en/guia.html, /fr/guia.html, /it/…, /pt/…, /ar/…), con hreflang entre ellas.
- El cuerpo de cada página está en docs/web/<idioma>/<ruta>.html y empieza con <!--title: …--> y <!--desc: …-->.
  Si una página no existe en un idioma, no se crea; el menú de ese idioma enlaza a la versión en inglés (o español).
- Enlaces internos en los cuerpos: href="@/guia.html" (la misma página en el idioma actual o la de respaldo),
  href="@home" (portada), href="@img/…" (imágenes). <!--ad--> marca un espacio de anuncio entre secciones.
- Novedades se arma con changelogs/*.md (español e inglés). Las guías (docs/web/<idioma>/guias/*.html) tienen su
  índice /guias/ y orden fijo (GUIDES).
- También escribe sitemap.xml (con alternativas por idioma) y robots.txt.

Uso: python3 .github/scripts/paginas.py   (lo corre pages.yml antes de publicar; también se puede correr a mano).
"""
import datetime
import html
import json
import os
import re
import sys
import urllib.request

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
SITE = os.path.join(ROOT, 'site')
SRC = os.path.join(ROOT, 'docs', 'web')
BASE = 'https://stradaos.org'

LANGS = ['es', 'en', 'fr', 'it', 'pt', 'ar']
RTL = {'ar'}
NAME = {'es': 'Español', 'en': 'English', 'fr': 'Français', 'it': 'Italiano', 'pt': 'Português', 'ar': 'العربية'}
HTML_LANG = {'es': 'es', 'en': 'en', 'fr': 'fr', 'it': 'it', 'pt': 'pt-BR', 'ar': 'ar'}
OG_LOCALE = {'es': 'es_ES', 'en': 'en_US', 'fr': 'fr_FR', 'it': 'it_IT', 'pt': 'pt_BR', 'ar': 'ar_AR'}
HOME = {'es': '/', 'en': '/?lang=en', 'fr': '/?lang=fr', 'it': '/', 'pt': '/?lang=pt', 'ar': '/'}  # la portada tiene sus propios idiomas
FALLBACK = ['en', 'es']

# orden de las guías en el índice /guias/
GUIDES = ['pantallas-revisadas', 'pantalla-android-real', 'error-al-instalar-apk', 'cambiar-pantalla-de-inicio', 'tipos-de-pantalla',
          'bluetooth-por-fabricante', 'musica-bluetooth', 'sonido-y-volumen', 'escaner-obd2', 'obd2-datos-falsos', 'android-4',
          'android-auto-carplay', 'mapa-sin-conexion', 'stradaos-link', 'temas', 'mantenimientos']

UI = {
    'es': dict(home='Inicio', download='Descargar', guides='Guías', faq='Preguntas', news='Novedades', about='Acerca de',
               donate='Donar', install='Guía de instalación', privacy='Privacidad', terms='Términos de uso',
               contact='Contacto', report='Reportar un problema', c_prod='Producto', c_proj='Proyecto', c_legal='Legal',
               c_comm='Comunidad', langs='Idiomas', read='Leer la guía', updated='Actualizado',
               g_title='Guías de StradaOS', g_desc='Artículos prácticos sobre pantallas Android de carro: cómo saber qué tiene la tuya, música, OBD-II, mapas, Android Auto y más, escritos a partir del soporte real a usuarios.',
               g_lead='Artículos prácticos escritos a partir de lo que más nos consultan en GitHub, Reddit y Facebook. Cada uno explica el porqué, no solo los pasos, para que puedas resolverlo en tu propia pantalla.',
               also='Esta página también está en', free='StradaOS es gratis, de código abierto (GPL-3.0) y no se vende. Descárgalo solo desde stradaos.org, Google Play o GitHub. Hecho en Colombia 🇨🇴.',
               legal='Proyecto independiente, no afiliado a Google, Apple ni a ningún fabricante de vehículos o pantallas. Android Auto es marca de Google LLC y CarPlay, de Apple Inc. No manipules la pantalla mientras conduces.',
               more='Más guías'),
    'en': dict(home='Home', download='Download', guides='Guides', faq='FAQ', news="What's new", about='About',
               donate='Donate', install='Install guide', privacy='Privacy', terms='Terms of use',
               contact='Contact', report='Report a problem', c_prod='Product', c_proj='Project', c_legal='Legal',
               c_comm='Community', langs='Languages', read='Read the guide', updated='Updated',
               g_title='StradaOS guides', g_desc='Practical articles about Android car screens: how to tell what yours really runs, music, OBD-II, maps, Android Auto and more, written from real user support.',
               g_lead='Practical articles written from what people ask us most on GitHub, Reddit and Facebook. Each one explains the why, not just the steps, so you can solve it on your own screen.',
               also='This page is also available in', free='StradaOS is free, open source (GPL-3.0) and not for sale. Only download it from stradaos.org, Google Play or GitHub. Made in Colombia 🇨🇴.',
               legal='Independent project, not affiliated with Google, Apple or any vehicle or screen maker. Android Auto is a trademark of Google LLC and CarPlay of Apple Inc. Don\'t operate the screen while driving.',
               more='More guides'),
    'fr': dict(home='Accueil', download='Télécharger', guides='Guides', faq='FAQ', news='Nouveautés', about='À propos',
               donate='Faire un don', install="Guide d'installation", privacy='Confidentialité', terms="Conditions d'utilisation",
               contact='Contact', report='Signaler un problème', c_prod='Produit', c_proj='Projet', c_legal='Mentions légales',
               c_comm='Communauté', langs='Langues', read='Lire le guide', updated='Mis à jour',
               g_title='Guides StradaOS', g_desc="Articles pratiques sur les écrans Android de voiture : savoir ce que le vôtre exécute vraiment, musique, OBD-II, cartes, Android Auto et plus, écrits à partir du support réel aux utilisateurs.",
               g_lead="Des articles pratiques écrits à partir des questions qu'on nous pose le plus sur GitHub, Reddit et Facebook. Chacun explique le pourquoi, pas seulement les étapes, pour que vous puissiez résoudre le problème sur votre propre écran.",
               also='Cette page existe aussi en', free="StradaOS est gratuit, open source (GPL-3.0) et n'est pas à vendre. Téléchargez-le uniquement sur stradaos.org, Google Play ou GitHub. Fait en Colombie 🇨🇴.",
               legal="Projet indépendant, non affilié à Google, Apple ni à aucun fabricant de véhicules ou d'écrans. Android Auto est une marque de Google LLC et CarPlay, d'Apple Inc. Ne manipulez pas l'écran en conduisant.",
               more="Plus de guides"),
    'it': dict(home='Home', download='Scarica', guides='Guide', faq='Domande', news='Novità', about='Chi siamo',
               donate='Dona', install='Guida di installazione', privacy='Privacy', terms="Termini d'uso",
               contact='Contatti', report='Segnala un problema', c_prod='Prodotto', c_proj='Progetto', c_legal='Note legali',
               c_comm='Comunità', langs='Lingue', read='Leggi la guida', updated='Aggiornato',
               g_title='Guide di StradaOS', g_desc="Articoli pratici sugli schermi Android per auto: come capire cosa esegue davvero il tuo, musica, OBD-II, mappe, Android Auto e altro, scritti a partire dal supporto reale agli utenti.",
               g_lead="Articoli pratici scritti a partire da ciò che ci chiedono di più su GitHub, Reddit e Facebook. Ognuno spiega il perché, non solo i passaggi, così puoi risolvere il problema sul tuo schermo.",
               also='Questa pagina è disponibile anche in', free="StradaOS è gratuito, open source (GPL-3.0) e non si vende. Scaricalo solo da stradaos.org, Google Play o GitHub. Fatto in Colombia 🇨🇴.",
               legal="Progetto indipendente, non affiliato a Google, Apple né ad alcun produttore di veicoli o schermi. Android Auto è un marchio di Google LLC e CarPlay di Apple Inc. Non usare lo schermo mentre guidi.",
               more='Altre guide'),
    'pt': dict(home='Início', download='Baixar', guides='Guias', faq='Perguntas', news='Novidades', about='Sobre',
               donate='Doar', install='Guia de instalação', privacy='Privacidade', terms='Termos de uso',
               contact='Contato', report='Relatar um problema', c_prod='Produto', c_proj='Projeto', c_legal='Legal',
               c_comm='Comunidade', langs='Idiomas', read='Ler o guia', updated='Atualizado',
               g_title='Guias do StradaOS', g_desc="Artigos práticos sobre centrais multimídia Android: como saber o que a sua roda de verdade, música, OBD-II, mapas, Android Auto e mais, escritos a partir do suporte real aos usuários.",
               g_lead="Artigos práticos escritos a partir do que mais nos perguntam no GitHub, Reddit e Facebook. Cada um explica o porquê, não só os passos, para você resolver na sua própria tela.",
               also='Esta página também está em', free="O StradaOS é gratuito, de código aberto (GPL-3.0) e não é vendido. Baixe-o só em stradaos.org, no Google Play ou no GitHub. Feito na Colômbia 🇨🇴.",
               legal="Projeto independente, sem vínculo com Google, Apple ou qualquer fabricante de veículos ou de telas. Android Auto é marca da Google LLC e CarPlay, da Apple Inc. Não mexa na tela enquanto dirige.",
               more='Mais guias'),
    'ar': dict(home='الرئيسية', download='تنزيل', guides='الأدلة', faq='الأسئلة الشائعة', news='الجديد', about='حول',
               donate='تبرّع', install='دليل التثبيت', privacy='الخصوصية', terms='شروط الاستخدام',
               contact='اتصل بنا', report='الإبلاغ عن مشكلة', c_prod='المنتج', c_proj='المشروع', c_legal='قانوني',
               c_comm='المجتمع', langs='اللغات', read='اقرأ الدليل', updated='آخر تحديث',
               g_title='أدلة StradaOS', g_desc='مقالات عملية عن شاشات أندرويد في السيارات: كيف تعرف ما الذي تعمل به شاشتك فعلاً، والموسيقى، وOBD-II، والخرائط، وAndroid Auto وغيرها، مكتوبة من الدعم الفعلي للمستخدمين.',
               g_lead='مقالات عملية كتبناها من أكثر ما يسألنا عنه الناس على GitHub وReddit وFacebook. كل مقال يشرح السبب، لا الخطوات فقط، لكي تحلّ المشكلة على شاشتك بنفسك.',
               also='هذه الصفحة متاحة أيضاً بـ', free='StradaOS مجاني ومفتوح المصدر (GPL-3.0) ولا يُباع. نزّله فقط من stradaos.org أو Google Play أو GitHub. صُنع في كولومبيا 🇨🇴.',
               legal='مشروع مستقل، غير تابع لـ Google أو Apple أو أي مصنّع سيارات أو شاشات. Android Auto علامة تجارية لـ Google LLC وCarPlay لـ Apple Inc. لا تستخدم الشاشة أثناء القيادة.',
               more='أدلة أخرى'),
}

EX = {  # textos del diseño: índice, cierre y tarjetas de apoyo
    'es': dict(up='Volver al principio', toc='En esta página', tema='Cambiar entre modo claro y oscuro', menu='Menú', cta='Pruébala en tu pantalla', cta_p='Gratis, sin cuentas y desde Android 4.1. Si no te convence, la quitas y todo queda como estaba.', sig='Sigue bajando',
               k_h='Cada café la mantiene gratis.', k_p='StradaOS lo hace una sola persona en su tiempo libre. Con tu café puede probarlo en más pantallas y sacar versiones más seguido.', k1='un tema premium', k2='dos temas premium', k_b='Donar en Ko-fi', k_n='Con tarjeta o PayPal, sin crear cuenta.',
               r_s='Código abierto', st='Estrellas', dl='Descargas', fk='Forks', ve='Versión', gr='Descargas de cada versión', star='Dar una estrella'),
    'en': dict(up='Back to top', toc='On this page', tema='Switch between light and dark mode', menu='Menu', cta='Try it on your screen', cta_p="Free, no accounts, from Android 4.1. If it's not for you, remove it and everything stays as it was.", sig='Keep scrolling',
               k_h='Every coffee keeps it free.', k_p='StradaOS is made by one person in their spare time. Your coffee helps test it on more screens and ship updates more often.', k1='one premium theme', k2='two premium themes', k_b='Donate on Ko-fi', k_n='By card or PayPal, no account needed.',
               r_s='Open source', st='Stars', dl='Downloads', fk='Forks', ve='Version', gr='Downloads per version', star='Give it a star'),
    'fr': dict(up='Retour en haut', toc='Sur cette page', tema='Basculer entre mode clair et sombre', menu='Menu', cta='Essayez-le sur votre écran', cta_p="Gratuit, sans compte, dès Android 4.1. S'il ne vous convient pas, désinstallez-le et tout reste comme avant.", sig='Continuez à descendre',
               k_h='Chaque café le garde gratuit.', k_p="StradaOS est fait par une seule personne sur son temps libre. Votre café permet de le tester sur plus d'écrans et de publier des versions plus souvent.", k1='un thème premium', k2='deux thèmes premium', k_b='Faire un don sur Ko-fi', k_n='Par carte ou PayPal, sans créer de compte.',
               r_s='Open source', st='Étoiles', dl='Téléchargements', fk='Forks', ve='Version', gr='Téléchargements par version', star='Donner une étoile'),
    'it': dict(up='Torna su', toc='In questa pagina', tema='Passa dalla modalità chiara a quella scura', menu='Menu', cta='Provalo sul tuo schermo', cta_p='Gratis, senza account e da Android 4.1. Se non ti convince, lo togli e tutto resta come prima.', sig='Continua a scorrere',
               k_h='Ogni caffè lo mantiene gratuito.', k_p='StradaOS è fatto da una sola persona nel tempo libero. Il tuo caffè aiuta a provarlo su più schermi e a pubblicare versioni più spesso.', k1='un tema premium', k2='due temi premium', k_b='Dona su Ko-fi', k_n='Con carta o PayPal, senza creare un account.',
               r_s='Open source', st='Stelle', dl='Download', fk='Fork', ve='Versione', gr='Download per versione', star='Metti una stella'),
    'pt': dict(up='Voltar ao início', toc='Nesta página', tema='Alternar entre modo claro e escuro', menu='Menu', cta='Experimente na sua tela', cta_p='Grátis, sem contas e a partir do Android 4.1. Se não gostar, é só remover e tudo fica como estava.', sig='Continue descendo',
               k_h='Cada café o mantém grátis.', k_p='O StradaOS é feito por uma só pessoa no tempo livre. Com seu café dá para testá-lo em mais telas e lançar versões com mais frequência.', k1='um tema premium', k2='dois temas premium', k_b='Doar no Ko-fi', k_n='Com cartão ou PayPal, sem criar conta.',
               r_s='Código aberto', st='Estrelas', dl='Downloads', fk='Forks', ve='Versão', gr='Downloads de cada versão', star='Dar uma estrela'),
    'ar': dict(up='العودة إلى الأعلى', toc='في هذه الصفحة', tema='التبديل بين الوضع الفاتح والداكن', menu='القائمة', cta='جرّبه على شاشتك', cta_p='مجاني وبلا حسابات ومن أندرويد 4.1. إن لم يعجبك احذفه ويبقى كل شيء كما كان.', sig='واصل النزول',
               k_h='كل فنجان قهوة يبقيه مجانياً.', k_p='StradaOS يصنعه شخص واحد في وقت فراغه. قهوتك تساعده على تجربته على شاشات أكثر وإصدار نسخ أسرع.', k1='سمة مميزة واحدة', k2='سمتان مميزتان', k_b='تبرّع عبر Ko-fi', k_n='بالبطاقة أو PayPal، بلا إنشاء حساب.',
               r_s='مفتوح المصدر', st='نجوم', dl='تنزيلات', fk='نسخ', ve='الإصدار', gr='تنزيلات كل إصدار', star='أعطه نجمة'),
}
GH = 'https://github.com/lordnordic-debug/StradaOS'
# lo que se ve arriba de cada página: (tema, escena) de vivo.js, 'enlace', 'fotos', 'obd' o 'link'
PORTADA = {
    'guias/pantalla-android-real.html': ('vivo', 'clasico', 'inicio', '<s>Android 10</s><b>API 17 · Android 4.2</b>'),
    'guias/android-4.html': ('vivo', 'cards', 'inicio', '<b>Android 4.1 · 4.2 · 4.4</b>'),
    'guias/tipos-de-pantalla.html': ('fotos',),
    'guias/musica-bluetooth.html': ('vivo', 'cristal', 'musica', None),
    'guias/escaner-obd2.html': ('obd',),
    'guias/android-auto-carplay.html': ('enlace',),
    'guias/mapa-sin-conexion.html': ('vivo', 'aurora', 'solomapa', None),
    'guias/stradaos-link.html': ('vivo', 'mirage', 'celular', None),
    'guias/temas.html': ('tienda',),
    'guias/pantallas-revisadas.html': ('fotos',),
    'guias/obd2-datos-falsos.html': ('obd',),
    'guias/bluetooth-por-fabricante.html': ('vivo', 'aurora', 'musica', None),
    'guias/sonido-y-volumen.html': ('vivo', 'arco', 'musica', None),
    'guias/cambiar-pantalla-de-inicio.html': ('vivo', 'clasico', 'inicio', None),
    'guias/mantenimientos.html': ('vivo', 'arco', 'mantes', None),
    'descargar.html': ('gira',), 'guia.html': ('vivo', 'faro', None, None), 'novedades.html': ('vivo', 'cockpit', None, None),
}
MINI = {'tipos-de-pantalla': '/img/comunidad/carro-tata-nexon.webp', 'pantallas-revisadas': '/img/comunidad/carro-winca.webp',
        'error-al-instalar-apk': '/img/comunidad/carro-lada-granta.webp', 'cambiar-pantalla-de-inicio': '/img/comunidad/carro-toyota-camry.webp',
        'bluetooth-por-fabricante': '/img/comunidad/carro-buick.webp', 'sonido-y-volumen': '/img/comunidad/carro-polonia.webp',
        'obd2-datos-falsos': '/img/obd-panel-en.webp'}  # las demás miniaturas: img/guias/<guía>-<es|en>.webp

AD = '<div class="ad-slot" aria-hidden="true"></div>'


def url(lang, path):
    """Dirección pública de una página. path sin «/» inicial; guias/ = índice de guías."""
    p = '/' + path if lang == 'es' else '/%s/%s' % (lang, path)
    return p


def out_file(lang, path):
    rel = path + 'index.html' if path.endswith('/') else path
    return os.path.join(SITE, rel) if lang == 'es' else os.path.join(SITE, lang, rel)


def read_src(lang, path):
    f = os.path.join(SRC, lang, path)
    if not os.path.exists(f):
        return None
    s = open(f, encoding='utf-8').read()
    t = re.search(r'<!--title:\s*(.*?)-->', s).group(1).strip()
    d = re.search(r'<!--desc:\s*(.*?)-->', s).group(1).strip()
    date = re.search(r'<!--date:\s*(.*?)-->', s)
    body = re.sub(r'<!--(title|desc|date):.*?-->\n?', '', s).strip()
    return dict(title=t, desc=d, body=body, date=date.group(1).strip() if date else None)


def collect():
    """{path: {lang: page}} de todo lo que hay en docs/web/<idioma>/."""
    pages = {}
    for lang in LANGS:
        base = os.path.join(SRC, lang)
        if not os.path.isdir(base):
            continue
        for dp, _, fs in os.walk(base):
            for f in fs:
                if not f.endswith('.html'):
                    continue
                path = os.path.relpath(os.path.join(dp, f), base).replace(os.sep, '/')
                pages.setdefault(path, {})[lang] = read_src(lang, path)
    return pages


def resolve(lang, path, avail):
    """La misma página en el idioma pedido o en el de respaldo."""
    for l in [lang] + FALLBACK:
        if l in avail.get(path, ()):
            return url(l, path)
    return url('es', path)


def links(body, lang, avail):
    body = body.replace('href="@home#', 'href="%s#' % HOME[lang])
    body = body.replace('href="@home"', 'href="%s"' % HOME[lang])
    body = re.sub(r'(src|href)="@img/', r'\1="/img/', body)
    body = re.sub(r'href="@/([^"#]+)(#[^"]*)?"', lambda m: 'href="%s%s"' % (resolve(lang, m.group(1), avail), m.group(2) or ''), body)
    return body.replace('<!--ad-->', AD)


def chrome(lang, path, page, body, avail, extra_head=''):
    u = UI[lang]
    here = path
    nav_items = [('@home', u['home']), ('descargar.html', u['download']), ('guias/', u['guides']),
                 ('preguntas.html', u['faq']), ('novedades.html', u['news']), ('acerca.html', u['about']),
                 ('donar.html', u['donate'])]

    def href(p):
        return HOME[lang] if p == '@home' else resolve(lang, p, avail)

    section = 'guias/' if path.startswith('guias/') else path
    e = EX[lang]
    nav = ''.join('<li><a href="%s"%s>%s</a></li>' % (href(p), ' class="on" aria-current="page"' if p == section else '', html.escape(t)) for p, t in nav_items if p != 'descargar.html')
    langs_here = [l for l in LANGS if l in avail.get(path, ())]
    alts = ''.join('<link rel="alternate" hreflang="%s" href="%s%s"/>\n' % (HTML_LANG[l].split('-')[0], BASE, url(l, path)) for l in langs_here)
    alts += '<link rel="alternate" hreflang="x-default" href="%s%s"/>\n' % (BASE, url('es' if 'es' in langs_here else langs_here[0], path))
    switch = ''.join('<a href="%s" hreflang="%s" lang="%s"%s><b>%s</b>%s</a>' % (url(l, path), HTML_LANG[l].split('-')[0], HTML_LANG[l],
                     ' class="on"' if l == lang else '', l.upper(), NAME[l]) for l in langs_here)
    cols = [
        (u['c_prod'], [(href('descargar.html'), u['download']), (href('guias/'), u['guides']),
                       (href('guia.html'), u['install']), (href('novedades.html'), u['news'])]),
        (u['c_proj'], [(href('acerca.html'), u['about']), (href('donar.html'), u['donate']),
                       (href('contacto.html'), u['contact']), (href('preguntas.html'), u['faq'])]),
        (u['c_comm'], [(GH, 'GitHub'), (GH + '/issues', u['report']), ('https://ko-fi.com/stradaos', 'Ko-fi')]),
        (u['c_legal'], [(href('privacidad.html'), u['privacy']), (href('terminos.html'), u['terms'])]),
    ]
    foot_cols = ''.join('<div><b>%s</b>%s</div>' % (html.escape(t), ''.join(
        '<a href="%s"%s>%s</a>' % (h, ' rel="noopener"' if h.startswith('http') else '', html.escape(x)) for h, x in ls)) for t, ls in cols)
    title = page['title'] + ' · StradaOS'
    canon = BASE + url(lang, path)
    other = json.dumps({l: url(l, path) for l in langs_here if l != lang})
    names = json.dumps({l: NAME[l] for l in LANGS})
    also = json.dumps({l: UI[l]['also'] for l in LANGS}, ensure_ascii=False)
    vivo = 'data-vivo' in body or 'data-tienda' in body or 'data-pieza' in body
    return f'''<!DOCTYPE html>
<html lang="{HTML_LANG[lang]}" dir="{'rtl' if lang in RTL else 'ltr'}">
<head>
<meta charset="utf-8"/>
<meta content="width=device-width, initial-scale=1, viewport-fit=cover" name="viewport"/>
<script>(function(d){{var t;try{{t=localStorage.getItem('tema')}}catch(e){{}}if(t!=='claro'&&t!=='oscuro')t=window.matchMedia&&matchMedia('(prefers-color-scheme:light)').matches?'claro':'oscuro';d.setAttribute('data-tema',t)}})(document.documentElement)</script>
<title>{html.escape(title)}</title>
<meta content="{html.escape(page['desc'])}" name="description"/>
<meta content="#0A0B0E" name="theme-color"/>
<meta content="StradaOS" property="og:site_name"/>
<meta content="{html.escape(title)}" property="og:title"/>
<meta content="{html.escape(page['desc'])}" property="og:description"/>
<meta content="{BASE}/img/og.png" property="og:image"/>
<meta content="{canon}" property="og:url"/>
<meta content="{OG_LOCALE[lang]}" property="og:locale"/>
<meta content="{'article' if path.startswith('guias/') and path != 'guias/' else 'website'}" property="og:type"/>
<link href="/img/favicon.png" rel="icon"/>
<link href="{canon}" rel="canonical"/>
{alts}<link href="/web.css" rel="stylesheet"/>
{'<link href="/vivo.css" rel="stylesheet"/>' if vivo else ''}
<link href="/doc.css" rel="stylesheet"/>
<meta content="ca-pub-6147538339346917" name="google-adsense-account"/>
<script async crossorigin="anonymous" src="https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client=ca-pub-6147538339346917"></script>
{extra_head}</head>
<body>
<div class="lee" aria-hidden="true"><i data-lee></i></div>
<header class="cab"><div class="wrap nav">
<a class="brand" href="{HOME[lang]}"><img alt="" src="/img/logo-192.png" width="36" height="36"/>StradaOS</a>
<ul>{nav}</ul>
<div class="lang" data-enlaces><button type="button" class="lang-btn bic" aria-haspopup="true" aria-expanded="false" aria-label="{html.escape(u['langs'])}"><svg class="globe" viewBox="0 0 24 24" aria-hidden="true"><circle cx="12" cy="12" r="9"/><path d="M3 12h18"/><path d="M12 3c2.6 2.7 3.9 5.7 3.9 9s-1.3 6.3-3.9 9c-2.6-2.7-3.9-5.7-3.9-9S9.4 5.7 12 3z"/></svg>{lang.upper()}</button><div class="lang-menu">{switch}</div></div>
<button type="button" class="bic sol" data-sol aria-label="{html.escape(e['tema'])}"><i data-ico="dark_mode" style="display:contents"></i><i data-ico="light_mode" style="display:contents"></i></button>
<a class="bic gh" href="{GH}" rel="noopener" target="_blank" aria-label="GitHub"><i data-ico="github" data-s="20"></i><span data-gh="estrellas"></span></a>
<a class="btn btn-a btn-s nav-dl" href="{href('descargar.html')}" aria-label="{html.escape(u['download'])}"><i data-ico="download" data-s="20"></i><span>{html.escape(u['download'])}</span></a>
<button type="button" class="bic menu-b" aria-expanded="false" aria-label="{html.escape(e['menu'])}"><svg class="ico" viewBox="0 0 24 24"><path d="M4 7h16v2H4zM4 15h16v2H4z"/></svg></button>
</div></header>
<nav class="menu-m" aria-label="{html.escape(e['menu'])}"></nav>
<main>
<div class="wrap"><div class="also" id="also" hidden></div></div>
{body}
</main>
<footer class="pieg"><div class="wrap">
<div class="cols"><div><a class="brand" href="{HOME[lang]}"><img alt="" src="/img/logo-192.png" width="36" height="36"/>StradaOS</a><p>{html.escape(u['free'])}</p><div class="redes"><a href="{GH}" rel="noopener" target="_blank" aria-label="GitHub"><i data-ico="github" data-s="22"></i></a><a href="https://ko-fi.com/stradaos" rel="noopener" target="_blank" aria-label="Ko-fi"><i data-ico="kofi" data-s="24"></i></a></div></div>{foot_cols}</div>
<p class="legal">{html.escape(u['legal'])}</p>
</div></footer>
<button type="button" class="arriba" aria-label="{html.escape(e['up'])}"><svg class="ico" viewBox="0 0 24 24" aria-hidden="true"><path d="M12 5.2l7 7-1.6 1.6-4.3-4.3V19h-2.2V9.5l-4.3 4.3L5 12.2z"/></svg></button>
<script src="/iconos.js"></script>
{'<script src="/vivo-textos.js"></script>' if vivo else ''}
<script src="/web.js"></script>
{'<script defer src="/vivo.js"></script>' if vivo else ''}
<script>
(function(){{
  var O={other},N={names},A={also},cur='{lang}';
  var q=(location.search.match(/[?&]lang=([a-z]{{2}})/)||[])[1];
  if(q&&O[q]){{location.replace(O[q]+location.hash);return;}}
  var n=(navigator.language||'').slice(0,2).toLowerCase();
  if(n&&n!==cur&&O[n]){{var b=document.getElementById('also');b.innerHTML=A[n]+' <a href="'+O[n]+'">'+N[n]+'</a>';b.setAttribute('lang',n);b.hidden=false;}}
}})();
</script>
<script defer src="/ads.js"></script>
</body>
</html>
'''


def unidad(inner):
    return '<div class="unidad"><div class="unidad-p">%s</div><i class="brillo"></i></div>' % inner


def ilustra(lang, path):
    """La escena animada de arriba de la página (no lleva texto que haya que traducir aquí: vivo.js lo pone en su idioma)."""
    c = PORTADA.get(path)
    if not c:
        return ''
    if c[0] == 'tienda':
        return '<div class="wrap dh-v ancha"><div data-tienda="mirage"></div></div>'
    if c[0] == 'fotos':
        v = ''.join('<img src="/img/comunidad/carro-%s.webp" alt="" loading="eager"/>' % f for f in ('winca', 'tata-nexon', 'lada-granta'))
        return '<div class="wrap dh-v"><div class="trio" aria-hidden="true">%s</div></div>' % v
    if c[0] == 'enlace':
        return ('<div class="wrap dh-v"><div class="enlace grande" aria-hidden="true"><i class="fon" data-ico="smartphone"></i><div class="hilo"><i></i><i></i><i></i></div>'
                '<div class="pan1"><div data-vivo="arco" data-escena="inicio"></div></div></div></div>')
    if c[0] == 'obd':
        im = lang if lang in ('es', 'pt') else 'en'
        inner = '<img src="/img/obd-panel-%s.webp" alt="" width="1536" height="900"/>' % im
    elif c[0] == 'gira':
        inner = '<div data-vivo="arco" data-gira data-dur="3900"></div>'
    else:
        inner = '<div data-vivo="%s"%s></div>' % (c[1], ' data-escena="%s"' % c[2] if c[2] else '')
    chapa = '<div class="chapa" dir="ltr" data-px="-.12">%s</div>' % c[3] if c[0] == 'vivo' and c[3] else ''
    return '<div class="wrap dh-v"><div data-incl="30">%s</div>%s</div>' % (unidad(inner), chapa)


def apoyo(lang):
    """Las tarjetas de Ko-fi y GitHub (las mismas de la portada)."""
    e = EX[lang]
    taza = '<svg class="taza" viewBox="0 0 240 230" aria-hidden="true"><path class="vap" d="M80 62q-14-18 0-34t0-30"/><path class="vap" d="M112 56q-14-18 0-34t0-30"/><path class="vap" d="M144 62q-14-18 0-34t0-30"/><path d="M176 104h16a28 28 0 0 1 0 58h-20" fill="none" stroke="#fff" stroke-width="13"/><path d="M34 84h152v66a50 50 0 0 1-50 50H84a50 50 0 0 1-50-50z" fill="#fff"/><path d="M34 84h152v12H34z" fill="#FFE3D6"/><path class="cora" d="M112 168c-34-22-34-54-13-54 7 0 11 5 13 9 2-4 6-9 13-9 21 0 21 32-13 54z" fill="#FE3211"/><ellipse cx="110" cy="214" rx="92" ry="9" fill="#5a0a04" opacity=".35"/></svg>'
    cif = ''.join('<div%s><b data-gh="%s">–</b><span><i data-ico="%s" data-s="16"></i>%s</span></div>' % (' class="es"' if k == 'estrellas' else '', k, i, e[t])
                  for k, i, t in (('estrellas', 'star', 'st'), ('descargas', 'download', 'dl'), ('forks', 'call_split', 'fk'), ('version', 'new_releases', 've')))
    return f"""<div class="apoyo">
<div class="kofi rv"><div class="marca"><i data-ico="kofi" data-s="36"></i><div>Ko-fi<small>ko-fi.com/stradaos</small></div></div>
<h3>{e['k_h']}</h3><p>{e['k_p']}</p>{taza}
<div class="montos"><div><b>5 USD</b>{e['k1']}</div><div><b>8 USD</b>{e['k2']}</div></div>
<a class="btn btn-k" href="https://ko-fi.com/stradaos" rel="noopener" target="_blank"><i data-ico="kofi" data-s="26"></i>{e['k_b']}</a><p class="kn">{e['k_n']}</p></div>
<div class="repo rv" style="--d:.1s"><div class="marca"><i data-ico="github" data-s="36"></i><div class="n" dir="ltr"><span>lordnordic-debug/</span>StradaOS<small>{e['r_s']} · GPL-3.0</small></div></div>
<div class="cif">{cif}</div>
<div class="graf"><p>{e['gr']}</p><div class="barras"></div><div class="ejes"></div></div>
<div class="fila"><a class="btn btn-a" href="{GH}" rel="noopener" target="_blank"><i data-ico="star" data-s="22"></i>{e['star']}</a><a class="btn btn-g" href="https://github.com/sponsors/lordnordic-debug" rel="noopener" target="_blank"><i data-ico="githubsponsors" data-s="20"></i>GitHub Sponsors</a></div></div>
</div>"""


def galeria(lang, m, titulo='', sub=''):
    """Convierte <div class="gal"> (fotos de la comunidad) en la galería que pasa de lado al bajar."""
    fos = []
    for im, cap in re.findall(r'<figure>(<img [^>]*>)<figcaption>(.*?)</figcaption></figure>', m, re.S):
        w, h = int(re.search(r'width="(\d+)"', im).group(1)), int(re.search(r'height="(\d+)"', im).group(1))
        a, _, b = cap.partition(' · ')
        fos.append('<figure class="fo" style="--ar:%.2f">%s<figcaption><b>%s</b>%s</figcaption></figure>' % (max(.74, w / h), im, a, '<span>%s</span>' % b if b else ''))
    t = '<div class="gale-t">%s%s<span class="flecha">%s<i data-ico="arrow_forward" data-s="22"></i></span></div>' % (titulo, sub, EX[lang]['sig'])
    return '<section class="gale"><div class="gale-p"><div class="gale-c">%s%s</div><div class="gale-b" aria-hidden="true"><i></i></div></div></section>' % (t, ''.join(fos))


def arma(lang, path, body, avail):
    """Del cuerpo sencillo de docs/web/ a la página con diseño: encabezado con escena, índice, artículo y cierre."""
    e, u = EX[lang], UI[lang]
    m = re.match(r'\s*<h1>(.*?)</h1>\s*(<p class="muted">.*?</p>)?\s*', body, re.S)
    h1, lead, rest = m.group(1), m.group(2) or '', body[m.end():]
    guia = path.startswith('guias/') and path != 'guias/'
    # índice con los h2
    toc, n = [], [0]

    def h2(x):
        n[0] += 1
        idm = re.search(r'id="([^"]+)"', x.group(1))
        i = idm.group(1) if idm else 's%d' % n[0]
        toc.append((i, re.sub(r'<span.*?</span>|<[^>]+>', '', x.group(2)).strip()))
        return '<h2 id="%s">%s</h2>' % (i, x.group(2))
    rest = re.sub(r'<h2([^>]*)>(.*?)</h2>', h2, rest, flags=re.S)
    if path == 'novedades.html':
        rest = re.sub(r'(<h2 id="v.*?)(?=<h2 id="v|<div class="ad-slot"|$)', r'<section class="ver">\1</section>', rest, flags=re.S)
    # la foto de la comunidad sale del artículo y ocupa todo el ancho
    parts = re.split(r'(?:<h2 id="[^"]+">[^<]*</h2>\s*(?:<p>(?:(?!</p>).)*</p>\s*)?)?<div class="gal">.*?</div>', rest, flags=re.S)
    gm = re.search(r'(?:(<h2 id="[^"]+">[^<]*</h2>)\s*(<p>(?:(?!</p>).)*</p>\s*)?)?<div class="gal">(.*?)</div>', rest, re.S)
    if not guia and path not in ('guia.html', 'preguntas.html', 'novedades.html', 'privacidad.html', 'terminos.html', 'acerca.html'):
        toc = []
    if path == 'novedades.html':
        toc = toc[:14]
    lat = ''
    if len(toc) > 2:
        lat = '<aside class="toc"><b>%s</b><ol>%s</ol></aside>' % (e['toc'], ''.join('<li><a href="#%s">%s</a></li>' % (a, b) for a, b in toc))
    art = lambda x: '<div class="wrap cuerpo%s">%s<article class="doc">%s</article></div>' % ('' if lat else ' solo', lat, x)
    if gm:
        solo = '<div class="wrap cuerpo solo"><article class="doc">%s</article></div>' % parts[0]
        cu = [solo if parts[0].strip() else '', galeria(lang, gm.group(3), gm.group(1) or '', (gm.group(2) or '').replace('<p>', '<p class="sub">')), art(parts[1])]
        cu = ''.join(cu)
    elif path == 'guias/':
        cu = '<div class="wrap">%s</div>' % rest
    else:
        cu = art(rest)
    if path == 'donar.html':
        cu = '<div class="wrap">%s</div>' % apoyo(lang) + cu
    vis = ilustra(lang, path)
    mig = '<a class="mig" href="@/guias/">%s</a>' % html.escape(u['guides']) if guia else ''
    cab = '<div class="dh%s"><div class="luz" aria-hidden="true"><i></i><i></i></div><div class="wrap dh-t">%s<h1>%s</h1>%s</div>%s</div>' % (' con' if vis else '', mig, h1.replace('OBD-II', '<span class="nb">OBD-II</span>'), lead, vis)
    fin = more_guides(lang, path, avail) if guia else ''
    cierre = ''
    if path not in ('descargar.html', 'donar.html', 'privacidad.html', 'terminos.html'):
        cierre = ('<div class="wrap"><div class="cierre rv"><img src="/img/logo-192.png" alt="" width="84" height="84" loading="lazy"/><div><h2>%s</h2><p>%s</p></div>'
                  '<div class="fila"><a class="btn btn-a" href="@/descargar.html"><i data-ico="download" data-s="22"></i>%s</a>'
                  '<a class="btn btn-g" href="https://ko-fi.com/stradaos" rel="noopener" target="_blank"><i data-ico="kofi" data-s="24"></i>Ko-fi</a>'
                  '<a class="btn btn-g" href="%s" rel="noopener" target="_blank"><i data-ico="github" data-s="20"></i><span data-gh="estrellas">GitHub</span></a></div></div></div>') % (e['cta'], e['cta_p'], html.escape(u['download']), GH)
    return cab + cu + fin + cierre


def article_ld(lang, path, page):
    d = page.get('date') or datetime.date.today().isoformat()
    return '<script type="application/ld+json">%s</script>\n' % json.dumps({
        '@context': 'https://schema.org', '@type': 'Article', 'headline': page['title'], 'description': page['desc'],
        'inLanguage': HTML_LANG[lang], 'datePublished': d, 'dateModified': d,
        'author': {'@type': 'Organization', 'name': 'StradaOS', 'url': BASE + '/'},
        'publisher': {'@type': 'Organization', 'name': 'StradaOS', 'logo': {'@type': 'ImageObject', 'url': BASE + '/img/logo-192.png'}},
        'mainEntityOfPage': BASE + url(lang, path), 'image': BASE + '/img/og.png'}, ensure_ascii=False)


def mini(lang, g):
    src = MINI.get(g) or '/img/guias/%s-%s.webp' % (g, 'es' if lang == 'es' else 'en')
    return '<i class="mn"><img src="%s" alt="" loading="lazy" width="720" height="422"/></i>' % src


def guides_index(lang, pages, avail):
    u = UI[lang]
    cards = []
    for g in GUIDES:
        p = 'guias/%s.html' % g
        if p not in pages:
            continue
        l = lang if lang in pages[p] else next((x for x in FALLBACK if x in pages[p]), None)
        if not l:
            continue
        pg = pages[p][l]
        cards.append('<a class="gcard rv" href="%s"%s>%s<b>%s</b><span>%s</span><em>%s %s</em></a>' % (
            url(l, p), '' if l == lang else ' lang="%s"' % HTML_LANG[l], mini(lang, g), html.escape(pg['title']), html.escape(pg['desc']), html.escape(UI[l]['read']), '←' if l in RTL else '→'))
    body = '<h1>%s</h1>\n<p class="muted">%s</p>\n<div class="gcards">\n%s\n</div>' % (html.escape(u['g_title']), html.escape(u['g_lead']), '\n'.join(cards))
    return dict(title=u['g_title'], desc=u['g_desc'], body=body)


def more_guides(lang, path, avail):
    """Al final de cada guía, enlaces a las demás (en su idioma o el de respaldo)."""
    items = []
    for g in GUIDES:
        p = 'guias/%s.html' % g
        if p == path or p not in avail:
            continue
        items.append('<a class="gcard" href="%s">%s<b>%s</b></a>' % (resolve(lang, p, avail), mini(lang, g), html.escape(TITLES.get((lang, p)) or TITLES.get(('en', p)) or TITLES.get(('es', p), g))))
    return '<nav class="wrap more"><h2>%s</h2><div class="carril">%s</div></nav>' % (html.escape(UI[lang]['more']), ''.join(items))


TITLES = {}

# ───────────────────────── novedades desde changelogs/ ─────────────────────────


def vkey(v):
    return tuple(int(x) for x in re.findall(r'\d+', v))


def inline(t):
    t = html.escape(t, quote=False)
    t = re.sub(r'\*\*(.+?)\*\*', r'<b>\1</b>', t)
    t = re.sub(r'(?<![\w*])\*(?!\s)(.+?)(?<!\s)\*(?![\w*])', r'<i>\1</i>', t)
    t = re.sub(r'`([^`]+)`', r'<code>\1</code>', t)
    t = re.sub(r'\[([^\]]+)\]\((https?://[^)\s]+)\)', r'<a href="\2" rel="noopener">\1</a>', t)
    return t


def md(text):
    out, ul = [], False
    for line in text.replace('\r', '').split('\n'):
        st = line.strip()
        if not st or st.startswith('# ') or st.startswith('[](#'):
            if ul and not st:
                out.append('</ul>')
                ul = False
            continue
        if st.startswith(('- ', '* ')):
            if not ul:
                out.append('<ul>')
                ul = True
            out.append('<li>' + inline(st[2:]) + '</li>')
        elif line.startswith('  ') and ul and out:
            out[-1] = out[-1][:-5] + ' ' + inline(st) + '</li>'
        elif st.startswith('## ') or st.startswith('### '):
            if ul:
                out.append('</ul>')
                ul = False
            out.append('<h3>' + inline(st.lstrip('#').strip()) + '</h3>')
        else:
            if ul:
                out.append('</ul>')
                ul = False
            out.append('<p>' + inline(st) + '</p>')
    if ul:
        out.append('</ul>')
    return '\n'.join(out)


def release_dates():
    """Fecha de cada versión desde la API de GitHub (si no hay internet, sin fechas)."""
    dates = {}
    tok = os.environ.get('GITHUB_TOKEN')
    for page in range(1, 4):
        try:
            rq = urllib.request.Request('https://api.github.com/repos/lordnordic-debug/StradaOS/releases?per_page=100&page=%d' % page,
                                        headers=dict({'Accept': 'application/vnd.github+json'}, **({'Authorization': 'Bearer ' + tok} if tok else {})))
            rel = json.load(urllib.request.urlopen(rq, timeout=20))
        except Exception as e:
            print('sin fechas de GitHub:', e, file=sys.stderr)
            break
        if not rel:
            break
        for r in rel:
            tag = (r.get('tag_name') or '').lstrip('v')
            if re.match(r'^\d+\.\d+\.\d+$', tag) and r.get('published_at'):
                dates[tag] = r['published_at'][:10]
    return dates


def datos_github():
    """site/datos.json: estrellas, forks y descargas por versión para las tarjetas y la gráfica. Sin internet, queda el que hay."""
    tok = os.environ.get('GITHUB_TOKEN')

    def get(u):
        return json.load(urllib.request.urlopen(urllib.request.Request('https://api.github.com/repos/lordnordic-debug/StradaOS' + u,
                         headers=dict({'Accept': 'application/vnd.github+json'}, **({'Authorization': 'Bearer ' + tok} if tok else {}))), timeout=20))
    try:
        repo, rel = get(''), []
        for page in range(1, 6):
            r = get('/releases?per_page=100&page=%d' % page)
            rel += r
            if len(r) < 100:
                break
        vs = sorted(([r['tag_name'][1:], sum(a['download_count'] for a in r['assets'])] for r in rel if re.match(r'^v\d+\.\d+\.\d+$', r['tag_name'])), key=lambda x: vkey(x[0]))
        d = dict(estrellas=repo['stargazers_count'], forks=repo['forks_count'], descargas=sum(v[1] for v in vs), version=vs[-1][0], versiones=vs[-16:])
        json.dump(d, open(os.path.join(SITE, 'datos.json'), 'w'), separators=(',', ':'))
        print('datos.json', d['estrellas'], d['descargas'])
    except Exception as e:
        print('datos.json sin actualizar:', e, file=sys.stderr)


MES_ES = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre', 'octubre', 'noviembre', 'diciembre']
MES_EN = ['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December']


def novedades():
    d = os.path.join(ROOT, 'changelogs')
    vers = sorted([f[:-3] for f in os.listdir(d) if re.match(r'^\d+\.\d+\.\d+\.md$', f)], key=vkey, reverse=True)
    dates = release_dates()
    es, en = [], []
    es.append('<h1>Novedades de cada versión</h1>\n<p class="muted">StradaOS se actualiza solo: cuando sale una versión, la pantalla te avisa con un código QR. Aquí está todo lo que cambió, de la más nueva a la más antigua.</p>\n<a class="btn" href="@/descargar.html">Descargar la última versión</a>')
    en.append('<h1>What\'s new in each version</h1>\n<p class="muted">StradaOS updates itself: when a version comes out, the screen tells you with a QR code. Here is everything that changed, newest first.</p>\n<a class="btn" href="@/descargar.html">Download the latest version</a>')
    for k, v in enumerate(vers):
        s = open(os.path.join(d, v + '.md'), encoding='utf-8').read()
        parts = re.split(r'\n\[\]\(#lang-en\)\n', s, maxsplit=1)
        p_es, p_en = parts[0], parts[1] if len(parts) > 1 else parts[0]
        dt = dates.get(v)
        de = dn = ''
        if dt:
            y, m, dd = dt.split('-')
            de = ' <span class="muted">· %d de %s de %s</span>' % (int(dd), MES_ES[int(m) - 1], y)
            dn = ' <span class="muted">· %s %d, %s</span>' % (MES_EN[int(m) - 1], int(dd), y)
        es.append('<h2 id="v%s">StradaOS %s%s</h2>\n%s' % (v, v, de, md(p_es)))
        en.append('<h2 id="v%s">StradaOS %s%s</h2>\n%s' % (v, v, dn, md(p_en)))
        if k in (1, 5, 11, 19, 29):
            es.append('<!--ad-->')
            en.append('<!--ad-->')
    return {
        'es': dict(title='Novedades de cada versión', desc='Todo lo que cambió en cada versión de StradaOS, el launcher gratis y de código abierto para pantallas Android de carro.', body='\n\n'.join(es)),
        'en': dict(title='What\'s new in each version', desc='Everything that changed in each version of StradaOS, the free and open-source launcher for Android car screens.', body='\n\n'.join(en)),
    }


def main():
    datos_github()
    pages = collect()
    pages['novedades.html'] = novedades()
    for p, by in pages.items():
        for l, pg in by.items():
            TITLES[(l, p)] = pg['title']
    pages['guias/'] = {l: None for l in LANGS}
    avail = {p: set(by) for p, by in pages.items()}
    for l in LANGS:
        pages['guias/'][l] = guides_index(l, pages, avail)

    sm = {}
    for p, by in sorted(pages.items()):
        for l, pg in by.items():
            body = links(arma(l, p, pg['body'], avail), l, avail)
            extra = ''
            if p.startswith('guias/') and p != 'guias/':
                extra = article_ld(l, p, pg)
            f = out_file(l, p)
            os.makedirs(os.path.dirname(f), exist_ok=True)
            open(f, 'w', encoding='utf-8').write(chrome(l, p, pg, body, avail, extra))
            sm.setdefault(p, []).append(l)
        print('ok', p, ' '.join(sorted(by)))

    today = datetime.date.today().isoformat()
    x = ['<?xml version="1.0" encoding="UTF-8"?>',
         '<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9" xmlns:xhtml="http://www.w3.org/1999/xhtml">',
         '  <url><loc>%s/</loc><lastmod>%s</lastmod></url>' % (BASE, today)]
    for p, ls in sorted(sm.items()):
        alt = ''.join('<xhtml:link rel="alternate" hreflang="%s" href="%s%s"/>' % (HTML_LANG[a].split('-')[0], BASE, url(a, p)) for a in ls)
        for l in ls:
            x.append('  <url><loc>%s%s</loc><lastmod>%s</lastmod>%s</url>' % (BASE, url(l, p), today, alt if len(ls) > 1 else ''))
    x.append('</urlset>')
    open(os.path.join(SITE, 'sitemap.xml'), 'w', encoding='utf-8').write('\n'.join(x) + '\n')
    # probar/ no se bloquea (el rastreador de AdSense tiene que poder entrar); lleva «noindex» en su HTML
    open(os.path.join(SITE, 'robots.txt'), 'w', encoding='utf-8').write(
        'User-agent: *\nAllow: /\n\nUser-agent: Mediapartners-Google\nAllow: /\n\nSitemap: %s/sitemap.xml\n' % BASE)


if __name__ == '__main__':
    main()
