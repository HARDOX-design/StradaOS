# Videos de TikTok en inglés

Cada video es un archivo `NN.json` (guion, tomas, títulos y portada). `hacer.py` lo convierte en un MP4 vertical de 1080×1920 con voz, subtítulos palabra por palabra, música propia y cierre animado. `portada.py` saca la portada.

```
bash preparar.sh          # una vez por entorno
python3 hacer.py 04       # video + hoja de cuadros en $TRABAJO/04/hoja.jpg
python3 portada.py 04     # portada JPG
```

Rutas (variables de entorno): `CLIPS` (carpeta de tomas), `TRABAJO` (salida), `TTS` (voz).

## Campos de `NN.json`
- `salida`: nombre del MP4. `bpm`, `acordes`, `semilla`: música. `vel`: velocidad de la voz (1.08). `cola`: segundos al final.
- `frases`: `voz` (lo que se dice; «Strada O S» para que se pronuncie bien), `texto` (lo que se lee, si cambia), `pausa`, `sin: 1` (sin subtítulo, para el cierre).
- `tomas`: `clip` (nombre sin .mp4) o `fin`; `de` (segundo inicial), `vel`, `frase` (índice en que entra), `mas` (0 a 1, dentro de la frase), `zoom` [inicio, fin], `c` [x, y] del encuadre, `golpe: 1` (golpe de sonido), `tapar` [[x, y, ancho, alto, px por segundo en y]].
- `titulos`: [inicio, fin, "LÍNEA 1\\NLÍNEA 2"]. `notas`: [frase inicial, frase final, texto pequeño].
- `portada`: `clip`, `t`, `lineas`, `zoom`, `c`, `y`, `tam`, `tapar`, `marca`.

## Receta que funciona
1. Gancho en el primer segundo: ahorrar dinero, el celular en la pantalla o elegir un tema.
2. Pantalla real con la mano señalando. Antes (menú de fábrica) y después.
3. De 15 a 22 segundos, una sola idea por video, una frase por toma.
4. Cierre: «Search StradaOS on Google Play».

## Reglas
- Solo afirmar lo que diga `README.en.md`. Avisar qué temas son de pago.
- Tapar nombre, ciudad, calles y notificaciones. Nada de caras ni videos de terceros reconocibles.
- Nunca mostrar video en la pantalla con el carro en movimiento.
- Marcar «Your brand» y «AI-generated content» al publicar.
- No usar una persona inventada que recomiende la app.

## Cómo grabar
- Celular vertical, 4K a 60 fps, HDR apagado, bloqueo de exposición sobre la pantalla del carro.
- Tomas de 6 a 10 segundos, una acción por toma. Un segundo quieto al empezar y otro al terminar.
- La pantalla del carro en la mitad superior del cuadro: el tercio de abajo es para los subtítulos.
- StradaOS en inglés, saludo sin nombre, mapa lejos de casa y «No molestar» activado.
- Estacionado para todo lo que sea tocar la pantalla. En marcha, graba el copiloto.

## Lista de tomas pendientes
1. Menú de fábrica → abrir StradaOS, sin cortar (en inglés).
2. Cambiar de tema tres veces seguidas desde Ajustes.
3. Google Maps en el celular, transmitido y controlado desde la pantalla del carro.
4. Dos apps a la vez: mapa y música, intercambiando las tarjetas.
5. Navegación con aviso de límite de velocidad (graba el copiloto).
6. Mapa sin internet: activar modo avión y mover el mapa.
7. Escribir en Google Play «StradaOS» e instalarla en la pantalla.
8. Tablet montada en el tablero con StradaOS.

## Tomas ya revisadas (`Vídeos reales - Picanto`)
| Clip | Contenido |
|---|---|
| 20261105_101048 / 101115 | Menú de fábrica con dedo / mismo encuadre con StradaOS clásico claro |
| 20261114_101520 | Tocar el aceite y ver el diálogo |
| 20261123_174039 / 174300 | Pantalla encendiendo / Faro de noche |
| 20261130_181602 | Aurora de noche en marcha |
| 20261203_130531 / 130606 | Girar la llave / animación de bienvenida (muestra un nombre) |
| 20261203_131405 | Cobalto de día en marcha |
| 20261205_180107 / 180156 | Mirage Glass / intercambiar tarjetas con el dedo |
| 20261205_180530 / 180800 / 180911 | Punto de acceso / abrir StradaOS Link / empezar a transmitir |
| 20261205_181742 / 181752 / 181821 | Celular reflejado / controlado con el dedo / girado (videos de terceros a la vista) |
| 20261223_112849 | Arco claro en marcha |
| 20261228_171658 / 171822 / 172002 / 172740 | Halo / Sport Cockpit / clásico oscuro / atardecer |

## Hechos
| N.º | Idea | Basado en |
|---|---|---|
| 01 | Don't buy a new car screen yet | 85,8 mil vistas en español |
| 02 | Control your phone from your car's screen | 75,1 mil |
| 03 | Pick your theme | 33,2 mil |
