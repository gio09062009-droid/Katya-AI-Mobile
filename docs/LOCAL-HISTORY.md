# Historial local

La app conserva hasta 60 mensajes recientes en el almacenamiento privado de Android mediante SharedPreferences.

- El historial se guarda en el teléfono, no en GitHub.
- Al conversar, se envían hasta 24 mensajes recientes al Worker de Katia Brain para mantener el contexto.
- No se incluyen claves API en el dispositivo.
- El dictado utiliza la actividad de reconocimiento de voz disponible en Android; la app no necesita permiso directo de micrófono en esta etapa.
