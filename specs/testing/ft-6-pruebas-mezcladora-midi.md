---
id: ft-6
layer: testing
status: draft
---

# Pruebas de mezcladora MIDI

## General description

- Verificar el mapeo de mensajes MIDI de la mezcladora a disparos del piano sin conectar una mezcladora real.
- Verificar la integración de inicio independiente en `Main`.

## Inputs

- Mensajes `ShortMessage` construidos en las pruebas y entregados directamente al `Receiver` de `InstrumentoMezcladora`.
- Un `ComandoSynth` falso que registra las llamadas y argumentos de los disparos.
- Dobles de instrumentos y cliente usados por las pruebas existentes de `Main`.

## Outputs

- Pruebas JUnit 5 en `src/test/java/powerband/instrumentos/InstrumentoMezcladoraTest.java` y cobertura de integración en `src/test/java/powerband/MainTest.java`.
- Verificación observable de notas, duración, cualidad del acorde, mensajes ignorados y continuidad de inicio.

## Test criteria

- Probar pads 0 a 7 en el canal configurado, con `NOTE_ON` de velocidad positiva; cada pad registra un único disparo con su nota de escala correspondiente.
- Comprobar que `NOTE_ON` con velocidad cero y `NOTE_OFF` no registran llamadas.
- Comprobar duración inicial de 800 ms y valores extremos de la perilla: 0 produce 200 ms y 127 produce 2000 ms.
- Comprobar que el crossfader inicia en mayor, que un valor menor que 64 selecciona menor y que 64 o más selecciona mayor.
- Comprobar el aislamiento por canal del controlador 0: cambiarlo en el canal del volumen no modifica mayor/menor y cambiarlo en el canal del crossfader no modifica la duración.
- Comprobar que controladores 32 o superiores y pads en canales distintos al configurado no producen disparos ni cambios de parámetros.
- Confirmar para cada llamada capturada que el comando corresponde a `DISPARO`, lleva la nota/duración/cualidad esperadas y no recibe ratios ni amplitudes.
- Entregar los mensajes al `Receiver` sin iniciar un dispositivo MIDI real. Las pruebas no abren hardware ni sockets.
- En `MainTest`, verificar que se intenta iniciar la mezcladora en el editor y en `--instrumentos`; si falla, se intentan los demás instrumentos y el editor permanece disponible.

## Assets

- JUnit Jupiter 5.11.4 está declarado en `pom.xml`.
- `src/test/java/powerband/instrumentos/ComandoSynthFalso.java` ya registra los argumentos de `ComandoSynth.ejecutar(...)`.
- `InstrumentoMezcladora` expone su `Receiver` para pruebas sin hardware, según la spec backend de FT-6.
- `MainTest` ya contiene dobles de instrumentos y verifica el inicio independiente de los dispositivos.

## Implementation guidelines

- Usar JUnit 5 y reflejar los paquetes de producción bajo `src/test/java/powerband/`.
- Construir los `ShortMessage` con sus estados, canales, datos de nota/controlador y velocidad/valor, y entregarlos al `Receiver` del instrumento sin llamar a `iniciar()` sobre hardware.
- Usar el falso de `ComandoSynth` para verificar el despacho `DISPARO` y sus argumentos. No conectar con SuperCollider ni añadir dependencias de prueba.
- Mantener los datos de prueba en las clases de prueba y ejecutar primero `mvn -q "-Dtest=InstrumentoMezcladoraTest,MainTest" test`; después validar la suite con `mvn test`.

## Business workflow

1. Crear un comando falso y una instancia de `InstrumentoMezcladora` sin abrir dispositivos.
2. Construir y entregar mensajes MIDI al `Receiver`, comprobando las llamadas capturadas y los estados de parámetros.
3. Probar los casos de mensajes ajenos al mapeo y la separación de canales.
4. Verificar en `MainTest` el inicio independiente y ejecutar las pruebas focalizadas y la suite.
