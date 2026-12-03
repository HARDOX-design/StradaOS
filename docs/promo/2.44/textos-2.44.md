# StradaOS 2.44 — textos para redes (StradaOS Link)

Imágenes en `docs/promo/2.44/`:
- **Facebook:** `fb-es-1` a `fb-es-5` · 1440 × 1800 (4:5), solo español.
- **Reddit y X:** `es-1` a `es-5` y `en-1` a `en-5` · 2000 × 1125 (16:9).

Enlaces oficiales: github.com/lordnordic-debug/StradaOS · lordnordic-debug.github.io/StradaOS · ko-fi.com/stradaos

---

## Facebook — grupo «Claude Code en Español» (solo español)

Imágenes: fb-es-1 a fb-es-5, en ese orden.

> ¿Y si la pantalla china de tu carro mostrara tu celular… sin cables y sin comprar ningún adaptador? 📱➡️🚗
>
> Eso trae StradaOS 2.44, el launcher gratis que vengo programando con Claude Code para la pantalla Android de mi carro (un Picanto 2019 con radio china).
>
> Se llama **StradaOS Link**: instalas la app en el celular, conectas la pantalla al punto de acceso del celular y deslizas «Comenzar». Lo que ves en el celular (Google Maps, Waze, tu música) sale en un panel encima de StradaOS.
>
> ✅ Sin cables y sin gastar datos: la imagen va directo del celular a la pantalla
> ✅ Se acomoda si pones el celular en vertical u horizontal
> ✅ Pantalla completa con un toque
> ✅ En mi pantalla, que por dentro es Android 4.2, va a 30 cuadros por segundo con unos 70 ms de demora
>
> Lo más difícil fue la fluidez: al principio iba a saltos. Con Claude Code hicimos 10 rondas: antes de cada una, Claude revisa el cambio en emuladores de Android 4.1, 4.2, 6 y 14 con una prueba automática que recorre más de 110 pantallas, y después yo lo pruebo en el carro y le mando fotos de lo que marca la pantalla. Así llegamos a 30/30.
>
> Por ahora solo se ve: el control táctil y el tapado automático de videos en movimiento vienen en la próxima versión. Al manejar, solo mapas, música y llamadas 🙏
>
> Es gratis, de código abierto, sin anuncios y sin root. Descárguenlo solo de los enlaces oficiales, porque hay páginas copiando el nombre para venderlo:
> 👉 GitHub: github.com/lordnordic-debug/StradaOS
> 👉 Página: lordnordic-debug.github.io/StradaOS
> ☕ Si les sirve y quieren apoyar: ko-fi.com/stradaos
>
> Si ya lo tienen, la app les avisa sola de la actualización. ¿Qué pantalla tienen? Cuéntenme marca y modelo y les digo si les sirve 👇

**Desde la cuenta de tu esposa**, cambia el comienzo del segundo párrafo por:
> Eso trae StradaOS 2.44, el launcher gratis que mi esposo viene programando con Claude Code para la pantalla Android de nuestro carro (un Picanto 2019 con radio china).

…y en el párrafo de la fluidez: «Con Claude Code hizo 10 rondas… después él lo prueba en el carro y le manda fotos…». Cierre: «Cuéntenme marca y modelo y le pregunto si les sirve 👇».

---

## Reddit — inglés (r/CarAV, r/coolgithubprojects, r/opensource, r/AndroidAuto)

Imágenes: en-1 a en-5 (galería).

**Título:**
My cheap Chinese head unit now shows my phone's screen: no cable, no adapter, no mobile data (StradaOS 2.44, free)

