# Notas para cuando StradaOS salga a producción en Google Play

Pedido de Andrés (14 dic. 2026): en la versión que salga junto con el lanzamiento en Google Play, recordarles a quienes
compraron temas en Ko-fi, **como algo importante y paso a paso**, cómo pasarse a Play sin perder sus temas. La misma
explicación está en las preguntas frecuentes de stradaos.org (`site/index.html` t261/t262 en 6 idiomas y
`site/preguntas.html` en español e inglés).

Cómo funciona por dentro (por qué los pasos sirven):
- La versión de Play reconoce las licencias de Ko-fi guardadas en la pantalla (`Main`: `Lic.has(...) || Pay.owns(...)`).
  Lo que no tiene es dónde escribir un código STRD (Play no deja dirigir a otros pagos).
- Mismo paquete (`com.stradaos.launcher`) y misma llave (subida a Play App Signing): Play se instala ENCIMA de la de
  GitHub y se conserva todo. Play solo la reemplaza cuando tiene una versión más nueva que la instalada.
- La copia de seguridad (Ajustes → Sistema → Copia de seguridad) guarda `lic_records`; la licencia vale en la misma
  pantalla porque el ID sale del ANDROID_ID (en Android 8+ depende de la llave, que es la misma). Si la pantalla no
  tiene ANDROID_ID propio (usa `lic_seed`, que no va en la copia), la licencia no vuelve: ahí va el código de Play.
- Quien ya lo perdió: código promocional de Play Console (Monetizar → Códigos promocionales, hasta 500 por trimestre en
  productos de compra única), uno por tema pagado en Ko-fi. Se canjea en Google Play y la app lo toma con
  «Restaurar compras de Google Play» (Pay.refresh al abrir).
- **Antes del lanzamiento, probar la forma 1 de punta a punta** (APK de GitHub instalado → actualizar desde Play con una
  versión más nueva) en el S23 Ultra.
- En la ficha y las notas de **Play** no se nombra Ko-fi (reglas de pagos de Play); en las de **GitHub** sí.

## 0. Qué hacer cuando llegue el correo de Google aprobando producción (en orden)

1. **Antes de lanzar:** probar en el S23 Ultra la forma 1 (StradaOS de GitHub → actualizar desde Play sin perder temas ni ajustes).
2. **Imágenes nuevas de la ficha (borrador desde el 22 dic. 2026, español e inglés):** Play Console → StradaOS → Ficha de
   Play Store predeterminada → comprobar que siguen las 8 capturas y el gráfico de funciones en los dos idiomas → **Siguiente** →
   revisar y guardar. En la etiqueta de IA: sí hay imágenes creadas con IA (los interiores de carro). Si el borrador se
   perdió, los archivos están en `docs/play/strada/`.
3. **Versión de producción de StradaOS:** el .aab más reciente, con las notas de la sección 2.
4. **Descripción general de la publicación → enviar los cambios a revisión** (la ficha y la versión juntas).
5. **StradaOS Link:** su aprobación llega aparte; crear también su versión de producción.
6. No encender `prueba.json` sin revisar antes Anuncios y Seguridad de los datos en Play.

## 1. Notas de GitHub (changelog de esa versión: aviso de la app y Release) — van PRIMERO, antes de las novedades

```markdown
> **⚠️ Importante si compraste un tema en Ko-fi y te quieres pasar a la versión de Google Play.** StradaOS ya está en Google Play y tus temas no se pierden si lo haces así:
>
> **Forma 1, sin desinstalar (la más fácil):** cuando Google Play tenga una versión más nueva que la tuya, busca StradaOS en Google Play en la pantalla y toca **Actualizar**. Se instala encima y conservas tus temas y tus ajustes.
>
> **Forma 2, si prefieres desinstalar:**
> 1. En la versión que tienes ahora: **Ajustes → Sistema → Copia de seguridad → Guardar una copia** (en la pantalla o en una USB).
> 2. Desinstala StradaOS.
> 3. Instálalo desde Google Play en la misma pantalla.
> 4. **Ajustes → Sistema → Copia de seguridad → Restaurar una copia** y elige el archivo. En la misma pantalla tus temas también vuelven; si falta alguno, escríbenos.
>
> **¿Ya desinstalaste sin copia o cambiaste de pantalla?** Escríbenos con el nombre o el correo de tu donación en Ko-fi y te enviamos gratis un código de Google Play para tu tema: lo canjeas en Google Play (tu foto → Pagos y suscripciones → Canjear código) y en StradaOS tocas **Ajustes → Personalización → Restaurar compras de Google Play**.
>
> Si te quedas con la versión de GitHub, no tienes que hacer nada: todo sigue igual.

(English)

> **⚠️ Important if you bought a theme on Ko-fi and want to switch to the Google Play version.** StradaOS is now on Google Play, and you won't lose your themes if you do it like this:
>
> **Option 1, without uninstalling (the easiest):** when Google Play has a newer version than yours, find StradaOS in Google Play on the screen and tap **Update**. It installs over yours and you keep your themes and settings.
>
> **Option 2, if you'd rather uninstall:**
> 1. In the version you have now: **Settings → System → Backup → Save a backup** (on the screen or on a USB drive).
> 2. Uninstall StradaOS.
> 3. Install it from Google Play on the same screen.
> 4. **Settings → System → Backup → Restore a backup** and pick the file. On the same screen your themes come back too; if one is missing, write to us.
>
> **Already uninstalled without a backup, or changed screens?** Write to us with the name or email of your Ko-fi donation and we'll send you a free Google Play code for your theme: redeem it in Google Play (your photo → Payments & subscriptions → Redeem code) and in StradaOS tap **Settings → Personalization → Restore Google Play purchases**.
>
> If you stay on the GitHub version, you don't need to do anything: everything stays the same.
```

## 2. Notas de Google Play (máx. 500 caracteres cada una; sin nombrar Ko-fi)

```
<es-419>
¡StradaOS llega a Google Play! Importante si ya tenías StradaOS con temas desbloqueados:
1. No desinstales: actualiza desde Google Play y conservas tus temas y ajustes.
2. Si vas a desinstalar, antes guarda una copia en Ajustes → Sistema → Copia de seguridad; instala desde Play y restáurala.
3. ¿Ya los perdiste? Escríbenos y te damos un código de Google Play gratis.
Paso a paso: stradaos.org/preguntas.html
</es-419>
<en-US>
StradaOS is now on Google Play! Important if you already had StradaOS with unlocked themes:
1. Don't uninstall: update from Google Play and keep your themes and settings.
2. If you uninstall, first save a backup in Settings → System → Backup; install from Play and restore it.
3. Already lost them? Write to us and we'll give you a free Google Play code.
Step by step: stradaos.org/preguntas.html
</en-US>
```
