# Diseño: vinculación segura de memoria Web + Android

## Estado
Diseño técnico basado en la implementación real inspeccionada el 26-12-2026. No implementado. La lectura del Worker y de D1 fue de solo lectura: no se modificaron Workers, bases de datos, secretos ni despliegues.

## Hallazgos confirmados

### Katya Web
- Repositorio: `gio09062009-droid/katia-ai`, archivo `index.html`.
- Usa `https://katia-memory.gio09062009.workers.dev`.
- Guarda el token de memoria en `localStorage`, clave `katia_memory_token_v1`.
- Si no hay token, crea uno con `POST /v1/session`.
- Si la API responde `UNAUTHORIZED`, elimina el token y crea automáticamente otra sesión. Esto crea otro perfil y puede separar al usuario de su memoria anterior.
- Importa recuerdos locales antiguos una sola vez con la marca `katia_memory_migration_v1`.

### Katya Android
- `MemoryRepository` usa el mismo Worker.
- Guarda el token cifrado con Android Keystore.
- También crea una sesión nueva después de un 401. Después de vincular dispositivos, este comportamiento debe cambiar: una credencial revocada no debe generar silenciosamente otro perfil.
- La app ya puede cargar, guardar y eliminar recuerdos manualmente.

### Worker y D1
- Worker desplegado: `katia-memory`.
- URL workers.dev: `https://katia-memory.gio09062009.workers.dev`.
- Binding D1: `KATIA_MEMORY_DB`, conectado a `katia-db`.
- El código actual de `POST /v1/session` crea un `user_id` nuevo y una sesión con vencimiento de 365 días.
- La autenticación consulta `user_sessions` por hash del token; no existe actualmente relación entre sesiones y dispositivos.
- El Worker actual no tiene rutas de pairing ni de administración de dispositivos.
- El CORS del Worker permite actualmente el origen `https://gio09062009-droid.github.io`. Si la Web cambia de dominio, habrá que actualizar la lista de orígenes permitidos.
- El esquema existente ya tiene `user_profiles`, `user_sessions`, `user_memories` y `memory_audit_events`. No existen tablas de pairing o dispositivos.

## Objetivo
Vincular una instalación Android con el perfil que ya usa Katya Web. Cada dispositivo recibe su propia credencial revocable. Nunca se copia el token Web al teléfono ni se acepta un `user_id` enviado por el cliente.

## Flujo propuesto

1. En Katya Web, el usuario abre **Dispositivos vinculados** y solicita un código temporal.
2. El Worker autentica la sesión Web existente, genera un código aleatorio de alta entropía y guarda únicamente su hash.
3. El código queda ligado en servidor al `user_id` de esa sesión, vence en 5 minutos y solo puede consumirse una vez.
4. En Android, el usuario introduce el código. La solicitud incluye la credencial Android actual para que el servidor conozca el perfil Android que se está migrando.
5. Android muestra cuántos recuerdos tiene el perfil actual y solicita confirmación antes de transferirlos.
6. El Worker consume el código atómicamente, crea un dispositivo Android y una sesión nueva ligada al perfil Web. Copia los recuerdos activos del perfil Android al perfil Web, evitando duplicados por contenido normalizado. No borra el perfil antiguo.
7. Android guarda la nueva credencial con Android Keystore y vuelve a cargar la memoria compartida.
8. Katya Web permite listar y revocar dispositivos. Revocar invalida las sesiones del dispositivo; no elimina recuerdos.

El código puede ser generado por cualquier sesión ya vinculada, no solo por Web, para que un dispositivo Android ya emparejado pueda vincular otro en el futuro.

## Contrato de API propuesto (todavía no existe)

- `POST /v1/pairings` — sesión válida; crea un código temporal.
- `POST /v1/pairings/claim` — sesión Android actual + código + nombre del dispositivo; consume el código y crea una nueva sesión bajo el perfil destino.
- `GET /v1/devices` — lista dispositivos vinculados a la identidad autenticada.
- `DELETE /v1/devices/:device_id` — revoca el dispositivo y todas sus sesiones.
- `GET /v1/pairings/status` — opcional, solo si la interfaz necesita consultar el estado de un código sin consumirlo. No debe revelar la identidad destino.

