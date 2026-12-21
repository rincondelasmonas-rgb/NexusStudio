# Arquitectura de NEXUS Studio

Documento vivo. Describe las decisiones de la Fase 1 y se actualiza en cada fase.

## Principios

- **Tiempo exacto:** todo el tiempo es `TimeUs` (microsegundos, `Long`). Los fotogramas se calculan con la fracción exacta de `FrameRate` (29,97 = 30000/1001). Nunca se sincroniza con `Float` o `Double`.
- **Edición inmutable:** `Timeline` es inmutable. Cada operación (`EditCommand`) devuelve una línea de tiempo nueva. El deshacer guarda instantáneas, por lo que no depende de que cada comando sepa revertirse.
- **No destructivo:** un `Project` guarda la descripción de la edición y referencias a los archivos originales, nunca el contenido audiovisual.
- **Interfaces entre módulos:** las funciones (`feature-*`) solo conocen interfaces de los motores. Las implementaciones concretas se eligen únicamente en `app/AppContainer`.
- **Render intercambiable:** la interfaz `Renderer` no sabe si detrás hay OpenGL ES o Vulkan.
- **Hardware real:** `MediaCodecCapabilityProbe` consulta los codificadores del dispositivo; nada se ofrece sin comprobarlo.

## Módulos

| Módulo | Tipo | Responsabilidad | Estado |
|---|---|---|---|
| `core:core-common` | Kotlin JVM | `TimeUs`, `FrameRate`, `TimeRange` | Hecho, con pruebas |
| `core:core-design` | Android + Compose | Tema oscuro, componentes base | Hecho |
| `core:core-database` | Android | Base de datos (Room) | Esqueleto, Fase 2 |
| `core:core-files` | Android | Referencias a archivos (SAF) | Modelo, Fase 2 |
| `engine:timeline-engine` | Kotlin JVM | Modelo de línea de tiempo, historial | Modelo e historial hechos, con pruebas |
| `engine:animation-engine` | Kotlin JVM | Keyframes, interpolación | Interfaces, Fase 9 |
| `engine:color-engine` | Kotlin JVM | Espacios y transformaciones de color | Interfaces, Fase 7 |
| `engine:effects-engine` | Kotlin JVM | Efectos con parámetros animables | Interfaces, Fase 8 |
| `engine:project-engine` | Kotlin JVM | Modelo de proyecto y repositorio | Modelo, Fase 2 |
| `engine:media-engine` | Android | Lectura de metadatos | Interfaces, Fase 2 |
| `engine:playback-engine` | Android | Reproducción | Interfaces, Fase 2 |
| `engine:rendering-engine` | Android | Composición en GPU | OpenGL ES hecho (Fase 4) |
| `engine:audio-engine` | Android | Mezcla de audio | Interfaces, Fase 6 |
| `engine:export-engine` | Android | Exportación y detección de hardware | Detección de hardware hecha; exportación en Fase 5 |
| `feature:feature-home` | Android + Compose | Pantalla de inicio | Hecho |
| `feature:feature-editor/color/audio/export` | Android + Compose | Pantallas del editor | Esqueletos |
| `testing` | Kotlin JVM | Datos de prueba compartidos | Hecho |

## Código nativo (NDK)

Por ahora todo es Kotlin. C++ solo se considerará para el procesamiento de audio en tiempo real (compresor, limitador, ecualizador) si Kotlin no da latencia estable, y para Vulkan si se llega a esa evolución. Se decidirá con mediciones en el Redmi Note 9S, no por suposición.

## Dependencias y versiones

Ver `gradle/libs.versions.toml`. Versiones comprobadas contra la documentación oficial el 20 dic 2026. No se usa FFmpeg (licencias) ni servicios en la nube.

## Dispositivo de referencia

Redmi Note 9S (curtana), MIUI Global 12.5, Android 11 (API 30). Mínimo soportado: Android 8.0 (API 26).

## Fase 3 — Línea de tiempo editable

- `timeline-engine`: comandos puros e inmutables (`AddClip`, `SplitClip`, `DeleteClip` con ripple, `MoveClip`, `TrimClip`, `AddTrack`, `RemoveTrack`, `SetTrackFlags`). Una operación imposible lanza `EditRejectedException` con un mensaje para el usuario y no toca el historial.
- `Snapping`: imanta bordes de clips, el inicio y el cabezal. `Timeline.validate()` comprueba las reglas (sin solapes, ids únicos).
- `EditorController` aplica cada edición vía `LinearEditHistory` (deshacer/rehacer con etiqueta), guarda con la sesión y recarga la vista previa conservando la posición.
- `TimelinePanel`: regla, pistas, clips y cabezal. Pulsación larga + arrastre mueve; los extremos del clip seleccionado recortan.
- Límites conocidos: la vista previa reproduce la primera pista de video visible; el mezclado de audio multipista llega en la Fase 6 y la composición de capas en la Fase 4. Quitar un medio del proyecto reinicia el historial de deshacer.

## Fase 4 — Composición y vista previa con OpenGL

- `timeline-engine`: `ClipTransform` (posición, escala, rotación, opacidad, encaje, mezcla, volteo, recorte) y `LayerPlacement`, la única geometría que comparten el dibujo y los gestos (y que usará la exportación). Todo es independiente de la resolución.
- `rendering-engine`: `Compositor` / `GlCompositor` (EGL + GLES 2.0 en un hilo propio, texturas externas sin copias).
- `playback-engine`: `CompositionPlaybackEngine` usa un ExoPlayer por capa visible y por pista de audio. `CompositionPlanner` (puro) decide qué hace falta en cada instante, con precarga del clip siguiente; `TransportClock` es la referencia común y espera si una capa está cargando.
- Orden de capas: la primera pista de video de la lista es la de arriba.
- Formato de proyecto 2 (migración automática desde 1).
- Límites conocidos: hasta 3 capas de video a la vez (baja solo si el teléfono no puede); el audio suena junto sin control de volumen (Fase 6); sin keyframes (Fase 9).

