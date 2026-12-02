---
applyTo: "src/main/java/**/*.java"
description: "Mapa de la interfaz de consola y selector de ejecución actualmente implementados"
---
# Frontend

## Alcance actual

La aplicación tiene una ventana Swing en `src/main/java/powerband/ui/` y selección de ejecución en [`Main.java`](../../src/main/java/powerband/Main.java).

- Sin argumentos, `Main` inicia control y micrófono independientemente y abre el editor.
- `--demo [host] [port]` ejecuta la demo; `--instrumentos [host] [port]` inicia instrumentos sin editor.
- Las formas posicionales históricas `host` y `host port` siguen ejecutando la demo.
- `seleccionarOpciones(String[] pArgs)` analiza los argumentos. `ModoEjecucion` y `OpcionesEjecucion` son tipos anidados package-private, probados en `MainTest`.

[`VentanaEditor`](../../src/main/java/powerband/ui/VentanaEditor.java) implementa `IObservadorComandos`; `VentanaEditor(ClienteSuperCollider pClienteSuperCollider, ServicioGrabacion pServicioGrabacion, Runnable pAlCerrar)` construye el editor y `actualizar(EventoMusical pEvento)` agrega el evento al monitor Swing. Muestra como máximo `IConstants.MAX_COMANDOS_MONITOR` eventos recientes y despacha las actualizaciones al Event Dispatch Thread.

Al cerrar, la ventana se desregistra y delega a `Main` descartar grabaciones pendientes, detener instrumentos iniciados y cerrar el cliente. El monitor no introduce dependencias desde los instrumentos a Swing.

## Dependencias y límites

- Antes de editar, revisar [`VentanaEditor.java`](../../src/main/java/powerband/ui/VentanaEditor.java), `Main.java`, [`IConstants.java`](../../src/main/java/powerband/util/IConstants.java), `ServicioGrabacion.java` y las specs aprobadas FT-2/FT-3.
- `Main` instancia `InstrumentoControl` con `ComandoOrgano` e `InstrumentoMicrofono` con `ComandoBajo`; los fallos de inicialización se informan de forma independiente.
- Swing y la persistencia usan la biblioteca estándar. No afirmar que las pruebas validan dispositivos físicos o integración real con `scsynth`.
