# Privacidad

StradaOS **no tiene cuentas, anuncios, rastreadores ni analíticas**, y no envía tus datos a servidores propios.

> La política completa de StradaOS y StradaOS Link (versión de Google Play y de GitHub, en español e inglés) está en **https://stradaos.org/privacidad.html**. Contacto: stradaoslauncher@gmail.com.

## Qué usa y para qué

| Dato | Para qué | ¿Sale del equipo? |
|---|---|---|
| Ubicación (GPS) | Velocímetro, mapa, clima y, si lo activas, el recordatorio de cambio de aceite (solo se guarda en el equipo la distancia recorrida, no los lugares) | Para el mapa, los servidores de mapas reciben qué zona descargar, como en cualquier mapa web. Para el límite de velocidad y las alertas de vía, los servidores Overpass de OpenStreetMap reciben qué zona de calles descargar (se guarda en el equipo para no volver a pedirla). Para el clima, la latitud y longitud aproximadas se envían a [Open-Meteo](https://open-meteo.com) y, si el equipo no sabe el nombre de la ciudad, a [BigDataCloud](https://www.bigdatacloud.com). |
| Destinos que buscas (navegación, opcional) | Encontrar el lugar y la ruta | Sí: el texto que escribes va a Photon (Komoot) y Nominatim (OpenStreetMap); el origen y el destino de la ruta, a OSRM / routing.openstreetmap.de, y a TomTom solo si escribes tu propia clave. La posición también va a Photon para el nombre de la calle. |
| Compras de temas (versión de Google Play) | Desbloquear los temas de pago | El pago lo procesa Google Play; StradaOS solo recibe la confirmación de qué tema compraste. |
| Pista en reproducción | Mostrar la canción en el reproductor | No, salvo que actives *Ajustes → Música → Buscar carátulas en internet*: entonces, si una canción llega sin carátula, su título y artista se envían a [MusicBrainz](https://musicbrainz.org) y, si ahí no está, a iTunes (Apple) para encontrar la portada. |
| Foto del vehículo | Mostrarla en la pantalla de inicio | No. Se procesa y se guarda en el equipo. |
| Lista de apps instaladas | Accesos directos y cajón de apps | No. |
| Datos del motor (OBD-II), VIN y códigos de falla | Pantalla «Vehículo» y alertas por voz, si conectas un escáner | No, salvo que configures una IA: entonces, al explicar un código, se envían a tu proveedor (Anthropic, OpenAI, Google Gemini, Groq, OpenRouter u otro compatible, con tu propia API key) el código, el vehículo que escribiste y los datos del motor de ese momento. El VIN solo se envía si lo activas en *⚙ → Inteligencia artificial*. Nunca la ubicación. Las respuestas se guardan en el equipo. |
| Reporte de un problema (opcional) | Arreglar lo que no funciona en tu pantalla | Solo si tocas *Enviar reporte* (versión de GitHub) o usas https://stradaos.org/reporte/. Lleva el diagnóstico sin tu ubicación, el modelo de la pantalla, lo que escribas y, si es de música, las apps de fábrica de Bluetooth, música y radio. Pasa por Cloudflare y queda en un repositorio privado de GitHub; los archivos y lo que escribiste se borran a los 12 meses. |

## Conexiones de red

- **Mapas:** OpenStreetMap (servidores comunitarios), OpenTopoMap y Esri.
- **Clima:** Open-Meteo (y BigDataCloud para el nombre de la ciudad).
- **Mapa sin conexión:** solo si eliges *Descargar un mapa*, el archivo del país se baja de `download.mapsforge.org`. Después el mapa se dibuja en el equipo, sin conexión.
- **IA para códigos de falla (opcional):** solo si pones tu API key en *Vehículo → ⚙ → Inteligencia artificial*: `api.anthropic.com` o la dirección que escribas.
- **Carátulas (opcional):** solo si activas *Buscar carátulas en internet*: `musicbrainz.org` (título y artista) y `coverartarchive.org` / `archive.org` (la imagen); si ahí no está, `itunes.apple.com` (título y artista) y `mzstatic.com` (la imagen), y si tampoco, `api.deezer.com` (título y artista) y `dzcdn.net` (la imagen). Las carátulas se guardan en el equipo. En Android 4.x, si la pantalla no logra la conexión segura con esos servidores, esa consulta se repite sin cifrar (http): viajan los mismos datos, el título y el artista o la imagen.
- **Pantalla del celular (opcional, StradaOS Link):** solo si la enciendes en *Ajustes → Conexión*. StradaOS avisa en la red local (Wi-Fi) que está ahí y recibe el video de la pantalla del celular que tú conectas con la app StradaOS Link. Todo queda dentro de tu red: no pasa por internet ni por servidores, y no se guarda nada.
- **Rutas y búsqueda de destinos:** Photon (Komoot), Nominatim, OSRM y routing.openstreetmap.de; TomTom solo con tu propia clave.
- **Actualizaciones (solo versión de GitHub):** GitHub (`api.github.com`, `raw.githubusercontent.com`) y jsDelivr, para saber si hay una versión nueva. Se puede desactivar en *Ajustes → Acerca de*.

## Permisos

- **Accesibilidad** («Carátula de Android Auto», solo versión de GitHub): solo escucha las notificaciones de Open Headunit para leer la carátula. Es opcional.
- **Acceso a notificaciones** (Android 5+): solo para leer la canción que suena. Es opcional.
- **Almacenamiento:** solo para buscar o guardar el archivo del mapa sin conexión (`Download/StradaOS`). Es opcional.

El diagnóstico de *Ajustes → Sistema → Exportar diagnóstico* se guarda en la memoria del equipo y solo lo compartes tú, si quieres.
