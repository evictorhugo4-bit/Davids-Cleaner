# David's Cleaner — el limpiador de David

App de limpieza para Android estilo CCleaner, simple y en español.

## Qué hace
- **Pantalla principal:** medidor animado de almacenamiento usado + barra de RAM.
- **ANALIZAR:** busca basura y la agrupa por categorías con casillas:
  caché, miniaturas de fotos, temporales/.log, APKs descargados, carpetas vacías
  y archivos grandes (+100 MB, desmarcados por defecto).
- **LIMPIAR:** pide confirmación y muestra cuánto liberaste.
- **LIBERAR RAM:** cierra procesos en segundo plano de otras apps.

Límite de Android: ninguna app puede borrar la caché *interna* de otras apps (desde Android 6) sin root.

## Cómo sacar el APK

### Opción A — GitHub (sin instalar nada)
1. Creá un repositorio nuevo en github.com y subí todo el contenido de esta carpeta
   (incluida la carpeta oculta `.github`).
2. Andá a la pestaña **Actions**: se compila solo (unos 3–5 minutos).
3. Entrá a la ejecución terminada y bajá **DavidsCleaner-APK** (viene en un .zip con el APK adentro).

### Opción B — Android Studio
1. Abrí Android Studio › **Open** › elegí la carpeta `DavidsCleaner`.
2. Esperá que sincronice (si te ofrece crear/usar el Gradle Wrapper, aceptá).
3. Menú **Build › Build App Bundle(s) / APK(s) › Build APK(s)**.
4. El APK queda en `app/build/outputs/apk/`.

## Instalar en el teléfono
Pasá el APK al teléfono, abrilo y permití "instalar apps de origen desconocido".
La primera vez que toques ANALIZAR te va a pedir el permiso **Acceso a todos los archivos**.
