# Katya AI Mobile

Aplicación Android nativa en Kotlin + Jetpack Compose.

## Estado actual

Versión inicial **0.1.0**:
- Interfaz móvil en español.
- Entrada de texto.
- Dictado mediante el reconocedor de voz disponible en Android.
- Lectura de respuestas mediante Text-to-Speech del dispositivo.
- Apertura de búsquedas web en el navegador.
- Mensajes transparentes cuando una función todavía no está conectada.

## Compilar el APK

Cada cambio enviado a la rama `main` inicia el flujo **Android APK** en GitHub Actions.

1. Abrí la pestaña **Actions** del repositorio.
2. Elegí la ejecución más reciente de **Android APK**.
3. Esperá a que termine el trabajo **Build debug APK**.
4. Descargá el artefacto `katya-ai-mobile-debug`.

El APK de esta etapa es una compilación de depuración para pruebas, no una versión de publicación.

## Próximas etapas

1. Conectar el servicio de IA mediante un backend seguro.
2. Añadir historial y memoria local.
3. Incorporar permisos y controles de Android de forma gradual.
4. Diseñar automatizaciones con confirmación para acciones sensibles.

No guardar claves API, contraseñas ni datos privados en el repositorio.
