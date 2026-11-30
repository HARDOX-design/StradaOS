# Revisión de Ajustes y Personalización (30 nov. 2026, antes del Bloque 28)

Revisado en el código de la 2.41.0 (`main` 47e23ec). **Solo revisión: no se cambió código.** Las imágenes «propuesta» son maquetas (HTML) y montajes sobre las capturas oficiales de la página; no salen de la app.

## 1. Qué opción sirve en cada tema

![Tabla tema × opción](revision-ajustes/tabla.webp)

Causa: las opciones de Ajustes → Pantalla de inicio y Barra de apps se hicieron para el diseño clásico (`layoutColumns`, `buildCarCard`, `buildAudioCard`, `buildDock`). Cada tema premium arma su pantalla con su propio código (`buildPremiumHeader`, `buildCobalto`, `buildFaro`, `buildCarbono`, `buildCards`, `buildCockpit`) y solo lee algunas. Ajustes muestra todas siempre.

Lo que se ve y no hace nada (✗):
- **Aurora y Cobalto:** lado del reproductor, ocultar el reproductor, ocultar el vehículo (las tres tarjetas son fijas), nombres de los botones.
- **Faro, Carbono, Premium Cards y Sport Cockpit:** botón del navegador (tamaño y lado: se navega con «Ir a…»), «Mantenimiento en el inicio» (tienen su propia tarjeta de mantenimientos).
- **Faro y Carbono:** lado del reproductor, nombres de los botones.
- **Premium Cards:** lado del reproductor (#91).
- **Todos los premium:** «Compacta» y «Lateral» en Barra de apps (el código las apaga con `if (premium) { sideDock = false; compactDock = false; }`).
- **A medias (◐):** «Muy grande» y «Enorme» se ven como «Grande» en Aurora, Cobalto, Faro y Carbono; en Sport Cockpit «Velocidad y servicio» solo atenúa el velocímetro.

Lo que ya existe pero está escondido: el lado de la barra de Premium Cards (Abajo / Izquierda / Derecha) y el de Sport Cockpit están en **Pantalla de inicio → Tema premium**, no en Barra de apps. Por eso el autor de #91 no lo encontró en Cards.

### Propuesta
Una función `themeHas(opción)` (en `Prem`) que diga, para el tema puesto, si cada opción aplica. Ajustes:
- **atenúa** la fila (no se puede tocar) y explica por qué en una línea («En Carbono el reproductor va sobre el mapa»); las sub-opciones de una fila atenuada no se muestran;
- pone arriba un aviso «Tema en uso: X · Las opciones atenuadas no cambian nada con este tema» con el botón «Cambiar tema»;
- en las listas cortas quita lo que no existe (en un tema premium, Barra de botones = Visible | Oculta).

Alternativa: esconder las filas en vez de atenuarlas (Ajustes más corto, pero quien cambia de tema no sabe que la opción existe).

![Pantalla de inicio con Carbono](revision-ajustes/inicio.webp)

## 2. Issue #91 (a808designs-cell, Android 10, volante a la derecha)

**Carbono, barra a la derecha.** Hoy la barra va solo a la izquierda en horizontal (`carbMetrics`: `cbDockX = m`). Nuevo ajuste `carb_dock` = left | right: con «Derecha» el vehículo y el mapa se corren a la izquierda y la píldora va al borde derecho. En vertical sigue abajo. Trabajo chico.

![Carbono con la barra a la derecha](revision-ajustes/carbono.webp)

**Premium Cards, barra a los costados.** Ya existe (`cards_dock`): se pasa a Barra de apps → «Lado de la barra», donde uno la busca. Mientras sale, la respuesta al usuario puede decirle dónde está hoy.

**Premium Cards, reproductor a la derecha.** Nuevo `cards_player` = left | right, que usa la misma fila «Reproductor de música» de Tarjetas (hoy se ve y no hace nada en Cards). Con «Derecha», la columna de la hora, el clima y el mantenimiento pasa a la izquierda y el reproductor a la derecha; se esconde deslizándolo hacia la derecha y la pestaña para traerlo queda en el borde derecho del mapa. Hay que agregar a `LiveMapView` el recorte por la derecha (hoy `setLeftInset`) con su animación. Trabajo mediano: toca el mapa, así que va con regresión completa y prueba en el Picanto.

![Premium Cards con el reproductor a la derecha](revision-ajustes/cards.webp)

![Barra de apps con Carbono: lado de la barra](revision-ajustes/barra.webp)

Se puede agregar después (no lo pidió nadie): lado del reproductor en Aurora, Cobalto y Carbono; ocultar el reproductor o el vehículo en Aurora y Cobalto; Faro en espejo.

## 3. Personalización

Hoy: «Temas gratis» (4 tarjetas, 2 por fila) y debajo «Temas premium», una tarjeta a lo ancho por tema con dos miniaturas grandes (oscuro y claro). Con 6 temas premium la página es muy larga.

Propuesta:
- Pestañas **Gratis · 4 | Premium · 6** arriba; Horizontal | Vertical a la derecha, en la misma fila. Se abre en la pestaña del tema en uso.
- **2 por fila** también en premium, con **una sola miniatura** (la del modo en que está la pantalla) y un selector chiquito Oscuro | Claro encima para ver la otra.
- Descripción en 2 líneas y «Ver más» (abre la descripción completa); botón Aplicar / Desbloquear / Quitar.
- Aurora y Cobalto van en Premium con la etiqueta «Gratis», como hoy. En vertical, los gratis siguen 4 por fila (sus miniaturas son altas) y los premium pasan a 2 por fila.

![Personalización con pestañas](revision-ajustes/personalizacion.webp)

## 4. Organización de Ajustes

![Organización de Ajustes](revision-ajustes/organizacion.webp)

- Grupos en la barra lateral: **Pantalla** (Personalización, Apariencia, Pantalla de inicio, Barra de apps) · **Tu carro** (Tu vehículo, Mantenimientos, Mapa y clima, Música, Conexión) · **StradaOS** (Sistema, Acerca de).
- Personalización suma **«Ajustes de este tema»** (color del carro, intensidad del mapa, lado de la barra y del reproductor del tema), que hoy está en Pantalla de inicio → Tema premium.
- Pantalla de inicio se queda con Tarjetas, Barra de arriba y Diseño. Los botones del mapa (conexión, navegador, velocímetro sobre el mapa) van a Mapa y clima; Pantalla en reposo y Pantalla completa, a Sistema.
- Barra de apps recibe «Íconos de la barra» y el pack de íconos (hoy en Apariencia) y el lado de la barra para todos los temas.
- En vertical las pestañas de arriba siguen el mismo orden (sin títulos de grupo).
- Los números de categoría (`C_*`) no cambian: los usan los ganchos `ajustes:N`. Hay que ajustar los pasos de `regresion.sh` que esperan cada opción en su página.

## Orden sugerido (cuando Andrés apruebe)
1. **A — opciones según el tema** (`themeHas`, atenuar, aviso) + lado de la barra en Barra de apps (Cards/Cockpit/Carbono) + **Carbono a la derecha**. Riesgo bajo.
2. **B — Cards con reproductor a la derecha** (recorte del mapa por la derecha). Riesgo medio.
3. **C — Personalización con pestañas y 2 por fila.**
4. **D — reorganización de Ajustes** (mover filas, grupos, regresión).

A y B cierran #91. C y D cambian dónde está cada cosa: conviene en la misma versión para no mover dos veces a los usuarios.
