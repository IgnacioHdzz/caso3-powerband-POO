---
id: ft-5
layer: frontend
status: approved
---

# Cargar y reproducir grabaciones

## General description

- Extender `VentanaEditor` con selección cronológica de grabaciones, estado de grabación cargada y controles para reproducir o detener.
- Mantener la interfaz Swing responsive mientras `Reproductor` trabaja en su hilo propio.

## Inputs

- Acción del usuario para cargar, seleccionar, reproducir o detener una grabación.
- `RegistroLista` leído por `RepositorioLista`, con nombre y fecha en milisegundos.
- Encabezado devuelto por `Reproductor` al resolver el nombre seleccionado.
- Notificaciones de fin y error del servicio de reproducción.

## Outputs

- `src/main/java/powerband/ui/VentanaEditor.java`: diálogo con grabaciones en orden cronológico, mostrando nombre y fecha legible; muestra qué grabación está cargada y el estado de reproducción.
- Botón `Cargar` abre el diálogo con las entradas de `recordings.list`. Al seleccionar una, delega a `Reproductor` la búsqueda del nombre mediante `RepositorioIndice.buscar` y la lectura del encabezado mediante `RepositorioMusica.leerEncabezado`.
- Un control `Reproducir` / `Detener reproducción` inicia o interrumpe el hilo de reproducción.
- Los errores `GrabacionNoEncontradaException` y `ArchivoDanadoException` se muestran en la ventana. Al terminar o detenerse la reproducción, la interfaz vuelve al estado normal.
- La grabación y la reproducción son mutuamente excluyentes: se impide iniciar una mientras la otra está activa.

## Test criteria

- `Cargar` presenta las grabaciones en el orden de `RepositorioLista.leerTodos()` y cada opción muestra el nombre y la fecha con formato legible.
- Al elegir una entrada, la ventana identifica la grabación cargada solo después de resolver el índice y leer su encabezado; si ocurre un error, informa el problema y no muestra una carga exitosa.
- El control cambia de `Reproducir` a `Detener reproducción` al iniciar y vuelve al estado normal cuando la reproducción termina, falla o es detenida.
- Mientras se graba, reproducir está deshabilitado; mientras se reproduce, grabar está deshabilitado. La ventana no inicia operaciones simultáneas.
- Las notificaciones del hilo de reproducción actualizan Swing mediante `SwingUtilities.invokeLater`; el monitor y el cierre existentes conservan su comportamiento.
- Mientras no haya una grabación cargada, `Reproducir` está deshabilitado.

## Assets

- FT-3 (`specs/frontend/ft-3-editor-musical-grabacion.md`) define el editor actual y el ciclo de grabación.
- `src/main/java/powerband/dto/RegistroLista.java` contiene el nombre y la fecha en milisegundos.
- `src/main/java/powerband/service/Reproductor.java` administra la carga y reproducción; `RepositorioLista` proporciona el orden cronológico.
- `src/main/java/powerband/util/IConstants.java` centraliza textos, formato de fecha y estados visibles.

## Implementation guidelines

- Modificar `src/main/java/powerband/ui/VentanaEditor.java` y el cableado de dependencias en `src/main/java/powerband/Main.java`; conservar el monitor, el Observer, el flujo de grabación y los modos de ejecución existentes.
- Usar Swing y el Event Dispatch Thread para abrir/actualizar componentes. La reproducción y las lecturas no deben ejecutarse en el hilo de eventos.
- Formatear `fechaMs` como fecha/hora local legible (patrón `dd/MM/yyyy HH:mm:ss`), centralizando el patrón y textos nuevos en `IConstants`; presentar las opciones sin reordenar las entradas del repositorio.
- Aplicar la exclusión mutua mediante el estado actual de grabación/reproducción y actualizar botones y etiquetas al recibir notificaciones del servicio.
- Mostrar errores en español sin ocultar la causa; mantener nombres/parámetros en español con prefijo `p`, campos `private`, Java 25 y sin nuevas dependencias.

## Business workflow

1. El usuario pulsa `Cargar`; la ventana lee todas las entradas de `recordings.list` en su orden de archivo y presenta nombre y fecha formateada.
2. El usuario elige una grabación; la ventana pide a `Reproductor` resolver el nombre en el índice y leer el encabezado, y actualiza la etiqueta de grabación cargada.
3. Al pulsar `Reproducir`, la ventana impide la acción si está grabando y solicita al servicio iniciar el hilo; cambia el control a `Detener reproducción`.
4. Al detener, o al recibir fin/error, la ventana solicita detener cuando corresponde y restablece los controles en el Event Dispatch Thread.
5. Mientras la reproducción está activa, la ventana impide iniciar la grabación; durante una grabación activa, impide iniciar la reproducción.