Las rutas y los formatos de respuesta son una propuesta. No deben llamarse desde la app hasta que el Worker esté implementado y probado.

## Esquema adicional propuesto

Ver `SHARED-MEMORY-PAIRING-MIGRATION-DRAFT.sql`. Es un borrador de migración para revisión; no se ejecutó en D1.

- `user_devices`: dispositivos Android vinculados, plataforma, nombre, fechas y revocación.
- `device_sessions`: relación entre sesiones y dispositivos para poder revocar todas las sesiones de un dispositivo.
- `pairing_codes`: hash del código, perfil destino, sesión que lo creó, expiración y consumo.
- `pairing_rate_limits`: límites para creación/reclamo de códigos.

## Requisitos de seguridad

- Nunca aceptar un `user_id` elegido por el cliente.
- Vincular el código al perfil derivado de la sesión que lo creó.
- Código aleatorio de 128 bits, hash SHA-256 en D1, vencimiento corto y uso único.
- Consumo atómico; dos reclamos simultáneos no pueden vincular dos dispositivos.
- Limitar creación por usuario y reclamos por IP; respuestas genéricas para códigos inválidos, vencidos o usados.
- La sesión Android nueva tiene token aleatorio propio; guardar su hash en D1 y el token cifrado en Android Keystore.
- Confirmar el nombre del dispositivo y el número de recuerdos que se migrarán.
- No registrar códigos, tokens ni contenido de recuerdos en logs.
- Revocar el dispositivo debe invalidar todas sus sesiones y no borrar recuerdos.
- La autenticación debe comprobar también que el dispositivo asociado no esté revocado.
- CORS no sustituye autenticación. Mantener una lista explícita de orígenes Web permitidos.

## Cambios obligatorios en los clientes

Hoy Web y Android crean una sesión nueva automáticamente después de un 401. Tras implementar pairing, eso puede ocultar una revocación y dejar al usuario en un perfil vacío. Deben cambiar para mostrar un aviso de sesión inválida y pedir volver a vincularse, sin crear otro perfil silenciosamente.

La Web también debe mostrar claramente el estado de sesión y no tratar el nombre de usuario local como identidad autenticada. La identidad sigue siendo la que resuelve el Worker desde el token válido.

## Migración y reversibilidad

- No fusionar perfiles automáticamente ni al instalar la app.
- Antes de reclamar el código, Android debe mostrar el número de recuerdos locales/remotos que se copiarán y pedir confirmación.
- Copiar, no mover: mantener los registros del perfil Android antiguo como respaldo; no borrar perfiles ni recuerdos durante el pairing.
- Deduplicar por contenido normalizado (trim + comparación sin distinguir mayúsculas) y conservar la categoría.
- Registrar pairing y revocación en auditoría sin secretos.
- Definir una operación de recuperación antes de producción; una revocación no debe destruir los recuerdos ni el perfil anterior.

## Pruebas de aceptación

1. Código incorrecto, vencido o usado no vincula.
2. Un mismo código no puede consumirse dos veces, ni con solicitudes simultáneas.
3. Un código creado desde una sesión revocada no puede reclamarse.
4. Android vinculado ve recuerdos Web; Web ve recuerdos Android.
5. Los recuerdos Android existentes se copian solo después de confirmación y sin duplicados.
6. Revocar Android impide nuevas consultas desde ese dispositivo sin borrar recuerdos.
7. Un dispositivo no vinculado no puede leer el perfil destino.
8. Un 401 o una revocación no crea automáticamente un perfil vacío en Web o Android.
9. Si falla la migración, el perfil Android original y sus recuerdos siguen intactos.
10. Los perfiles existentes siguen separados hasta que el usuario confirma el pairing.

## Bloqueo actual

El pairing completo requiere cambiar el código del Worker y el cliente Web. El código desplegado de `katia-memory` no está en el repositorio Android y no se ha localizado un repositorio fuente del Worker. No modificar el Worker ni D1 hasta preparar, revisar y autorizar esos cambios por separado.
