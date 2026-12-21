# Katya Mini Android — plan de construcción

> Workspace de desarrollo aislado en la rama `katya-mini-android` de `Katya-AI-Mobile`.
> Esta rama NO modifica `main` ni el proyecto Cory Companion.

## Objetivo

Construir Katya Mini como una aplicación Android nativa instalable (APK), con personaje chibi flotante, cerebro remoto y ejecución local de acciones autorizadas.

Windows queda fuera de alcance por ahora. La experiencia web `katya-mini-0.2.html` es una referencia visual y de comportamiento, no código Android listo para producción.

## Principios

1. Menos promesas, más funciones verificadas.
2. No introducir permisos hasta que una función concreta los necesite.
3. No incluir API keys, contraseñas ni secretos en el APK o Git.
4. No ejecutar código arbitrario recibido del servidor: solo acciones estructuradas y permitidas.
5. Confirmar localmente las acciones sensibles; registrar solicitud, decisión, ejecución y resultado.
6. Mantener el personaje, el chat, el motor de acciones y los permisos como módulos separados.
7. Cada hito debe compilar y tener pruebas antes de ampliar el alcance.
8. No cambiar la rama `main` durante esta fase.

## Arquitectura objetivo

- `app`: actividad principal, navegación y ciclo de vida.
- `core/models`: modelos de órdenes, resultados y estados.
- `core/brain`: cliente HTTP hacia Katya Brain; sin secretos de proveedor.
- `core/safety`: políticas, confirmaciones, límites y registro de acciones.
- `feature/character`: render del chibi, animaciones, sonido y movimiento.
- `feature/overlay`: servicio flotante y controles explícitos del usuario.
- `feature/voice`: dictado y reproducción; escucha en segundo plano queda sujeta a las restricciones de Android.
- `feature/device`: acciones locales permitidas, empezando por volumen y apertura de apps.
- `feature/notifications`: listener opcional, consentimiento explícito y controles de privacidad.
- `feature/screen`: captura solo tras autorización del sistema y del usuario; no observación oculta.
- `docs`: decisiones, permisos, pruebas y seguridad.

La estructura se introducirá gradualmente; no crear módulos vacíos ni dependencias sin uso.

## Protocolo de acciones

El Brain podrá proponer una acción de un catálogo cerrado. Android vuelve a validar tipo, parámetros, permisos, límites y necesidad de confirmación antes de ejecutarla. El resultado se devuelve como estado estructurado.

Ejemplos iniciales de capacidades (no implementadas todavía):
- `device.set_volume`
- `device.open_app`

Las llamadas, mensajes, cambios de configuración sensibles, envío de contenido, compras y operaciones destructivas requieren confirmación visible en el dispositivo.

## Fases

### Fase 0 — Base segura
- Rama de trabajo aislada.
- Documentar arquitectura, límites y permisos.
- Verificar el estado actual del proyecto y su pipeline de compilación.

### Fase 1 — APK mínimo de Katya Mini
- Identidad visual propia y actividad Compose.
- Personaje integrado dentro de la app.
- Estado, animación y controles básicos.
- Build debug en GitHub Actions.

### Fase 2 — Personaje flotante
- Solicitud explícita del permiso de superposición.
- Servicio foreground cuando corresponda y notificación visible.
- Arrastrar, ocultar y detener.
- Pruebas de batería y ciclo de vida.

### Fase 3 — Brain y seguridad
- Autenticación de dispositivo antes de usar capacidades.
- Contrato de órdenes versionado y allowlist.
- Confirmación local, límites, revocación y registro.
- No conectar el control del dispositivo al endpoint de chat sin autenticar.

### Fase 4 — Primeras acciones locales
- Abrir aplicaciones.
- Consultar/cambiar volumen con controles Android permitidos.
- Respuesta verificable al Brain.
- Manejo de permisos denegados y errores.

### Fase 5 — Voz, notificaciones y pantalla
- Dictado y TTS.
- Notificaciones con exclusiones y ocultación de contenido privado.
- Captura de pantalla mediante consentimiento del sistema.
- Detección local de cambios antes de enviar contexto remoto.

## Criterios de aceptación

Un hito solo se considera terminado cuando:
- El proyecto compila en CI.
- La función está conectada de verdad (no es una maqueta).
- Los permisos y límites se explican al usuario.
- Hay manejo de errores y forma de detenerla.
- Se prueba en Android real cuando la función depende del dispositivo.

## Estado actual

- [x] Rama `katya-mini-android` creada desde `main`.
- [x] Auditoría estática previa de Katya-AI-Mobile, Brain y Skills disponible.
- [ ] Nuevo repositorio independiente `Katya-Mini-Android`.
- [ ] APK mínimo específico de Katya Mini.
- [ ] Personaje integrado en Android.
- [ ] Servicio flotante.
- [ ] Protocolo autenticado de acciones.
- [ ] Pruebas en Galaxy A05.

## Nota sobre el repositorio

Esta rama es un espacio de trabajo temporal para avanzar sin tocar `main`. El repositorio independiente `Katya-Mini-Android` sigue siendo el destino preferido; se migrará el trabajo cuando se pueda crear ese repositorio con la conexión de GitHub disponible.
