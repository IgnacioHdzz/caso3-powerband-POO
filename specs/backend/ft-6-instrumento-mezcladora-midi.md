---
id: ft-6
layer: backend
status: approved
---

# Instrumento mezcladora MIDI

## General description

- Agregar `InstrumentoMezcladora` en `powerband.instrumentos` como instrumento Bridge para una mezcladora DJ MIDI.
- Traducir mensajes MIDI a disparos de acordes mediante `ComandoPiano`; el instrumento no conoce OSC ni SuperCollider.

## Inputs

- `ComandoPiano` asociado al instrumento.
- Mensajes `ShortMessage` recibidos desde el `Receiver` conectado al primer dispositivo MIDI transmisor disponible que no sea `Sequencer` ni `Synthesizer`.
- Configuración de canales, controladores, escala, duración inicial y rango, y umbral del crossfader en `IConstants`.

## Outputs

- Llamadas a `obtenerComandoSynth().ejecutar(EventoMusical.Accion.DISPARO, nota, duracionMs, tercera, null, null)`, igual que `InstrumentoMicrofono`: la tercera es 4 para mayor y 3 para menor (constantes en `IConstants`). En `Main` el instrumento se construye con un `ComandoPiano`, pero la clase solo depende de `ComandoSynth`.
- `DispositivoNoDisponibleException` si no existe un dispositivo MIDI elegible o no se puede abrir/configurar.

## Test criteria

- `iniciar()` encuentra y abre el primer dispositivo MIDI elegible, obtiene su `Transmitter` y lo conecta al `Receiver` del instrumento. Si no hay dispositivo o el elegido no se puede abrir, lanza `DispositivoNoDisponibleException`.
- `detener()` cierra el `Transmitter` y el dispositivo abierto. El instrumento no crea hilo propio; procesa los mensajes en el hilo que Java Sound MIDI use para llamar al `Receiver`.
- Un `NOTE_ON` en el canal configurado para pads, con velocidad mayor que cero y nota de pad entre 0 y 7, dispara respectivamente la escala MIDI Do mayor `{48, 50, 52, 53, 55, 57, 59, 60}`.
- `NOTE_ON` con velocidad cero y `NOTE_OFF` no disparan acordes.
- `CONTROL_CHANGE` del controlador configurado en el canal de volumen interpola linealmente la duración desde 200 ms (valor 0) hasta 2000 ms (valor 127), redondeando al milisegundo más cercano. Antes del primer cambio, la duración es 800 ms.
- `CONTROL_CHANGE` del controlador configurado en el canal del crossfader selecciona menor para valores menores que 64 y mayor para valores desde 64. El valor inicial es mayor.
- Los dos `CONTROL_CHANGE` con controlador 0 se distinguen únicamente por canal: el canal de volumen no altera la cualidad mayor/menor y el canal del crossfader no altera la duración.
- Se ignoran controladores 32 o superiores, pads en otros canales y cualquier mensaje que no esté definido en el mapeo.
- Los canales, controladores, escala, duraciones y umbral se obtienen de `IConstants`; no se agregan dependencias MIDI.
- Si `ejecutar` lanza `PowerBandException` dentro del `Receiver`, el error se informa como en `InstrumentoMicrofono` (`System.err` con `IConstants.ERROR_INTERNO_INSTRUMENTO`) y el instrumento sigue procesando los mensajes siguientes. `detener()` sin haber iniciado no falla.

## Assets

- `javax.sound.midi` de la biblioteca estándar: `MidiSystem`, `MidiDevice`, `Transmitter`, `Receiver`, `ShortMessage`, `Sequencer` y `Synthesizer`.
- `Instrumento` ya define la abstracción Bridge y `ComandoPiano.disparar(...)` el contrato del comando de piano.
- `DispositivoNoDisponibleException` ya existe en `powerband.excepciones`.

## Implementation guidelines

- Java 25; agregar `src/main/java/powerband/instrumentos/InstrumentoMezcladora.java` y las constantes FT-6 necesarias en `src/main/java/powerband/util/IConstants.java`.
- Extender `Instrumento`, conservar recursos en campos privados e implementar `iniciar()`/`detener()` conforme a su contrato. Usar `javax.sound.midi` sin librerías nuevas.
- En el callback propio del instrumento, aceptar solo los estados y canales descritos; para cada pad válido llamar únicamente a obtenerComandoSynth().ejecutar(...) con la acción DISPARO.
- Obtener y mantener el `Receiver` del instrumento de forma que las pruebas puedan entregarle mensajes sin abrir hardware. No trasladar el procesamiento a un hilo propio.
- Mantener nombres, parámetros y mensajes del proyecto en español, con prefijo `p` para cada parámetro, y propagar explícitamente fallos de dispositivo.

## Business workflow

1. `iniciar()` busca en los dispositivos MIDI el primer transmisor elegible, lo abre y conecta su transmisor al `Receiver` del instrumento.
2. El `Receiver` interpreta los mensajes recibidos, actualiza duración o cualidad cuando corresponde, e ignora mensajes ajenos al mapeo.
3. Al recibir un pad válido, obtiene su nota MIDI de la escala y llama a `ComandoPiano.disparar` con los parámetros vigentes.
4. `detener()` cierra el transmisor y el dispositivo.
