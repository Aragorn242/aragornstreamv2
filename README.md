# Aragorn Streaming

Proyecto web empaquetado como aplicación Android con Capacitor. Incluye un plugin nativo
para capturar la pantalla del teléfono mediante MediaProjection.

## Generar el APK

1. Subí el contenido completo de este ZIP a la raíz de tu repositorio de GitHub.
2. Usá la rama `main` o `master`.
3. Abrí **Actions → Compilar APK** y ejecutá **Run workflow**, o hacé un push.
4. Cuando termine correctamente, descargá el artefacto **aragorn-streaming-apk**.
5. Dentro del artefacto encontrarás `app-debug.apk`.

## Estructura

- `www/index.html`: aplicación web completa.
- `native/`: clases Java de Android.
- `scripts/setup_android.py`: instala el plugin nativo y configura permisos/dependencias.
- `.github/workflows/build-apk.yml`: workflow de compilación.

## Importante

- El APK generado es de depuración (`debug`), pensado para pruebas.
- Android solicitará autorización del usuario cada vez que se inicie la captura de pantalla.
- El permiso de micrófono también debe concederse desde Android cuando la aplicación lo solicite.
- El código actual de captura transmite video de pantalla; no captura el audio interno del sistema.
- La compilación no garantiza por sí sola que la comunicación entre dispositivos funcione: eso también depende de la lógica web y de sus servicios de señalización/conexión.
