---
id: ft-3
layer: database
status: approved
---

# Archivos de grabaciones musicales

## General description

- Agregar persistencia binaria de grabaciones y su lista cronológica en `recordings.music` y `recordings.list`.
- Mantener registros fijos de 96 bytes para el archivo musical y registros fijos para la lista; usar el índice existente de FT-4 para localizar encabezados.

## Inputs

- `recordings.music`: encabezados y eventos `EventoMusical` serializados secuencialmente.
- `recordings.list`: nombre de grabación de `LARGO_NOMBRE` caracteres y fecha en milisegundos, agregados al final.
- El número de registro del encabezado se entrega a `RepositorioIndice.agregar(nombre, numeroRegistroEncabezado)`.

## Outputs

- `src/main/java/powerband/repository/RepositorioMusica.java`: agrega registros, completa un encabezado por número de registro, lee un encabezado por número de registro y lee sus comandos.
- `src/main/java/powerband/repository/RepositorioLista.java`: agrega al final y permite leer los registros de la lista en su orden de archivo.
- Los tres archivos (`recordings.music`, `recordings.index`, `recordings.list`) usan rutas configurables por constructor para las pruebas.
- Registros incompletos, longitudes no divisibles por el tamaño fijo, valores de formato inválidos y errores de E/S se informan como `ArchivoDanadoException`.

## Test criteria

- Cada registro de `recordings.music` ocupa exactamente `TAM_REGISTRO_MUSICA = 96` bytes; el archivo se escribe con relleno de ceros hasta completar cada registro.
- Un encabezado contiene, en orden: tipo `ENCABEZADO` (byte), nombre de `LARGO_NOMBRE` caracteres UTF-16BE con espacios a la derecha, número de registro del primer comando (long), número de registro del último comando (long) y fecha en milisegundos (long).
- Un comando contiene, en orden: tipo `COMANDO` (byte), instante relativo en milisegundos (long), código de synth (byte), ordinal de `EventoMusical.Accion` (byte), nota (int), duración (int), tercera (int), tres ratios (float) y tres amplitudes (float). Los campos no aplicables se escriben como `VALOR_AUSENTE_ENTERO = -1` o `VALOR_AUSENTE_DECIMAL = Float.NaN`, y se leen como `null`.
- Las lecturas conservan exactamente los campos y valores nullable de los eventos escritos. Los códigos de synth distinguen piano, bajo y órgano y están definidos en `IConstants`.
- Al completar un encabezado, los números primero/último refieren a los registros de comando; la posición que almacena FT-4 es el número de registro del encabezado. El repositorio convierte números de registro a offsets de archivo con `TAM_REGISTRO_MUSICA`.
- `RepositorioMusica` lee únicamente los comandos del intervalo declarado por su encabezado. La prueba verifica que el encabezado referencia los comandos correctos y que se leen en orden.
- `RepositorioLista` conserva el orden cronológico de inserción; sus entradas tienen longitud fija, nombre rellenado con espacios y fecha de milisegundos.
- Truncar `recordings.music` a la longitud anterior al encabezado provisional elimina únicamente la grabación en curso. Los constructores de prueba no leen ni modifican rutas de producción.

## Assets

- `src/main/java/powerband/dto/EventoMusical.java` define las acciones y campos nullable a serializar.
- `src/main/java/powerband/util/IConstants.java` ya define `LARGO_NOMBRE = 30`, relleno con espacio y constantes del índice de FT-4; el formato nuevo debe agregar sus propios tamaños, códigos, sentinelas y rutas.
- `src/main/java/powerband/repository/RepositorioIndice.java` recibe `agregar(String pNombre, long pPosicion)` y `existe(String pNombre)`; su registro permanece compatible con FT-4.
- `ArchivoDanadoException` y las excepciones de nombre pertenecen a `powerband.excepciones`.

## Implementation guidelines

- Crear `RepositorioMusica.java` y `RepositorioLista.java` en `src/main/java/powerband/repository/`; colocar DTOs binarios nuevos, si se necesitan, en `src/main/java/powerband/dto/`.
- Usar `RandomAccessFile` para acceso por registro y `DataOutputStream`/`DataInput` o equivalentes estándar para serializar big-endian. El nombre ocupa exactamente `LARGO_NOMBRE` caracteres UTF-16BE, con espacios a la derecha.
- `TAM_REGISTRO_MUSICA` es 96 bytes. Después de cada estructura escrita, rellenar con bytes cero hasta el límite del registro. No alterar los tamaños ni el formato de `recordings.index`.
- Definir en `IConstants` los tipos de registro, códigos de synth, tamaños, sentinelas y rutas. Los nombres de synth y las acciones se codifican según el mapeo constante; el código de acción es `EventoMusical.Accion.ordinal()`.
- La ruta configurable del índice sigue el constructor existente `RepositorioIndice(Path pArchivoIndice, Path pCarpetaTemporal)`; ofrecer constructores con rutas para los archivos musicales y de lista sin alterar las rutas de producción.
- Convertir errores de archivo o registros malformados a `ArchivoDanadoException`; no devolver registros parciales ni ocultar la causa. No agregar dependencias.

## Business workflow

1. El repositorio de música determina el número de registro actual y agrega un encabezado provisional, seguido por los comandos que lleguen.
2. Cada escritura alinea el siguiente registro a un offset calculado como `numeroRegistro * TAM_REGISTRO_MUSICA` y completa el espacio no usado con ceros.
3. Al finalizar, `RepositorioMusica` actualiza el encabezado con `seek` y el número de registro del último comando.
4. El servicio agrega al índice el nombre y el número de registro del encabezado; el índice mantiene su búsqueda binaria y ordenamiento externo actuales.
5. `RepositorioLista` agrega nombre y fecha al final. Para cargar una grabación, los lectores consumen la lista en orden de archivo y el encabezado y comandos por número de registro.
