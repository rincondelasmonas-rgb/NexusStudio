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
| `engine:rendering-engine` | Android | Composición en GPU | Interfaces, Fase 4 |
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
