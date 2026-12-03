---
applyTo: "src/main/java/**/*.java,src/test/java/**/*.java"
description: "Estado de persistencia y guía para cambios futuros en datos"
---
# Database

## Alcance y estructura

No hay base de datos relacional, esquema, migraciones ni JDBC. El acceso a archivos binarios y el ordenamiento externo viven en `src/main/java/powerband/repository/`. Los repositorios administran `recordings.index`, `recordings.music` y `recordings.list`; FT-5 añade lectura secuencial de los comandos de una grabación.

- [`RepositorioIndice`](../../src/main/java/powerband/repository/RepositorioIndice.java) administra el índice ordenado:
  - `RepositorioIndice()` usa las rutas de `IConstants`.
  - `RepositorioIndice(Path pArchivoIndice, Path pCarpetaTemporal)` permite aislar archivos.
  - `agregar(String pNombre, long pPosicion)` normaliza y valida el nombre, rechaza duplicados, agrega la posición del encabezado y ordena el índice.
  - `buscar(String pNombre)` devuelve la posición del encabezado mediante búsqueda binaria en disco.
  - `existe(String pNombre)` consulta el mismo índice y devuelve si el nombre está presente.
- [`OrdenadorBalancedMerge`](../../src/main/java/powerband/repository/OrdenadorBalancedMerge.java) ofrece `OrdenadorBalancedMerge(Path pCarpetaTemporal)` y `ordenar(Path pArchivo)`. Usa cuatro archivos temporales, mezcla corridas alternas de dos vías y elimina los temporales al finalizar.
- [`RegistroIndice`](../../src/main/java/powerband/dto/RegistroIndice.java) es el DTO compartido por el repositorio y el ordenador; centraliza la lectura desde `DataInput` y la escritura a `DataOutput`.
- El índice contiene registros de 68 bytes: 30 caracteres UTF-16BE, relleno de espacios a la derecha y posición `long` big-endian. `IConstants` define el formato, las rutas, los temporales y los mensajes.
- [`RepositorioMusica`](../../src/main/java/powerband/repository/RepositorioMusica.java) tiene constructor predeterminado y `RepositorioMusica(Path pArchivoMusica)`. Sus métodos `agregarEncabezadoProvisional()`, `agregarComando(EventoMusical pEvento)`, `completarEncabezado(long pNumeroRegistro, String pNombre, long pPrimerRegistroComando, long pUltimoRegistroComando, long pFechaMs)`, `leerEncabezado(long pNumeroRegistro)`, `leerComandos(long pNumeroRegistroEncabezado)`, `abrirLectorComandos(EncabezadoGrabacion pEncabezado)` y `truncarHasta(long pLongitudBytes)` acceden por número de registro y offset de 96 bytes.
- `RepositorioMusica.LectorComandos` implementa `AutoCloseable`; `leerSiguiente()` devuelve un `EventoMusical` o `null` al terminar el intervalo. Lee con `DataInputStream` sobre `BufferedInputStream`, salta al primer comando y no acumula eventos.
- Cada registro de `recordings.music` mide 96 bytes. El encabezado contiene tipo, nombre UTF-16BE de 30 caracteres, primer/último registro de comando y fecha; el comando contiene timestamp relativo, código de synth, ordinal de acción, nota y parámetros. El relleno final es cero; los sentinelas nullable son `-1` para enteros y `Float.NaN` para decimales.
- [`EncabezadoGrabacion`](../../src/main/java/powerband/dto/EncabezadoGrabacion.java) contiene número, nombre, límites de comandos y fecha. `leerComandos` devuelve una lista inmutable de `EventoMusical` reconstruidos; `abrirLectorComandos` permite consumir el intervalo de manera incremental.
- [`RepositorioLista`](../../src/main/java/powerband/repository/RepositorioLista.java) tiene constructor predeterminado y `RepositorioLista(Path pArchivoLista)`, `agregar(String pNombre, long pFechaMs)` y `leerTodos()`. La lista conserva el orden de inserción y sus registros son de 68 bytes: nombre UTF-16BE de 30 caracteres y fecha `long`.
- [`RegistroLista`](../../src/main/java/powerband/dto/RegistroLista.java) es el record inmutable de nombre y fecha que devuelve `leerTodos()`.
- Las rutas configurables son `RUTA_ARCHIVO_MUSICA`, `RUTA_ARCHIVO_INDICE` y `RUTA_ARCHIVO_LISTA`; las rutas temporales del índice permanecen configuradas en `IConstants`.
- `GrabacionNoEncontradaException`, `NombreInvalidoException`, `NombreRepetidoException` y `ArchivoDanadoException` viven en `powerband.excepciones` y extienden `PowerBandException`.

## Reglas al modificar

- Revisar la spec aprobada de persistencia y las clases de `repository/` antes de cambiar formato o contratos. Mantener el índice compatible con `recordings.music`.
- Los valores largos almacenados por el índice son números de registro de encabezado; `RepositorioMusica` calcula el offset con `numeroRegistro * TAM_REGISTRO_MUSICA`.
- `ArchivoDanadoException` informa longitudes incompletas, registros inválidos y errores de E/S. Los repositorios musicales aceptan rutas por constructor para pruebas con `@TempDir`.
- El lector incremental valida que el encabezado recibido coincida con el almacenado, que el archivo mida múltiplos de 96 bytes y que el límite declarado sea válido; cierra el flujo al terminar el consumo.
- Ordenar únicamente sobre disco: no cargar registros del índice en arreglos ni listas. Durante una mezcla se mantiene a lo sumo un registro de cada archivo de entrada.
- Mantener la búsqueda binaria con offsets `medio * TAM_REGISTRO_INDICE`; validar que la longitud del archivo sea múltiplo del tamaño fijo.
- Usar `DataOutputStream` y `RandomAccessFile`, `@TempDir` en pruebas, Java 25 y solo la biblioteca estándar. No ocultar fallos de lectura, escritura o limpieza.
