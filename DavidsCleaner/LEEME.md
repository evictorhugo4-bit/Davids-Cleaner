# David's Cleaner 2.0 — el limpiador de David

Limpiador para Android al estilo SD Maid, simple y en español.

## Herramientas
| | Herramienta | Qué hace |
|---|---|---|
| 🧹 | Limpiador del sistema | Temporales, .log, miniaturas, papeleras olvidadas, APKs, carpetas vacías, archivos grandes |
| 👻 | Restos de apps | Carpetas que dejaron apps desinstaladas (Android/data, obb, media y sueltas) |
| 📦 | Caché de apps | Mide la caché de cada app y la vacía sola usando accesibilidad (como SD Maid) |
| 👯 | Duplicados | Archivos idénticos byte a byte; deja el más antiguo como original |
| 📊 | Analizador | Navegás carpetas ordenadas por tamaño; mantené apretado para borrar |
| 📱 | Administrar apps | Lista con tamaño, buscar, abrir, ajustes, desinstalar |
| ⏰ | Programador | Limpieza automática diaria con notificación |
| ⚡ | Liberar RAM | Cierra procesos en segundo plano |

En cada resultado podés tocar un grupo para ver y elegir los archivos uno por uno.

## Permisos que pide (solo cuando hacen falta)
- **Acceso a todos los archivos**: para analizar el almacenamiento.
- **Acceso a datos de uso**: para medir la caché y el tamaño de las apps.
- **Accesibilidad**: para vaciar la caché de otras apps. En Android 13+ primero hay que ir a
  Ajustes › Aplicaciones › David's Cleaner › ⋮ › "Permitir configuración restringida".

## Firma
El APK se firma con `app/davids.jks`, siempre la misma clave, así las versiones nuevas se instalan encima
de las anteriores. No borres ese archivo.

## Compilar
GitHub › pestaña Actions › bajar **DavidsCleaner-APK** cuando termina con ✅.
