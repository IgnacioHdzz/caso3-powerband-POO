---
id: ft-5
layer: backend
status: approved
---

# Cargar y reproducir grabaciones

## General description

- Implementar `Reproductor` para cargar una grabación guardada y reproducir sus comandos en un hilo de trabajo, conservando el tiempo relativo.
- Enviar cada evento al `ComandoSynth` correspondiente sin introducir dependencias con OSC ni con dispositivos.

## Inputs

- Nombre elegido por el usuario.
- `RepositorioIndice`, `RepositorioMusica` y los `ComandoSynth` de piano, bajo y órgano inyectados.
- Solicitudes para iniciar y detener la reproducción.

## Outputs

- `src/main/java/powerband/service/Reproductor.java`: resuelve el nombre con `RepositorioIndice.buscar`, lee el encabezado con `RepositorioMusica.leerEncabezado` y administra la reproducción.
- Por cada `EventoMusical` leído, llama `ejecutar` en el comando del synth correspondiente con acción, nota y parámetros grabados; los parámetros que no aplican se entregan como `null`.
- La reproducción se ejecuta en un hilo propio y usa un lector secuencial de `RepositorioMusica`; nunca materializa todos los eventos en una lista.
- El planificador usa `System.nanoTime()` y calcula cada espera contra el instante inicial de reproducción, no contra el evento anterior. La interrupción termina la espera y el procesamiento.
- Al detener o finalizar por error, envía `NOTE_OFF` a cada nota de órgano que el reproductor dejó activa y que aún no liberó. La limpieza se completa aunque se haya interrumpido el hilo.
- Expone estado y notificación de fin/error sin depender de Swing. Propaga `GrabacionNoEncontradaException` y `ArchivoDanadoException` al llamador o notificador, sin presentarlos como reproducción exitosa.

## Test criteria

- Cargar una grabación busca su nombre en el índice y conserva el encabezado leído; un nombre ausente propaga `GrabacionNoEncontradaException`.
- Reproducir entrega los eventos en el orden del archivo y cada uno llega al comando piano, bajo u órgano que corresponde a su synth, conservando acción, nota, parámetros y valores `null`.
- El reproductor espera cada timestamp relativo desde el inicio monotónico de la reproducción. Las pruebas verifican intervalos con una tolerancia definida en la prueba; el tiempo de ejecución de un comando anterior no se acumula como atraso.
- Reproducir termina al procesar el último comando, cierra el lector y notifica el fin. Un archivo malformado o un error de acceso propaga `ArchivoDanadoException`.
- Detener interrumpe una espera en curso, no entrega los comandos posteriores y libera las notas de órgano que permanecían activas.
- Un comando con un código de synth desconocido o con parámetros de arreglo incompletos indica un archivo dañado: la reproducción se detiene, libera las notas de órgano activas y propaga `ArchivoDanadoException`.

## Assets

- `src/main/java/powerband/dto/EventoMusical.java` define synth, acción y parámetros nullable.
- `src/main/java/powerband/model/ComandoSynth.java` define `ejecutar(Accion, int, Integer, Integer, float[], float[])`; `ComandoOrgano.ejecutar` procesa `NOTE_ON`, `NOTE_OFF` y `ACTUALIZAR_PARAMETROS`.
- FT-4 (`specs/database/ft-4-indice-grabaciones-disco.md`) define la búsqueda binaria y `GrabacionNoEncontradaException`.
- FT-3 (`specs/database/ft-3-editor-musical-grabacion.md`) define el encabezado, los registros de comando y `ArchivoDanadoException`.

## Implementation guidelines

- Crear `src/main/java/powerband/service/Reproductor.java`; reutilizar `RepositorioIndice` y `RepositorioMusica` en `src/main/java/powerband/repository/` para búsquedas y decodificación.
- Coordinar la vida del hilo para que no haya dos reproducciones simultáneas; `detener()` debe solicitar interrupción y dejar que la limpieza de notas ocurra en el hilo de reproducción, sin bloquear el Event Dispatch Thread.
- Calcular el plazo de cada evento como inicio monotónico + timestamp relativo. Recalcular el tiempo restante tras despertares e interrupciones espurias; no sumar duraciones de espera sucesivas.
- Convertir cada trío de ratios o amplitudes a `float[]` solo cuando los tres valores están presentes; pasar `null` si el grupo entero no aplica. Un grupo parcialmente presente es un registro inválido.
- Mantener un conjunto de notas de órgano activas únicamente tras un `NOTE_ON` ejecutado con éxito y retirarlas al ejecutar su `NOTE_OFF`; en limpieza, apagar las restantes.
- Notificar fin y errores mediante un contrato de servicio independiente de Swing. Mantener campos `private`, nombres y mensajes en español, parámetros con prefijo `p`, constantes en `src/main/java/powerband/util/IConstants.java`, Java 25 y sin dependencias nuevas.

## Business workflow

1. Al cargar, buscar el nombre en `RepositorioIndice` y obtener su encabezado de `RepositorioMusica`.
2. Al iniciar, crear el hilo de reproducción y fijar una sola vez el instante inicial con `System.nanoTime()`.
3. Abrir el lector secuencial de comandos para el intervalo del encabezado; antes de cada evento, esperar hasta el plazo absoluto correspondiente.
4. Leer y despachar cada evento al `ComandoSynth` del synth grabado, conservando los parámetros nullable y actualizando el seguimiento de notas activas del órgano.
5. Al llegar al último comando, recibir una interrupción o encontrar un error, cerrar el lector y liberar las notas de órgano que sigan activas.
6. Notificar fin o error para que la interfaz restaure su estado.
