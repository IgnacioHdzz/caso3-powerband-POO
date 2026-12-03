---
id: ft-5
layer: database
status: approved
---

# Lectura secuencial para reproducción

## General description

- Ampliar la lectura de `recordings.music` para reproducir los comandos de un encabezado uno por uno, sin cargar la grabación completa en memoria.
- Mantener compatibles los formatos existentes de música, índice y lista.

## Inputs

- Número de registro del encabezado y límites de comandos de `EncabezadoGrabacion`.
- Ruta configurable de `recordings.music`, incluida una ruta temporal para pruebas.

## Outputs

- `src/main/java/powerband/repository/RepositorioMusica.java`: ofrece un lector secuencial, cerrable, de los comandos del intervalo de un encabezado.
- El lector abre `recordings.music` mediante `DataInputStream` sobre `BufferedInputStream`, salta hasta el primer registro de comando usando `TAM_REGISTRO_MUSICA` y decodifica un `EventoMusical` por lectura hasta el último registro inclusive.
- La lectura valida límites, tipo y contenido de cada registro; errores de E/S, registros inválidos y truncamiento se informan como `ArchivoDanadoException`.
- `RepositorioLista.leerTodos()` conserva su contrato de lectura cronológica; cada `RegistroLista` incluye nombre y fecha en milisegundos.
- `RepositorioIndice.buscar` conserva la búsqueda binaria existente y devuelve el número de registro del encabezado.

## Test criteria

- El lector devuelve un evento a la vez, en orden, y termina exactamente después del último registro declarado por el encabezado; no incluye registros de otras grabaciones.
- El lector empieza en el primer registro de comando, aunque el archivo contenga encabezados y otras grabaciones antes o después del intervalo.
- Los eventos decodificados conservan synth, acción, timestamp, nota y todos los valores nullable definidos por FT-3.
- Abrir un archivo vacío, un intervalo fuera de límites, un registro de tipo incorrecto, un comando truncado o una longitud incompatible produce `ArchivoDanadoException`, no un evento parcial ni un final exitoso.
- Cerrar el lector libera el archivo, incluso si el consumidor detiene la reproducción antes de terminar el intervalo.
- `RepositorioLista.leerTodos()` conserva el orden cronológico y las fechas; `RepositorioIndice.buscar` sigue encontrando el encabezado mediante su búsqueda en disco.

## Assets

- FT-3 (`specs/database/ft-3-editor-musical-grabacion.md`) define registros fijos de 96 bytes, el formato de encabezados/comandos, sentinelas nullable y rutas configurables.
- FT-4 (`specs/database/ft-4-indice-grabaciones-disco.md`) define la búsqueda de nombre a número de registro de encabezado.
- `src/main/java/powerband/dto/EncabezadoGrabacion.java`, `EventoMusical.java` y `RegistroLista.java` son los DTO existentes.

## Implementation guidelines

- Modificar `src/main/java/powerband/repository/RepositorioMusica.java` para añadir el lector incremental, sin retirar `leerComandos` ni alterar su contrato usado por FT-3.
- Usar `DataInputStream` sobre `BufferedInputStream` para el lector; saltar bytes de forma robusta hasta `primerRegistroComando * TAM_REGISTRO_MUSICA`, y leer solo un registro de comando por llamada.
- Asegurar que el rango leído proviene del encabezado validado y que el límite final es inclusivo. Evitar `List`, arreglos o cualquier colección que acumule los eventos del intervalo.
- Reutilizar la lógica y sentinelas de serialización existentes, sin duplicar ni modificar el formato binario de 96 bytes. Convertir fallos a `ArchivoDanadoException` conservando la causa.
- Mantener los constructores con rutas usados por `@TempDir`, Java 25, biblioteca estándar, nombres y parámetros en español, y constantes de formato/rutas en `src/main/java/powerband/util/IConstants.java`.

## Business workflow

1. Recibir el `EncabezadoGrabacion` ya leído mediante el número de registro obtenido del índice.
2. Abrir el archivo musical con flujo de entrada con buffer y posicionarlo al primer comando del encabezado.
3. Decodificar y devolver un comando por solicitud hasta consumir el último número de registro declarado.
4. Cerrar el flujo al terminar o cuando el consumidor cierre anticipadamente el lector.
