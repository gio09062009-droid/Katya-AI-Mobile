# Conexión con Katia Brain

La app Android envía el historial reciente al Worker existente de Katia Brain por HTTPS.

- Endpoint: `https://katia-braine.gio09062009.workers.dev/`
- Método: `POST`
- Tipo de contenido: `application/json`
- Campos: `provider: auto`, `task: chat`, `messages: [{ role, content }]`

Las credenciales de los proveedores permanecen en los secretos del Worker y nunca se incluyen en el APK.

La búsqueda web depende de la configuración y disponibilidad del servicio de búsqueda del Worker. La app debe mostrar errores de conexión sin inventar respuestas.

No agregar claves API ni contraseñas al repositorio.
