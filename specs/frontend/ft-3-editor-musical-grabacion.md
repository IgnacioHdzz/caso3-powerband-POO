---
id: ft-3
layer: frontend
status: approved
---

# Editor musical y grabación

## General description

- Agregar el editor Swing que monitorea en vivo los eventos enviados a SuperCollider y permite iniciar y detener una grabación.
- Sin argumentos, abrir el editor e iniciar los instrumentos; conservar `--demo` y `--instrumentos`.

## Inputs

- Eventos `EventoMusical` recibidos desde `ClienteSuperCollider` mediante `IObservadorComandos`.
- Acciones del usuario: Grabar, Detener, nombre de grabación, cancelar el diálogo y cerrar la ventana.
- `MAX_COMANDOS_MONITOR` de `IConstants` para limitar los comandos visibles.

## Outputs

- `src/main/java/powerband/ui/VentanaEditor.java`: ventana Swing con lista cronológica acotada de comandos, botón Grabar/Detener y etiqueta de estado.
- En el monitor, mostrar synth, acción, nota e instante; conservar los últimos `MAX_COMANDOS_MONITOR` eventos y actualizar componentes con `SwingUtilities.invokeLater`.
- Al grabar, delegar a `ServicioGrabacion`; al detener, solicitar un nombre y mostrar errores de nombre inválido o repetido antes de volver a pedirlo.
- Si se cancela el diálogo de nombre, descartar la grabación. Al cerrar la ventana, descartar cualquier grabación activa y detener los instrumentos iniciados.

## Test criteria

- Cada evento recibido se agrega al monitor sin modificar los componentes Swing fuera del Event Dispatch Thread.
- El monitor nunca conserva ni presenta más de `MAX_COMANDOS_MONITOR` comandos y mantiene visibles los más recientes.
- Grabar actualiza botón y estado; detener solicita un nombre. Un nombre repetido o inválido muestra el error y vuelve a pedirlo sin finalizar la grabación; cancelar la descarta.
- Sin argumentos, `Main` abre el editor e inicia los instrumentos. `--demo` continúa ejecutando la demo y `--instrumentos` continúa iniciando los instrumentos sin abrir el editor.
- Cerrar la ventana libera sus observadores, descarta una grabación aún activa y cierra los instrumentos y el cliente.

## Assets

- `src/main/java/powerband/service/IObservadorComandos.java` y `ClienteSuperCollider.java` definen el contrato Observer y el registro de observadores.
- `src/main/java/powerband/dto/EventoMusical.java` define los campos de evento y las acciones `NOTE_ON`, `NOTE_OFF`, `DISPARO` y `ACTUALIZAR_PARAMETROS`.
- `src/main/java/powerband/service/ServicioGrabacion.java` administra el ciclo de grabación; los errores de archivo y nombre son excepciones de `powerband.excepciones`.
- FT-2 (`specs/frontend/ft-2-selector-ejecucion-instrumentos.md`) define los modos actuales `--demo` y `--instrumentos`.

## Implementation guidelines

- Usar Swing y Java 25; agregar `VentanaEditor.java` en `src/main/java/powerband/ui/` y actualizar `src/main/java/powerband/Main.java` e `IConstants.java` para integrar el modo predeterminado.
- Crear y actualizar la interfaz en el Event Dispatch Thread. La notificación de eventos puede venir de hilos de instrumentos; despachar la actualización visual con `SwingUtilities.invokeLater`.
- Registrar la ventana como observadora de `ClienteSuperCollider` y quitarla al cerrar. No hacer que los instrumentos conozcan la UI.
- Mantener en `Main` el cierre ordenado de instrumentos y cliente, y los modos existentes. Reportar errores en español; no ocultar errores de grabación.
- Nombres de clases, métodos y campos en español; parámetros con prefijo `p`; campos `private`; textos y valores configurables en `IConstants`. No agregar dependencias.

## Business workflow

1. Sin argumentos, `Main` crea el cliente, inicia control y micrófono de forma independiente y abre `VentanaEditor`.
2. `VentanaEditor` se registra en el cliente y cada evento recibido se agrega al monitor en el hilo de Swing, recortándolo al máximo configurado.
3. Al pulsar Grabar, la ventana llama `ServicioGrabacion.iniciar()` y refleja el estado de grabación.
4. Al pulsar Detener, llama `ServicioGrabacion.detener()` y después solicita un nombre y llama `guardar(nombre)`; ante nombre inválido o repetido informa y vuelve a solicitarlo.
5. Si el usuario cancela el nombre, llama `descartar()`; al cerrar la ventana, elimina suscripciones y detiene los recursos iniciados.
