# Servicio de reportes

Recibe lo que manda «Enviar reporte» de la app y la página https://stradaos.org/reporte/ y lo guarda en el repositorio **privado** `lordnordic-debug/StradaOS-reportes`: un issue por reporte y los archivos en un Release por mes.

## Instalarlo (una sola vez, lo hace Andrés)
1. Crear el repositorio `StradaOS-reportes`: **Private** y con «Add a README file» marcado.
2. Crear una llave en GitHub → Settings → Developer settings → Personal access tokens → **Fine-grained tokens**: solo ese repositorio, con permisos **Contents: Read and write** e **Issues: Read and write**.
3. Guardarla en StradaOS → Settings → Secrets and variables → Actions → New repository secret, con el nombre `REPORTES_TOKEN`. No pegarla en ningún chat.
4. Lanzar el workflow «Servicio de reportes (Cloudflare)».
5. Encenderlo en la app: `"reportes": "https://stradaos-reportes.stradaoslauncher.workers.dev"` en `prueba.json`. Con `""` se apaga.

## Responder
Un comentario en el issue que empiece por `RESPUESTA:` es lo que ve la persona al consultar su número en la página. Al cerrar el issue, su reporte sale como «resuelto».

## Privacidad
No se guarda la ubicación ni la IP. Los archivos se borran a los 12 meses. Nada de un reporte se copia al repositorio público con datos de la persona.
