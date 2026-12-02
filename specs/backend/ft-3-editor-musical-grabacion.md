---
id: ft-3
layer: backend
status: approved
---

# Servicio de grabación musical

## General description

- Implementar `ServicioGrabacion` como observador de los eventos enviados por `ClienteSuperCollider`.
- Persistir cada evento durante la grabación, con su instante relativo al inicio, y finalizar o descartar el registro provisional.

## Inputs

- `EventoMusical` recibido por `IObservadorComandos.actualizar`.
- Llamadas `iniciar()`, `detener()`, `guardar(String pNombre)` y `descartar()` desde `VentanaEditor`.
- `RepositorioMusica`, `RepositorioIndice` y `RepositorioLista` inyectables/configurables para aislar las rutas en pruebas.

## Outputs

- `src/main/java/powerband/service/ServicioGrabacion.java`, registrado y desregistrado en `ClienteSuperCollider`.
- `iniciar()` agrega un encabezado provisional al final de `recordings.music` y conserva el número de registro de ese encabezado y el instante monotónico de inicio.
- Mientras está activo, cada evento se escribe al recibirlo con `instanteMs - instanteInicioMs`; el evento se persiste en el mismo hilo de notificación, protegido junto con el ciclo de grabación.
- `detener()` deja de aceptar eventos desde ese instante, los eventos que lleguen después no se escriben. Conserva el número de registro del último comando.
- `guardar(nombre)` valida el nombre mediante `RepositorioIndice.existe`; un duplicado produce `NombreRepetidoException` y un nombre inválido `NombreInvalidoException`, y la grabación queda detenida a la espera de otro nombre o de `descartar()`.
- Si el nombre es válido, completa el encabezado mediante `seek`, agrega al índice el nombre y el número de registro del encabezado, y agrega al final de la lista el nombre y la fecha actual en milisegundos.
- `descartar()` trunca `recordings.music` a la longitud que tenía antes del encabezado provisional.
- Fallos de lectura o escritura se informan como `ArchivoDanadoException`, sin presentarse como una grabación completada.

## Test criteria

- `iniciar`, `actualizar`, `detener` y `descartar` coordinan correctamente llamadas concurrentes provenientes de distintos hilos de instrumentos; los métodos del servicio son `synchronized`.
- Al iniciar, se reserva un encabezado provisional al final del archivo. Cada evento recibido durante la grabación se almacena una sola vez, con el timestamp relativo correcto y todos sus parámetros.
- El encabezado completado identifica el primer y último número de registro de comando y conserva el nombre y la fecha de la grabación.
- Un nombre repetido o inválido lanza su excepción correspondiente y mantiene la grabación activa; un nombre válido registra el encabezado en el índice y agrega una entrada cronológica a la lista.
- Descartar restaura exactamente la longitud de `recordings.music` anterior a `iniciar()` y no agrega entradas al índice ni a la lista.
- Si al detener la grabación no tiene ningún comando, `detener()` la descarta y devuelve `false`, además, la ventana muestra "No se grabó ningún comando" sin pedir nombre. Si tiene comandos, devuelve `true`.
- Errores de archivos se propagan como `ArchivoDanadoException`; no se ocultan ni se informa éxito.

## Assets

- `src/main/java/powerband/service/ClienteSuperCollider.java` notifica únicamente eventos de datagramas enviados localmente con éxito; sus timestamps son monotónicos en milisegundos.
- `src/main/java/powerband/dto/EventoMusical.java` contiene synth, acción, nota, timestamp y parámetros nullable.
- FT-4 (`specs/database/ft-4-indice-grabaciones-disco.md`) define `LARGO_NOMBRE`, `RepositorioIndice`, la validación del nombre y las excepciones de nombre y archivo.
- `src/main/java/powerband/excepciones/PowerBandException.java` es la excepción base del proyecto.

## Implementation guidelines

- Crear `src/main/java/powerband/service/ServicioGrabacion.java`; delegar el acceso binario a `RepositorioMusica` y `RepositorioLista` en `src/main/java/powerband/repository/`, y la unicidad a `RepositorioIndice`.
- Los métodos que cambian o consumen el estado de grabación, incluido `actualizar`, deben ser `synchronized` para serializar notificaciones concurrentes y operaciones del usuario.
- Tomar el instante inicial de la misma escala monotónica que `EventoMusical.instanteMs`; persistir la diferencia, no el reloj de pared. La fecha del encabezado y de la lista es fecha de pared en milisegundos.
- No guardar eventos en una colección para volcarlos al detener: cada evento se persiste durante la notificación. No pasar `ClienteSuperCollider` ni conceptos OSC a los repositorios.
- Validar nombre antes de completar el encabezado. Los errores previstos de FT-4 deben conservar sus tipos; los errores de archivo deben propagarse como `ArchivoDanadoException`.
- Usar Java 25, biblioteca estándar, nombres/mensajes en español, parámetros con prefijo `p`, campos `private` y constantes de aplicación en `src/main/java/powerband/util/IConstants.java`.

## Business workflow

1. `iniciar()` guarda la longitud previa de `recordings.music`, agrega el encabezado provisional y fija su número de registro y el timestamp monotónico inicial.
2. Para cada evento notificado mientras se graba, `actualizar` calcula el timestamp relativo y escribe el registro de comando inmediatamente.
3. `detener()` deja de aceptar eventos. `guardar(nombre)` comprueba el nombre con `RepositorioIndice.existe`; los errores de nombre dejan la grabación detenida, sin cambios, para reintentar.
4. Con nombre válido, completa el encabezado con los límites de los comandos y la fecha, agrega el nombre y la posición del encabezado al índice, y escribe la entrada cronológica en `recordings.list`.
5. `descartar()` elimina encabezado y comandos de la grabación en curso al truncar `recordings.music` a la longitud guardada al comenzar.
