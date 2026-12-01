---
id: ft-3
layer: testing
status: draft
---

# Pruebas del índice de grabaciones en disco

## General description

- Verificar el formato fijo de `recordings.index`, su ordenamiento externo y las búsquedas en disco, sin depender de archivos de grabaciones compartidos.

## Inputs

- Nombres y posiciones de encabezado agregados a `RepositorioIndice` en orden deliberadamente desordenado.
- Índices temporales aislados y configurados mediante `@TempDir`.
- Archivos de entrada con cero, uno, dos y muchos registros, incluido un número impar, para `OrdenadorBalancedMerge`.

## Outputs

- Pruebas JUnit 5 en `src/test/java/powerband/repository/` para `RepositorioIndice` y `OrdenadorBalancedMerge`.
- Verificación de registros serializados de longitud fija y de posiciones `long` preservadas.

## Test criteria

- Usar `@TempDir` para que el índice y los cuatro archivos temporales de cada prueba queden aislados; no leer ni modificar los archivos de grabación de producción.
- Tras varias inserciones desordenadas, comprobar que el índice está ordenado por nombre y que conserva cada posición asociada.
- Comprobar que `buscar` encuentra cada nombre y devuelve su posición correcta; un nombre inexistente produce `GrabacionNoEncontradaException`. `existe` devuelve `true` para los nombres presentes y `false` para el ausente.
- Verificar que cada registro ocupa `TAM_REGISTRO_INDICE` bytes y contiene el nombre de longitud `LARGO_NOMBRE` en UTF-16BE, con relleno de espacios a la derecha, seguido por su posición `long`.
- Verificar que el ordenamiento produce una salida ordenada y conserva exactamente los registros para 0, 1, 2 y muchos elementos, incluyendo una cantidad impar.
- Confirmar que el algoritmo ordena mediante cuatro temporales y mantiene como máximo un registro de cada archivo de entrada en memoria; las pruebas no deben exigir colecciones de registros en producción ni comparar solo el resultado sin comprobar el archivo final.
- Un índice truncado o con tamaño no divisible por `TAM_REGISTRO_INDICE` debe producir `ArchivoDanadoException`, no un resultado válido de búsqueda.

## Assets

- JUnit Jupiter 5.11.4 y Maven Surefire 3.5.2 ya están declarados en `pom.xml`.
- Las constantes de formato y rutas del índice están en `src/main/java/powerband/util/IConstants.java`.
- La excepción base existente es `src/main/java/powerband/excepciones/PowerBandException.java`.

## Implementation guidelines

- Crear pruebas en `src/test/java/powerband/repository/`, reflejando el paquete de producción, con clases `RepositorioIndiceTest` y `OrdenadorBalancedMergeTest`.
- Usar JUnit 5 y `@TempDir`; dirigir tanto el índice como sus cuatro archivos temporales a la carpeta temporal de cada prueba, mediante los puntos de configuración o construcción disponibles en las clases.
- Comprobar el resultado desde el archivo serializado, con longitudes y posiciones exactas; evitar depender del orden de inserción o de rutas globales de producción.
- Mantener los casos deterministas, sin temporizadores, sockets ni hardware. Ejecutar las pruebas con Maven; no agregar dependencias.

## Business workflow

1. Crear archivos temporales aislados con `@TempDir` y agregar nombres en orden no lexicográfico.
2. Inspeccionar el archivo para validar longitud fija, orden y asociación nombre/posición.
3. Consultar cada nombre presente y uno ausente mediante `buscar` y `existe`.
4. Probar el ordenamiento con archivos vacíos, de uno, dos y varios registros, incluyendo tamaño impar.
5. Ejecutar las pruebas del proyecto con `mvn test`.
