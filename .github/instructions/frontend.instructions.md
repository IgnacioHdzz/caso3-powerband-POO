---
applyTo: "src/main/java/**/*.java"
description: "Mapa de la interfaz de consola y selector de ejecución actualmente implementados"
---
# Frontend

## Alcance actual

La aplicación tiene una ventana Swing en `src/main/java/powerband/ui/` y selección de ejecución en [`Main.java`](../../src/main/java/powerband/Main.java).

- Sin argumentos, `Main` inicia control, micrófono y mezcladora MIDI independientemente y abre el editor.
- `--demo [host] [port]` ejecuta la demo; `--instrumentos [host] [port]` inicia instrumentos sin editor.
- Las formas posicionales históricas `host` y `host port` siguen ejecutando la demo.
- `seleccionarOpciones(String[] pArgs)` analiza los argumentos. `ModoEjecucion` y `OpcionesEjecucion` son tipos anidados package-private, probados en `MainTest`.

[`VentanaEditor`](../../src/main/java/powerband/ui/VentanaEditor.java) implementa `IObservadorComandos`; recibe `ClienteSuperCollider`, `ServicioGrabacion`, `Reproductor`, `RepositorioLista` y el callback de cierre. Además del monitor Swing, presenta `Cargar`, el control de grabación, `Reproducir`/`Detener reproducción` y el nombre cargado. Las opciones se leen en orden cronológico desde `RepositorioLista` y muestran fecha/hora local. Las notificaciones del reproductor se aplican con `SwingUtilities.invokeLater`.

La ventana bloquea grabar durante la reproducción y reproducir durante la grabación. Al cerrar, se desregistra, detiene y espera la limpieza del reproductor, y delega a `Main` descartar grabaciones pendientes, detener instrumentos iniciados y cerrar el cliente. El monitor no introduce dependencias desde los instrumentos a Swing.

## Dependencias y límites

- Antes de editar, revisar [`VentanaEditor.java`](../../src/main/java/powerband/ui/VentanaEditor.java), `Main.java`, [`IConstants.java`](../../src/main/java/powerband/util/IConstants.java), `ServicioGrabacion.java`, `Reproductor.java` y las specs aprobadas afectadas.
- `Main` instancia `InstrumentoControl` con `ComandoOrgano`, `InstrumentoMicrofono` con `ComandoBajo` e `InstrumentoMezcladora` con `ComandoPiano`; los fallos de inicialización se informan de forma independiente.
- Swing y la persistencia usan la biblioteca estándar. No afirmar que las pruebas validan dispositivos físicos o integración real con `scsynth`.
