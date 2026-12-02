---
applyTo: "src/main/java/**/*.java,src/test/java/**/*.java"
description: "Estado de persistencia y guía para cambios futuros en datos"
---
# Database

## Alcance y estructura

No hay base de datos relacional, esquema, migraciones ni JDBC. El acceso a archivos binarios y el ordenamiento externo viven en `src/main/java/powerband/repository/`. `recordings.index` es la primera persistencia implementada; `recordings.music`, `recordings.list` y la grabación/reproducción todavía no tienen repositorios.

- [`RepositorioIndice`](../../src/main/java/powerband/repository/RepositorioIndice.java) administra el índice ordenado:
  - `RepositorioIndice()` usa las rutas de `IConstants`.
  - `RepositorioIndice(Path pArchivoIndice, Path pCarpetaTemporal)` permite aislar archivos.
  - `agregar(String pNombre, long pPosicion)` normaliza y valida el nombre, rechaza duplicados, agrega la posición del encabezado y ordena el índice.
  - `buscar(String pNombre)` devuelve la posición del encabezado mediante búsqueda binaria en disco.
  - `existe(String pNombre)` consulta el mismo índice y devuelve si el nombre está presente.
- [`OrdenadorBalancedMerge`](../../src/main/java/powerband/repository/OrdenadorBalancedMerge.java) ofrece `OrdenadorBalancedMerge(Path pCarpetaTemporal)` y `ordenar(Path pArchivo)`. Usa cuatro archivos temporales, mezcla corridas alternas de dos vías y elimina los temporales al finalizar.
- [`RegistroIndice`](../../src/main/java/powerband/dto/RegistroIndice.java) es el DTO compartido por el repositorio y el ordenador; centraliza la lectura desde `DataInput` y la escritura a `DataOutput`.
- El índice contiene registros de 68 bytes: 30 caracteres UTF-16BE, relleno de espacios a la derecha y posición `long` big-endian. `IConstants` define el formato, las rutas, los temporales y los mensajes.
- `GrabacionNoEncontradaException`, `NombreInvalidoException`, `NombreRepetidoException` y `ArchivoDanadoException` viven en `powerband.excepciones` y extienden `PowerBandException`.

## Reglas al modificar

- Revisar la spec aprobada de persistencia y las clases de `repository/` antes de cambiar formato o contratos. Mantener el índice compatible con `recordings.music`.
- Ordenar únicamente sobre disco: no cargar registros del índice en arreglos ni listas. Durante una mezcla se mantiene a lo sumo un registro de cada archivo de entrada.
- Mantener la búsqueda binaria con offsets `medio * TAM_REGISTRO_INDICE`; validar que la longitud del archivo sea múltiplo del tamaño fijo.
- Usar `DataOutputStream` y `RandomAccessFile`, `@TempDir` en pruebas, Java 25 y solo la biblioteca estándar. No ocultar fallos de lectura, escritura o limpieza.
