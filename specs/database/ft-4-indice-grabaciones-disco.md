---
id: ft-4
layer: database
status: approved
---

# Índice de grabaciones en disco

## General description

- Implementar el acceso a `recordings.index` en `powerband.repository` y su ordenamiento externo por nombre.
- Cada registro fijo contiene un nombre de `LARGO_NOMBRE` caracteres UTF-16BE, rellenado a la derecha con espacios, y un `long` con la posición del encabezado correspondiente en `recordings.music`.
- `LARGO_NOMBRE` vale 30 caracteres, así que `TAM_REGISTRO_INDICE` = 30 × 2 bytes + 8 bytes = 68 bytes.

## Inputs

- `RepositorioIndice.agregar(String pNombre, long pPosicion)`: nombre de grabación y posición del encabezado en `recordings.music`.
- `RepositorioIndice.buscar(String pNombre)` y `RepositorioIndice.existe(String pNombre)`: nombre exacto de grabación.
- `OrdenadorBalancedMerge`: archivo índice y los cuatro archivos temporales configurados en `IConstants`.

## Outputs

- `src/main/java/powerband/repository/RepositorioIndice.java`: agrega registros al final de `recordings.index`, ordena el archivo y ofrece búsqueda binaria en disco.
- `src/main/java/powerband/repository/OrdenadorBalancedMerge.java`: ordena registros con Balanced Merge Sort de dos vías usando cuatro archivos temporales.
- `buscar` devuelve el `long` de la posición del encabezado o lanza `GrabacionNoEncontradaException`; `existe` devuelve `false` cuando no encuentra el nombre.
- `GrabacionNoEncontradaException` y `ArchivoDanadoException` en `powerband.excepciones`, ambas subclases de `PowerBandException`.

## Test criteria

- Un índice inexistente o vacío se comporta como un índice sin registros: `existe` devuelve `false` y `buscar` lanza `GrabacionNoEncontradaException`.
- Cada registro ocupa exactamente `TAM_REGISTRO_INDICE` bytes; el nombre se almacena en UTF-16BE con exactamente `LARGO_NOMBRE` caracteres y relleno de espacios a la derecha, seguido por el `long`.
- `agregar` agrega la entrada y deja el archivo completo ordenado lexicográficamente por nombre, incluso después de varias inserciones desordenadas.
- `buscar` localiza cada nombre y devuelve su posición correcta usando búsqueda binaria con `seek(medio * TAM_REGISTRO_INDICE)`; para un nombre ausente lanza `GrabacionNoEncontradaException`. `existe` comparte la búsqueda y refleja correctamente ambos resultados.
- `OrdenadorBalancedMerge` ordena cero, uno, dos y muchos registros, incluidos conteos impares; el archivo final queda ordenado y conserva todos los registros y posiciones.
- El ordenamiento distribuye inicialmente corridas de un registro alternando entre dos archivos; mezcla pares de corridas desde esos archivos hacia los otros dos, alternando salidas y duplicando el largo de corrida en cada pasada, hasta obtener una sola corrida que se copia a `recordings.index`.
- En cada mezcla mantiene en memoria como máximo un registro por archivo de entrada. No carga, ordena ni recorre registros indexados en arreglos o listas.
- Una entrada truncada, de longitud no múltiplo de `TAM_REGISTRO_INDICE`, o un fallo de lectura/escritura se informa como `ArchivoDanadoException`; no se presenta como búsqueda exitosa.

## Assets

- `.github/copilot-instructions.md` define `recordings.index`, el formato binario, la búsqueda binaria y la prohibición de ordenar registros indexados en memoria.
- `src/main/java/powerband/excepciones/PowerBandException.java` es la excepción base existente.
- `pom.xml` declara Java 25; `DataOutputStream` y `RandomAccessFile` pertenecen a la biblioteca estándar.
- `recordings.index` y las rutas de los cuatro archivos temporales se configuran en `powerband.util.IConstants`.

## Implementation guidelines

- Crear `src/main/java/powerband/repository/RepositorioIndice.java` y `OrdenadorBalancedMerge.java`; agregar en `src/main/java/powerband/util/IConstants.java` las rutas de los archivos, `LARGO_NOMBRE`, `TAM_REGISTRO_INDICE`, el relleno, los mensajes de error y los valores fijos que requiera el formato y el algoritmo.
- Mantener cada registro de tamaño fijo: escribir los caracteres con semántica UTF-16BE de `DataOutputStream.writeChars`, completar el nombre con espacios hasta `LARGO_NOMBRE` y escribir la posición con `writeLong`. Comparar nombres sin el relleno, con `String.compareTo` (distingue mayúsculas y minúsculas).
- `agregar` recorta los espacios del nombre con `trim()`. Si queda vacío o tiene más de `LARGO_NOMBRE` caracteres, lanza `NombreInvalidoException`. Si el nombre ya existe en el índice (verificado con la búsqueda binaria), lanza `NombreRepetidoException`. Si es válido, escribe la entrada al final y ordena todo el índice. Un índice ausente se trata como vacío.
- Implementar Balanced Merge Sort sobre disco con exactamente cuatro archivos temporales. Distribuir registros individuales alternadamente entre las dos entradas; en cada pasada mezclar por pares, alternar las corridas de salida entre los otros dos archivos, duplicar el largo de corrida e intercambiar entrada y salida. Si queda una corrida sin pareja, copiarla sin alterar su orden. Copiar la única corrida final a `recordings.index`.
- En la mezcla conservar en memoria solo los registros actuales de los dos archivos de entrada. No materializar registros en `List`, arreglos ni estructuras equivalentes. Cerrar todos los archivos y limpiar los temporales al completar; propagar los errores de archivo mediante `ArchivoDanadoException`, sin ocultarlos.
- La búsqueda binaria opera sobre offsets de registro con `RandomAccessFile.seek(medio * TAM_REGISTRO_INDICE)`; no recorre ni carga el índice completo en memoria.
- Las clases y métodos usan nombres en español, parámetros con prefijo `p`, campos `private` y mensajes en español. No agregar dependencias.
- `RepositorioIndice` tiene un constructor sin parámetros que usa las rutas de `IConstants`, y otro `RepositorioIndice(Path pArchivoIndice, Path pCarpetaTemporal)` para las pruebas. `OrdenadorBalancedMerge(Path pCarpetaTemporal)` crea ahí sus cuatro archivos temporales y ofrece `ordenar(Path pArchivo)`.
- Una ficha del índice se representa con la clase `dto/RegistroIndice` (nombre y posición, campos `private` con getters), compartida por `RepositorioIndice` y `OrdenadorBalancedMerge`. Sabe escribirse en un `DataOutput` y leerse de un `DataInput`, para servir tanto con `RandomAccessFile` como con `DataOutputStream`. No se repite la lectura ni la escritura en cada clase.

## Business workflow

1. `RepositorioIndice` serializa el nuevo nombre con relleno fijo y su posición, y lo agrega al final de `recordings.index`.
2. `OrdenadorBalancedMerge` distribuye las corridas iniciales de un registro entre dos temporales.
3. En cada pasada combina corridas de ambas entradas por nombre en las otras dos salidas alternadas, duplicando la longitud de corrida y rotando los archivos.
4. Cuando queda una sola corrida, la copia a `recordings.index` y limpia los archivos temporales.
5. `buscar` calcula los offsets de los registros medios con `TAM_REGISTRO_INDICE` y realiza búsqueda binaria; `existe` usa el mismo mecanismo.
