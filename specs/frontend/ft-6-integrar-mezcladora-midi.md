---
id: ft-6
layer: frontend
status: approved
---

# Integrar mezcladora MIDI

## General description

- Integrar `InstrumentoMezcladora` con `ComandoPiano` tanto en el editor predeterminado como en el modo `--instrumentos`.
- Mantener el inicio independiente de los demás instrumentos: la falta de mezcladora no impide que los otros puedan iniciarse ni que se abra el editor.

## Inputs

- Modo de ejecución seleccionado por `Main`: editor predeterminado o `--instrumentos`.
- Disponibilidad de la mezcladora MIDI y de los demás dispositivos.
- `ClienteSuperCollider` existente para crear el `ComandoPiano`.

## Outputs

- En el editor y en `--instrumentos`, `Main` incluye `InstrumentoMezcladora` asociado a un `ComandoPiano` en la lista de instrumentos cuyo inicio se intenta independientemente.
- Errores de inicialización de la mezcladora se informan en español sin impedir que se intente iniciar control y micrófono.
- El cierre existente detiene también la mezcladora cuando alcanzó a iniciarse.

## Test criteria

- Al iniciar el editor, `Main` intenta iniciar la mezcladora además del control y el micrófono; si la mezcladora no está disponible, los otros inicios se intentan y el editor se abre.
- En `--instrumentos`, `Main` intenta iniciar la mezcladora además de los otros instrumentos; un fallo de la mezcladora no aborta los demás intentos.
- Al cerrar el editor o terminar el modo `--instrumentos`, se detiene la mezcladora iniciada con el mismo mecanismo de cierre de los demás instrumentos.
- El modo `--demo` y la selección de modos existente conservan su comportamiento.
- Las pruebas de integración no dependen de hardware MIDI real.

## Assets

- `src/main/java/powerband/Main.java` ya gestiona el editor, `--instrumentos` y el inicio independiente mediante `iniciarInstrumentosIndependientemente(...)`.
- `InstrumentoMezcladora` y sus constantes MIDI se definen en la spec `specs/backend/ft-6-instrumento-mezcladora-midi.md`.
- `ComandoPiano` y `ClienteSuperCollider` existentes proporcionan el comando y cliente para los disparos.

## Implementation guidelines

- Actualizar `src/main/java/powerband/Main.java` para agregar `InstrumentoMezcladora` tanto en `ejecutarEditor(...)` como en `ejecutarInstrumentos(...)`, construida con `new ComandoPiano(pCliente)`.
- Reutilizar `iniciarInstrumentosIndependientemente(...)` y los mecanismos de cierre existentes; no hacer depender el inicio de la mezcladora del éxito de control o micrófono ni viceversa.
- Mantener sin cambios los modos y la demo existentes, no agregar dependencias y conservar las convenciones Java del proyecto.

## Business workflow

1. `Main` crea el `ComandoPiano` para la mezcladora junto con los demás comandos correspondientes.
2. En el editor y en `--instrumentos`, agrega el instrumento a la lista de inicios independientes.
3. Si algún dispositivo no está disponible, informa ese fallo y continúa con los intentos restantes.
4. En la ruta de cierre existente, detiene todos los instrumentos que se iniciaron.
