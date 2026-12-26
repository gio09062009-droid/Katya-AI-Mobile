# Diseño: vinculación segura de memoria Web + Android

## Estado
Actualizado el 26-12-2026. El flujo ya está implementado en una rama de trabajo y en un Worker/D1 de pruebas aislados. El usuario ejecutó `server-test/smoke-test.mjs` desde Termux y confirmó que todas las pruebas pasaron. El Worker y la D1 de producción siguen intactos; no se modificó `main` ni se desplegó el cliente a producción.

## Hallazgos confirmados

### Katya Web
- Repositorio: `gio09062009-droid/katia-ai`, archivo `index.html`.
- Usa `https://katia-memory.gio09062009.workers.dev`.
- Guarda el token de memoria en `localStorage`, clave `katia_memory_token_v1`.
- Si no hay token, crea uno con `POST /v1/session`.
- La rama `feat/shared-memory-pairing` agrega generación de códigos, listado/revocación de dispositivos y protección para no recrear silenciosamente un perfil después de un 401.
- Los recuerdos locales del navegador quedan pendientes y solo se copian después de confirmación explícita.

### Katya Android
- `MemoryRepository` usa el mismo Worker.
- Guarda el token cifrado con Android Keystore.
- La rama `feat/shared-memory-foundation` agrega reclamo de código, token de dispositivo cifrado con Android Keystore y protección persistente contra recrear silenciosamente un perfil tras un 401.
- El token anterior se conserva cifrado por separado. Android cuenta los recuerdos antiguos y solo los copia cuando el usuario pulsa expresamente el botón de importación.
- La app puede cargar, guardar y eliminar recuerdos manualmente.

### Worker y D1
- Worker desplegado: `katia-memory`.
- URL workers.dev: `https://katia-memory.gio09062009.workers.dev`.
- Binding D1: `KATIA_MEMORY_DB`, conectado a `katia-db`.
- El código actual de `POST /v1/session` crea un `user_id` nuevo y una sesión con vencimiento de 365 días.
- La autenticación consulta `user_sessions` por hash del token; no existe actualmente relación entre sesiones y dispositivos.
- El Worker de producción aún no tiene rutas de pairing.
- Worker aislado de pruebas: `https://katia-memory-test.gio09062009.workers.dev`.
- D1 aislada: `katia-memory-test`, con binding `KATIA_MEMORY_DB`; contiene las tablas principales y las tablas de pairing/dispositivos.
- El Worker de pruebas implementa `POST /v1/pairings`, `POST /v1/pairings/claim`, `GET /v1/devices` y `DELETE /v1/devices/:device_id`, además de las rutas de sesión y recuerdos.
- El CORS del Worker de pruebas permite el origen `https://gio09062009-droid.github.io`. Si la Web cambia de dominio, habrá que actualizar la lista de orígenes permitidos.

## Objetivo
Vincular una instalación Android con el perfil que ya usa Katya Web. Cada dispositivo recibe su propia credencial revocable. Nunca se copia el token Web al teléfono ni se acepta un `user_id` enviado por el cliente.

## Flujo implementado en la rama de trabajo

1. En Katya Web, el usuario abre **Dispositivos vinculados** y solicita un código temporal.
2. El Worker autentica la sesión Web existente, genera un código aleatorio de alta entropía y guarda únicamente su hash.
3. El código queda ligado en servidor al `user_id` de esa sesión, vence en 5 minutos y solo puede consumirse una vez.
4. En Android, el usuario introduce el código. El reclamo crea una sesión nueva de dispositivo ligada al perfil Web; no acepta un `user_id` del cliente.
5. Android conserva el token anterior cifrado, cuenta los recuerdos de ese perfil y muestra una acción de importación. No copia nada hasta que el usuario confirma.
6. Si el usuario confirma, Android copia los recuerdos activos al perfil Web, omite duplicados por contenido normalizado y conserva la credencial antigua cifrada hasta terminar la importación. No borra el perfil anterior.
7. Android guarda la nueva credencial con Android Keystore y vuelve a cargar la memoria compartida.
8. Katya Web permite listar y revocar dispositivos. Revocar invalida las sesiones del dispositivo; no elimina recuerdos.

El código puede ser generado por cualquier sesión ya vinculada, no solo por Web, para que un dispositivo Android ya emparejado pueda vincular otro en el futuro.

## Contrato de API implementado en el Worker de pruebas

- `POST /v1/pairings` — sesión válida; crea un código temporal.
- `POST /v1/pairings/claim` — código + nombre del dispositivo; consume el código y crea una nueva sesión bajo el perfil destino. El token Android antiguo no se envía ni se invalida; se conserva como respaldo cifrado en el dispositivo.
- `GET /v1/devices` — lista dispositivos vinculados a la identidad autenticada.
- `DELETE /v1/devices/:device_id` — revoca el dispositivo y todas sus sesiones.
- `GET /v1/pairings/status` — opcional, solo si la interfaz necesita consultar el estado de un código sin consumirlo. No debe revelar la identidad destino.

Las rutas anteriores están implementadas y fueron probadas de extremo a extremo en el entorno aislado. La aplicación todavía apunta al Worker de producción, por lo que el pairing no debe usarse desde clientes distribuidos hasta actualizar y probar el Worker de producción.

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
- Después de reclamar el código, Android cuenta los recuerdos del perfil anterior y muestra el número antes de importarlos.
- Copiar, no mover: el token anterior queda cifrado por separado y el perfil Android antiguo no se borra durante el pairing.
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

El siguiente bloqueo es el despliegue controlado del Worker actualizado en producción. El cliente Web y Android ya tienen cambios en ramas de trabajo, pero el Worker `katia-memory` y la D1 `katia-db` no se han modificado. Antes de conectar los clientes reales, hay que revisar y autorizar expresamente la migración de producción, desplegar el Worker y repetir las pruebas contra el entorno correcto.
