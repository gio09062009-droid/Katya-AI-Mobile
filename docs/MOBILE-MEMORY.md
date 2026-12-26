# Memoria remota de Katya para Android

## Estado de esta fase

La aplicación Android utiliza el Worker existente:

- Base URL: `https://katia-memory.gio09062009.workers.dev`
- Crear sesión: `POST /v1/session`
- Consultar recuerdos: `GET /v1/memories`
- Guardar recuerdo: `POST /v1/memories`
- Eliminar recuerdo: `DELETE /v1/memories/:memory_id`

El cliente Android crea una sesión propia en su primera conexión. El token se cifra con AES-GCM y una clave no exportable de Android Keystore. Los recuerdos se cargan al abrir el administrador y antes de enviar cada mensaje; se incluyen como contexto de compatibilidad en el payload del Brain. Si el servicio de memoria falla, el chat continúa sin recuerdos y muestra el estado de sincronización.

## Límite importante: todavía no es memoria compartida

El Worker actual crea un `user_id` nuevo en cada `POST /v1/session`. La Web y Android, por tanto, terminan con perfiles separados. Esta implementación da memoria remota persistente a Android, pero **no sincroniza todavía los recuerdos entre Web y Android**.

No se debe reutilizar ni copiar el token de la Web en Android. Para compartir recuerdos hace falta una fase posterior de vinculación explícita y autenticada de dispositivos/cuentas en el servidor, con códigos de emparejamiento de un solo uso, expiración, límites de intentos, auditoría y posibilidad de revocar dispositivos.

## Pruebas manuales previstas

1. Abrir la app con conexión y abrir el panel **Memoria**: debe crear la sesión si no existe y mostrar el estado vacío.
2. Guardar un recuerdo y cerrar/reabrir la app: debe seguir apareciendo.
3. Enviar un mensaje relacionado con ese recuerdo: el Brain debe recibir el contexto de memoria.
4. Eliminar un recuerdo y volver a abrir el panel: no debe aparecer.
5. Probar sin conexión: el chat debe seguir mostrando el error de red normal y no bloquearse por la memoria.
6. Confirmar que el perfil de Android sigue separado del perfil Web hasta implementar el emparejamiento.

## Seguridad y privacidad

- El token no se guarda en texto plano; se cifra mediante Android Keystore.
- Las solicitudes usan HTTPS y límites de tiempo.
- Los recuerdos solo se envían al Brain como contexto cuando se consulta el chat.
- La memoria es opt-in: el usuario agrega y elimina recuerdos desde el panel.
- No se guarda automáticamente el contenido completo de las conversaciones.
