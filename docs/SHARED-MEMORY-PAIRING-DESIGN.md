# Diseño: vinculación segura de memoria Web + Android

## Estado
Diseño técnico solamente. No implementado. No se han modificado Workers, bases de datos, secretos ni despliegues.

## Objetivo
Permitir que una sesión Web ya autenticada y una instalación Android se vinculen a una misma identidad de memoria. Cada dispositivo conserva su propia credencial revocable; no se copian tokens entre plataformas.

## Flujo propuesto

1. En Katya Web, el usuario abre **Dispositivos vinculados** y solicita un código temporal.
2. El servidor crea un código aleatorio de alta entropía, lo guarda únicamente como hash, asociado al usuario de la sesión Web que lo solicitó, con vencimiento corto (por ejemplo, 5 minutos), uso único y límites de intentos.
3. En Android, el usuario introduce el código y confirma que desea vincular el dispositivo.
4. Android intercambia el código por una credencial nueva de dispositivo. El servidor consume el código atómicamente y asocia esa credencial al mismo user_id de la sesión Web.
5. Android almacena la credencial con Android Keystore. Web y Android consultan los mismos recuerdos mediante credenciales distintas.
6. La pantalla Web permite ver y revocar dispositivos vinculados. Revocar invalida la credencial del dispositivo, no borra los recuerdos.

## Contrato de API propuesto (requiere implementación y revisión en el Worker)

- `POST /v1/pairings` — requiere una sesión Web válida; crea un código temporal.
- `POST /v1/pairings/claim` — Android presenta el código; consume el código una sola vez y devuelve una credencial propia.
- `GET /v1/devices` — lista los dispositivos vinculados a la identidad autenticada.
- `DELETE /v1/devices/:device_id` — revoca un dispositivo autorizado.

Los nombres y respuestas son una propuesta, no endpoints existentes. El Worker actual documentado solo ofrece `/v1/session` y operaciones de recuerdos.

## Requisitos de seguridad

- Nunca aceptar un `user_id` elegido por el cliente para decidir a qué perfil vincularse.
- Vincular siempre a la identidad derivada de la sesión Web autenticada que generó el código.
- Código aleatorio con suficiente entropía, almacenado como hash, de un solo uso, expiración corta y rate limiting por cuenta, IP y código.
- Consumo atómico para impedir que dos dispositivos reclamen el mismo código.
- Credenciales distintas por dispositivo, almacenadas de forma segura y revocables individualmente.
- Confirmación visible del nombre/tipo de dispositivo antes de finalizar.
- No registrar códigos ni tokens en logs.
- Respuestas de error que no revelen si un código o una cuenta existen.
- Auditoría de vinculación y revocación, sin registrar secretos.
- CORS y autenticación configurados para los orígenes legítimos; CORS no sustituye autenticación.

## Compatibilidad y migración

El comportamiento actual de `POST /v1/session` crea un perfil nuevo. No debe seguir creándose una sesión independiente si Android ya fue vinculado. El Worker debe reconocer la credencial de dispositivo y resolverla a la identidad compartida.

Las cuentas/perfiles actuales de Web y Android no deben fusionarse automáticamente. La primera vinculación debe elegir explícitamente el perfil Web como identidad compartida, conservar una copia de seguridad y definir cómo migrar los recuerdos Android existentes para evitar pérdida o duplicados.

## Pruebas de aceptación

1. Un código vencido, incorrecto o ya usado no vincula dispositivos.
2. Un código no puede vincularse dos veces, incluso con solicitudes simultáneas.
3. Android vinculado ve los recuerdos del perfil Web.
4. Un recuerdo creado en Android aparece en Web y viceversa.
5. Revocar Android impide nuevas consultas desde ese dispositivo, sin borrar recuerdos.
6. Una instalación Android no vinculada no puede acceder a recuerdos de otra cuenta.
7. La pérdida de conexión no borra la credencial ni los recuerdos.
8. Los perfiles existentes permanecen intactos hasta que el usuario confirma la migración.

## Bloqueo actual

No se puede implementar el emparejamiento completo solo desde Android. Hace falta inspeccionar y modificar el código fuente del Worker y la autenticación de Katya Web. Hasta entonces, esta rama Android permanece compatible con el servicio actual y no se debe afirmar que existe sincronización compartida.
