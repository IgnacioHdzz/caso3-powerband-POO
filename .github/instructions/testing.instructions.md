---
applyTo: "src/test/java/**/*.java"
description: "Mapa de pruebas JUnit y dobles de FT-1/FT-2"
---
# Testing

## Proyecto y alcance

Las pruebas están en `src/test/java/powerband/`, reflejando los paquetes de producción. Se usa JUnit Jupiter 5.11.4 y Maven Surefire 3.5.2, declarados en `pom.xml`. El comando de suite es `mvn test`.

- [`ClienteSuperColliderTest`](../../src/test/java/powerband/service/ClienteSuperColliderTest.java): bytes OSC, padding, envío y eventos, IDs/nodos, errores, cierre y concurrencia.
- [`ComandoPianoTest`](../../src/test/java/powerband/model/ComandoPianoTest.java), [`ComandoBajoTest`](../../src/test/java/powerband/model/ComandoBajoTest.java) y [`ComandoOrganoTest`](../../src/test/java/powerband/model/ComandoOrganoTest.java): validación y eventos para cada synth, incluidos retrigger y `ACTUALIZAR_PARAMETROS`.
- [`InstrumentoControlTest`](../../src/test/java/powerband/instrumentos/InstrumentoControlTest.java): mapeo de botones, transiciones, pulsaciones simultáneas, palancas, liberación y desconexión.
- [`InstrumentoMicrofonoTest`](../../src/test/java/powerband/instrumentos/InstrumentoMicrofonoTest.java): PCM little-endian, RMS, umbral, flancos, enfriamiento, frecuencia y cuantización.
- [`InstrumentoMezcladoraTest`](../../src/test/java/powerband/instrumentos/InstrumentoMezcladoraTest.java): mapeo de pads y controles MIDI, separación por canal y descarte de mensajes no admitidos; entrega mensajes al `Receiver` propio sin hardware.
- [`InstrumentoTest`](../../src/test/java/powerband/instrumentos/InstrumentoTest.java): Bridge, recursos y ausencia de dispositivos.
- [`MainTest`](../../src/test/java/powerband/MainTest.java): selector, argumentos posicionales y arranque independiente de dispositivos.
- [`RepositorioIndiceTest`](../../src/test/java/powerband/repository/RepositorioIndiceTest.java): formato fijo, inserciones, búsqueda binaria, errores de nombre y archivos dañados; usa `@TempDir`.
- [`OrdenadorBalancedMergeTest`](../../src/test/java/powerband/repository/OrdenadorBalancedMergeTest.java): ordenamiento externo con 0, 1, 2, 50 y 51 registros, preservación de posiciones y limpieza de temporales; usa `@TempDir`.
- [`RepositorioMusicaTest`](../../src/test/java/powerband/repository/RepositorioMusicaTest.java): tamaño de 96 bytes, encabezado, límites de comandos, lectura equivalente, parámetros `null` y nombre inválido; usa `@TempDir`.
- [`RepositorioListaTest`](../../src/test/java/powerband/repository/RepositorioListaTest.java): tamaño fijo, lectura de nombres/fechas y orden cronológico; usa `@TempDir`.
- [`ServicioGrabacionTest`](../../src/test/java/powerband/service/ServicioGrabacionTest.java): tiempos relativos, finalización, duplicados/invalidación, descarte, lista e ingreso concurrente de eventos; usa `@TempDir`, `Clock.fixed` y transporte OSC falso.
- [`ReproductorTest`](../../src/test/java/powerband/service/ReproductorTest.java): despacho de eventos y parámetros por synth, plazos monotónicos, interrupción y liberación del órgano; usa `@TempDir`, cliente con transporte falso y comandos synth falsos.
- [`LectorOsc`](../../src/test/java/powerband/helpers/LectorOsc.java): decodifica dirección y argumentos OSC capturados; métodos públicos `static String leerDireccion(byte[] pMensaje)` y `static List<Object> leerArgumentos(byte[] pMensaje)`.
- [`TransporteOscFalso`](../../src/test/java/powerband/helpers/TransporteOscFalso.java): transporte sustituible; constructor público `TransporteOscFalso()`, métodos `void enviar(byte[] pMensaje) throws IOException`, `void fallarUnaVez(IOException pFallo)` y `List<byte[]> obtenerMensajes()`.
- [`ComandoSynthFalso`](../../src/test/java/powerband/instrumentos/ComandoSynthFalso.java): doble de `ComandoSynth`; implementa `void ejecutar(EventoMusical.Accion pAccion, int pNota, Integer pDuracionMs, Integer pTercera, float[] pRatios, float[] pAmplitudes)` y guarda una instantánea de cada llamada.
- Los dobles internos de `InstrumentoControlTest` simulan estado, bloqueo y desconexión del control; los de `InstrumentoTest` simulan fuente ausente y lectura/cierre de audio; `MainTest.InstrumentoFalso` simula disponibilidad individual. `ComandoSynthFalso.Llamada` es el record de argumentos capturados.

La validación de FT-6 ejecutó `mvn -q "-Dtest=InstrumentoMezcladoraTest" test` y `mvn test`; la suite completa pasó con 60 pruebas, sin fallos ni errores. Las pruebas de la mezcladora construyen `ShortMessage` y no verifican físicamente dispositivos MIDI; las pruebas de audio/control tampoco validan integración física con `scsynth`, el control ni el micrófono.

## Reglas para pruebas nuevas

- Mantener JUnit 5, clases `<Clase>Test` y el paquete de la clase probada.
- Para persistencia, aislar el índice y sus cuatro temporales con `@TempDir`; comprobar los bytes y resultados desde los archivos, sin depender de rutas de producción.
- Para música/lista/grabación, usar rutas bajo `@TempDir`, inspeccionar registros binarios completos y usar `Clock.fixed` y relojes monotónicos inyectados para timestamps deterministas.
- No crear sockets/hardware reales. Usar `TransporteOscFalso`, `LectorOsc`, `ComandoSynthFalso`, fuentes sustituibles y reloj monotónico inyectado donde corresponda.
- Para concurrencia/cierre, coordinar con latches y timeout acotado; evitar `Thread.sleep` para medir algoritmos o tiempo.
- Las pruebas de reproducción no crean `VentanaEditor`; utilizan repositorios temporales, `Oyente` de prueba y `ComandoSynth` falsos.
- Revisar la spec aprobada del feature y no debilitar ni omitir pruebas que fallen. Ejecutar primero pruebas focalizadas y después `mvn test` para la validación completa.
