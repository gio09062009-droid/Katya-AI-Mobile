# Investigación web desde Katya AI Mobile

## Comportamiento esperado

La aplicación envía las consultas al Worker seguro de Katya Brain. El Worker contiene una función de búsqueda web con Tavily y puede activarla automáticamente según el contenido del último mensaje del usuario.

La app también ofrece una acción explícita **Investigar**. Esta acción envía `web_search: true` junto con la conversación para solicitar una búsqueda aunque el detector automático no reconozca la intención.

## Diferencia entre acciones

- **Enviar:** conversa con Katya. El Worker decide si la consulta requiere búsqueda web.
- **Investigar:** solicita explícitamente búsqueda web en el Worker.
- Ninguna de las dos acciones debe abrir Google ni abandonar la aplicación.

## Flujo de datos

1. Android envía los últimos mensajes a Katia Brain por HTTPS.
2. El Worker evalúa la intención de búsqueda.
3. Si corresponde, consulta Tavily desde el servidor.
4. El Worker incorpora los resultados como contexto para el modelo.
5. Katya redacta una respuesta usando ese contexto.

Las claves de proveedores permanecen en los secretos del Worker; nunca se guardan en el APK.

## Límites y validación

La compilación confirma que el código Android se construye, pero no demuestra por sí sola que Tavily esté configurado, que las fuentes sean suficientes ni que los resultados estén actualizados. Esas condiciones deben comprobarse con consultas reales desde el teléfono. Katya no debe inventar fuentes, precios ni disponibilidad.
