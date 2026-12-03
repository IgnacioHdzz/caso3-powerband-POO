---
id: ft-5
layer: testing
status: approved
---

# Pruebas de carga y reproducción

## General description

- Verificar lectura incremental, distribución de eventos, temporización e interrupción de `Reproductor` sin crear una ventana, usar hardware ni enviar OSC real.

## Inputs

- Grabaciones binarias generadas dentro de `@TempDir` mediante `RepositorioMusica`, `RepositorioIndice` y `RepositorioLista`.
- `ComandoSynth` falsos para piano, bajo y órgano que registran llamadas y sus argumentos.
- Grabaciones con comandos intercalados de los tres synths, parámetros nullable y timestamps relativos conocidos.

## Outputs

- `src/test/java/powerband/service/ReproductorTest.java`, con pruebas JUnit 5 que no instancian `VentanaEditor`.
- Pruebas adicionales en `src/test/java/powerband/repository/RepositorioMusicaTest.java` para el lector incremental, si se requiere extender la cobertura de persistencia existente.

## Test criteria

- Usar `@TempDir` para aislar música, índice, lista y temporales; no leer ni modificar los archivos de producción.
- Reproducir una grabación entrega todos los eventos en orden, exactamente una vez, al falso correspondiente al synth y con acción, nota y parámetros originales, incluidos los valores `null`.
- Verificar al menos dos intervalos no nulos con reloj monotónico y una tolerancia definida como constante de la clase de prueba (no en `IConstants`); la medición comprueba los plazos desde el inicio de la reproducción y no suma el tiempo de ejecución de llamadas anteriores.
- Detener durante una espera interrumpe el hilo dentro del límite de un tiempo límite definido en la clase de prueba, evita entregar eventos posteriores y genera `NOTE_OFF` para toda nota de órgano que quedó activa.
- Una grabación ausente produce `GrabacionNoEncontradaException`; un archivo musical truncado o malformado produce `ArchivoDanadoException`. Ningún error se registra como reproducción completada.
- El lector se cierra al finalizar y al detener; las pruebas no dependen de Swing, sockets, SuperCollider ni dispositivos.

## Assets

- JUnit Jupiter 5.11.4 y Maven Surefire 3.5.2 están declarados en `pom.xml`.
- FT-3 (`specs/testing/ft-3-editor-musical-grabacion.md`) cubre el formato musical, la lista y los repositorios con `@TempDir`.
- `src/test/java/powerband/instrumentos/ComandoSynthFalso.java` es un ejemplo de doble de synth; crear o reutilizar un falso adecuado en `src/test/java/powerband/service/`.
- `IConstants.TIMEOUT_PRUEBA_MS` define el límite existente para esperas acotadas.

## Implementation guidelines

- Crear las pruebas en `src/test/java/powerband/service/` y reflejar el paquete de producción.
- Usar JUnit 5, `@TempDir`, repositorios configurados con rutas temporales y tres falsos de `ComandoSynth` que capturen instantáneas de todos los argumentos.
- Coordinar inicio, recepción de llamadas y fin mediante `CountDownLatch` o mecanismos equivalentes con timeout acotado. Para la prueba temporal, comparar instantes observados con los timestamps de grabación y la tolerancia configurable; no basar sincronización en esperas arbitrarias.
- Probar la interrupción mientras el reproductor espera y comprobar tanto la ausencia de eventos posteriores como la liberación de notas activas de órgano.
- Mantener las pruebas deterministas y sin ventana, hardware, sockets ni sintetizador real; no agregar dependencias ni modificar pruebas preexistentes.

## Business workflow

1. Crear archivos de música, índice y lista bajo `@TempDir`, y registrar eventos con tiempos y parámetros variados.
2. Construir `Reproductor` con los repositorios temporales y los tres `ComandoSynth` falsos.
3. Cargar y reproducir; esperar la señal de fin y comparar el orden, la distribución por synth, los argumentos nullable y los intervalos.
4. En una prueba separada, iniciar una reproducción con un intervalo largo, detenerla durante la espera y comprobar corte, liberación del órgano y cierre del lector.
5. Probar nombre ausente y archivo dañado, y ejecutar las pruebas focalizadas y después `mvn test`.
