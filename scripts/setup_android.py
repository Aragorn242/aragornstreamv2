"""Configura el plugin nativo de captura de pantalla después de `npx cap add android`."""
from pathlib import Path
import re
import shutil

PACKAGE = "com.aragorn.streaming"
ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "android" / "app"
JAVA_DEST = APP / "src/main/java" / PACKAGE.replace(".", "/")
NATIVE = ROOT / "native"

required = ("MainActivity.java", "ScreenSharePlugin.java", "ScreenShareService.java")
for filename in required:
    source = NATIVE / filename
    if not source.is_file():
        raise SystemExit(f"Falta el archivo nativo: {source}")
    source_text = source.read_text(encoding="utf-8")
    if not re.search(r"^\s*package\s+" + re.escape(PACKAGE) + r"\s*;", source_text, re.M):
        raise SystemExit(f"{filename} debe declarar package {PACKAGE};")

JAVA_DEST.mkdir(parents=True, exist_ok=True)
for filename in required:
    shutil.copy2(NATIVE / filename, JAVA_DEST / filename)

# AndroidManifest: añadir permisos y servicio sin borrar la configuración de Capacitor.
manifest = APP / "src/main/AndroidManifest.xml"
if not manifest.is_file():
    raise SystemExit(f"No se encontró {manifest}")
text = manifest.read_text(encoding="utf-8")
permissions = [
    "INTERNET",
    "RECORD_AUDIO",
    "MODIFY_AUDIO_SETTINGS",
    "FOREGROUND_SERVICE",
    "FOREGROUND_SERVICE_MEDIA_PROJECTION",
    "POST_NOTIFICATIONS",
]
for permission in permissions:
    needle = f'android.permission.{permission}'
    if needle not in text:
        text = text.replace(
            "<application",
            f'    <uses-permission android:name="android.permission.{permission}" />\n    <application',
            1,
        )

if "android:usesCleartextTraffic=" not in text:
    text = text.replace(
        "<application",
        '<application android:usesCleartextTraffic="true"',
        1,
    )

if "android:name=\".ScreenShareService\"" not in text:
    service = (
        '        <service android:name=".ScreenShareService" '
        'android:foregroundServiceType="mediaProjection" '
        'android:exported="false" />\n'
    )
    text = text.replace("</application>", service + "    </application>", 1)

manifest.write_text(text, encoding="utf-8")

# Agregar la dependencia WebSocket requerida por ScreenShareService.
gradle = APP / "build.gradle"
if not gradle.is_file():
    raise SystemExit(f"No se encontró {gradle}")
gradle_text = gradle.read_text(encoding="utf-8")
if "org.java-websocket:Java-WebSocket" not in gradle_text:
    gradle_text, count = re.subn(
        r"dependencies\s*\{",
        'dependencies {\n    implementation "org.java-websocket:Java-WebSocket:1.5.7"',
        gradle_text,
        count=1,
    )
    if count != 1:
        raise SystemExit("No se encontró el bloque dependencies en android/app/build.gradle")
gradle.write_text(gradle_text, encoding="utf-8")

print("Plugin ScreenShare copiado, permisos y servicio configurados.")
