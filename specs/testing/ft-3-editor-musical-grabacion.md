---
id: ft-3
layer: testing
status: draft
---

# Pruebas del editor y grabación musical

## General description

- Verificar el monitor Swing, el ciclo de grabación y los formatos de persistencia con archivos aislados, sin dispositivos físicos ni SuperCollider real.

## Inputs

- Eventos `EventoMusical` con combinaciones de acciones y parámetros presentes o `null`.
- Eventos concurrentes desde varios hilos y llamadas para iniciar, detener y descartar.
- Directorio temporal (`@TempDir`), rutas configurables y nombres válidos, inválidos y repetidos.

## Outputs

- Pruebas JUnit 5 en `src/test/java/powerband/ui/`, `src/test/java/powerband/service/` y `src/test/java/powerband/repository/`.
- Clases de prueba para `VentanaEditor`, `ServicioGrabacion`, `RepositorioMusica` y `RepositorioLista`.

## Test criteria

- Las pruebas de persistencia usan `@TempDir`; verifican longitud exacta de registros, relleno, orden y contenido serializado, sin depender de archivos de producción.
- El encabezado apunta al primer y último comando correctos; una grabación escrita se lee igual, incluyendo `null` codificados como sentinelas y reconstruidos como `null`.
- Un registro de encabezado o comando mide exactamente 96 bytes; la lista preserva el orden cronológico de las grabaciones agregadas.
- Descartar deja `recordings.music` con la misma longitud y bytes que antes de iniciar, y no agrega entradas al índice ni a la lista.
- Un nombre repetido o inválido no finaliza la grabación y produce la excepción FT-4 esperada; un nombre válido finaliza y agrega las referencias correctas.
- Notificaciones concurrentes no corrompen ni duplican registros; los timestamps relativos y el orden de serialización son coherentes.
- El monitor conserva como máximo `MAX_COMANDOS_MONITOR` eventos recientes y modifica los componentes Swing en el Event Dispatch Thread.
- La selección de entrada conserva `--demo` y `--instrumentos`; sin argumentos integra la apertura del editor y el inicio de instrumentos. Las pruebas no acceden a hardware ni envían datagramas OSC reales.

## Assets

- JUnit Jupiter 5.11.4 y Maven Surefire 3.5.2 están declarados en `pom.xml`.
- Las pruebas existentes usan `TransporteOscFalso`, eventos construidos directamente y fuentes sustituibles para no requerir recursos físicos.
- FT-4 define el formato y pruebas del índice, además de `NombreInvalidoException`, `NombreRepetidoException` y `ArchivoDanadoException`.

## Implementation guidelines

- Crear pruebas en `src/test/java/powerband/ui/`, `src/test/java/powerband/service/` y `src/test/java/powerband/repository/`, reflejando los paquetes de producción y usando nombres `<Clase>Test`.
- Usar `@TempDir` y rutas de constructor para aislar `recordings.music`, `recordings.index`, `recordings.list` y los temporales del índice.
- Para concurrencia, usar tareas/latches y tiempos límite acotados; no depender de `Thread.sleep` para demostrar sincronización ni de hardware, red, reloj de pared o temporizadores de UI.
- Las pruebas Swing deben ejecutar interacciones y aserciones visuales en el Event Dispatch Thread; cerrar la ventana y liberar observadores al terminar cada prueba.
- No cambiar ni deshabilitar pruebas existentes. Validar con Maven y sin agregar dependencias.

## Business workflow

1. Crear directorios de archivos temporales aislados y repositorios configurados para esas rutas.
2. Escribir una grabación con eventos variados; inspeccionar bytes, tamaño fijo, relleno, encabezado y lectura reconstruida.
3. Probar concurrencia, rechazo de nombres y descarte; confirmar que los archivos y el índice/lista conservan el estado esperado.
4. Probar en Swing el límite del monitor, el despacho al hilo de eventos y las acciones de grabar/detener/cancelar con dependencias sustituibles.
5. Ejecutar las pruebas focalizadas y después `mvn test` para verificar que FT-1, FT-2 y FT-4 siguen funcionando.