**Texto:**
> Cheap Android head units usually need a dongle for wireless Android Auto, and many of them secretly run Android 4.2. So I built a way around it for StradaOS, my free launcher for these screens.
>
> **StradaOS Link** is a small app for your phone (Android 5+). Turn on your phone's hotspot, connect the head unit to it, slide "Get started", and your phone's screen shows up in a panel on top of StradaOS: Google Maps, Waze, your music, anything.
>
> - **No internet needed:** the picture goes straight from the phone to the screen over the hotspot
> - **Follows your phone:** portrait or landscape, with weather, speed and shortcuts alongside
> - **Full screen** with one tap
> - **Smooth on weak hardware:** on my Kia Picanto's unit (Android 4.2 inside) it runs at 30/30 fps with about 70 ms of delay. Getting there took 10 rounds of testing in the car
>
> Honest limits: for now it's **view-only**. Touch control and automatically covering video and games while the car moves are coming next. Sound keeps going through the car's Bluetooth as usual. iPhone isn't supported.
>
> StradaOS itself is GPL-3.0, no ads, no root, no accounts. StradaOS Link is free and ad-free too, but closed source for now.
>
> Download only from the official links (someone set up a site selling StradaOS — it's free):
> - GitHub (both APKs): https://github.com/lordnordic-debug/StradaOS
> - Website: https://lordnordic-debug.github.io/StradaOS
> - If it helps you: https://ko-fi.com/stradaos
>
> Tell me your head unit's brand, model and real Android version (Settings → About in StradaOS) and I'll tell you if it works.

> **Antes de publicar:** en r/opensource la frase sobre Link de código cerrado es obligatoria: allí la van a preguntar.

### Variante para r/ClaudeAI (sin Ko-fi, explicando el uso de Claude)

**Título:**
Claude Code helped me stream my phone to a 2012-era Android car screen at 30 fps (10 test rounds, one real car)

**Texto:**
> My car has a cheap head unit that says "Android 10" but runs Android 4.2. I've been building StradaOS, a free launcher for these screens, with Claude Code. Version 2.44 adds StradaOS Link: a phone app that shows the phone's screen in a panel on the car screen over the phone's hotspot.
>
> What made it work with Claude Code:
> - **Hard constraints:** the receiver must run on Android 4.1. Claude keeps everything in plain Java and separates newer APIs, because touching an Android 4.3+ class from shared code crashes old units.
> - **Regression before every test build:** a GitHub Actions run walks about 110 screens and dialogs on Android 4.1, 4.2, 6 and 14 emulators. A separate end-to-end test streams from a phone emulator into StradaOS.
> - **Real-car loop:** the first versions stuttered. I sent photos of the on-screen stats (fps, queue, decoder delay) after each round; Claude found the real cause (frames arriving at an uneven pace) and switched the phone side to a fixed 30 fps pace. Round 8 hit 30/30; round 9 fixed the delay measurement (~70 ms).
> - **Release:** I approve, Claude bumps the version, CI signs both APKs and publishes the release.
>
> Repo: https://github.com/lordnordic-debug/StradaOS
> Happy to answer questions about the workflow.

---

## Reddit — español (r/programacion, r/Colombia)

Imágenes: es-1 a es-5 (galería).

**Título:**
Hice que la pantalla china de mi carro muestre la del celular: sin cable, sin adaptador y sin gastar datos (StradaOS 2.44, gratis)

**Texto:**
> Las pantallas Android baratas de carro casi siempre necesitan un adaptador para Android Auto inalámbrico, y muchas por dentro son Android 4.2. Así que le busqué la vuelta en StradaOS, mi launcher gratis para estas pantallas, que programo con Claude Code.
>
> **StradaOS Link** es una app para el celular (Android 5 o más nuevo). Prendes el punto de acceso del celular, conectas la pantalla del carro, deslizas «Comenzar» y lo que ves en el celular sale en un panel encima de StradaOS: Google Maps, Waze, tu música, lo que quieras.
>
> - **No necesita internet:** la imagen va directo del celular a la pantalla por el punto de acceso
> - **Sigue al celular:** en vertical u horizontal, con el clima, la velocidad y tus accesos al lado
> - **Pantalla completa** con un toque
> - **Fluido en pantallas débiles:** en la de mi Picanto (Android 4.2 por dentro) va a 30/30 fps con unos 70 ms de demora. Llegar ahí costó 10 rondas de pruebas en el carro
>
> Lo que todavía no hace: por ahora **solo se ve**. El control táctil y el tapado automático de videos y juegos con el carro en movimiento vienen en la próxima. El sonido sigue saliendo por el Bluetooth del carro. No funciona con iPhone.
>
> StradaOS es GPL-3.0, sin anuncios, sin root y sin cuentas. StradaOS Link también es gratis y sin anuncios, pero por ahora de código cerrado.
>
> Descárguenlo solo de los enlaces oficiales (hay una página vendiéndolo y es gratis):
> - GitHub (los dos APK): https://github.com/lordnordic-debug/StradaOS
> - Página: https://lordnordic-debug.github.io/StradaOS
> - Si les sirve: https://ko-fi.com/stradaos
>
> Cuéntenme marca, modelo y versión real de Android de su pantalla (Ajustes → Acerca de en StradaOS) y les digo si les sirve.

---

## X / Twitter — hilo de 5 tuits, una imagen por tuit

Una sola imagen 16:9 por tuit se ve completa en X, sin recortes. Publica el tuit 1 y responde a ese mismo tuit con el 2, al 2 con el 3, y así.

### Inglés
1 (en-1):
> What if your cheap Chinese car screen could show your phone? 📱➡️🚗
>
> No cable. No adapter. No mobile data.
>
> StradaOS 2.44 is out with StradaOS Link, free 👇
2 (en-2):
> How it works:
> 1. Install StradaOS Link on your phone
> 2. Connect the car screen to your phone's hotspot
> 3. Slide "Get started"
>
> Google Maps, Waze or your music show up in a panel on top of StradaOS.
3 (en-3):
> Portrait or landscape, the panel follows your phone, with weather, speed and shortcuts alongside.
4 (en-4):
> Full screen with one tap.
>
> On my Picanto's head unit (Android 4.2 inside): 30/30 fps, ~70 ms delay. It took 10 test rounds in the car with Claude Code to get there.
5 (en-5):
> Free, no ads, no root. View-only for now: touch control is next.
>
> Download only from the official links:
> github.com/lordnordic-debug/StradaOS
> lordnordic-debug.github.io/StradaOS
> ☕ ko-fi.com/stradaos

### Español
1 (es-1):
> ¿Y si la pantalla china de tu carro mostrara tu celular? 📱➡️🚗
>
> Sin cable. Sin adaptador. Sin gastar datos.
>
> Ya salió StradaOS 2.44 con StradaOS Link, gratis 👇
2 (es-2):
> Así funciona:
> 1. Instala StradaOS Link en el celular
> 2. Conecta la pantalla del carro al punto de acceso del celular
> 3. Desliza «Comenzar»
>
> Google Maps, Waze o tu música salen en un panel encima de StradaOS.
3 (es-3):
> En vertical u horizontal, el panel sigue a tu celular, con el clima, la velocidad y tus accesos al lado.
4 (es-4):
> Pantalla completa con un toque.
>
> En la pantalla de mi Picanto (Android 4.2 por dentro): 30/30 fps y unos 70 ms de demora. Costó 10 rondas de pruebas en el carro con Claude Code 🇨🇴
5 (es-5):
> Gratis, sin anuncios, sin root. Por ahora solo se ve: el control táctil viene después.
>
> Descárgalo solo de los enlaces oficiales:
> github.com/lordnordic-debug/StradaOS
> lordnordic-debug.github.io/StradaOS
> ☕ ko-fi.com/stradaos

---

## Horarios sugeridos (hora de Colombia)

| Red | Mejor momento |
|---|---|
| Reddit inglés + X inglés | Martes a jueves, 7–10 a. m. |
| Facebook + Reddit español + X español | Martes a jueves, 7–9 p. m. |

En Reddit, quédate la primera hora contestando comentarios: es lo que más empuja el post. No publiques todo el mismo día en el mismo grupo para que no lo marquen como spam.
