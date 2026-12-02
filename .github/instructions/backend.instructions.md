---
applyTo: "src/main/java/**/*.java"
description: "Mapa del backend implementado y contratos que deben revisarse antes de editarlo"
---
# Backend

## Alcance y estructura

El código Java de producción está en `src/main/java/powerband/`. FT-3 agrega el servicio de grabación y los repositorios de música/lista; el editor Swing vive en `ui/`. La reproducción de FT-5 sigue pendiente.

- `model/`: comandos de synths; `service/`: transporte OSC, observadores y grabación; `dto/`: eventos y registros; `instrumentos/`: Bridge de dispositivos; `excepciones/`: excepciones de aplicación; `repository/`: persistencia binaria; `ui/`: editor Swing; `util/`: constantes.
- FT-1, FT-2, FT-3 y FT-4 tienen specs por capa. Revisar las specs afectadas antes de cambiar contratos.
- Pruebas automáticas sustituyen transporte, control, micrófono y reloj. No se han validado dispositivos físicos ni integración funcional con SuperCollider o con funcionalidades de Ignacio.

## Contratos y tipos implementados

- [`ComandoSynth`](../../src/main/java/powerband/model/ComandoSynth.java): implementación del Bridge; conserva `ClienteSuperCollider` y define `ejecutar(EventoMusical.Accion pAccion, int pNota, Integer pDuracionMs, Integer pTercera, float[] pRatios, float[] pAmplitudes)`.
- [`ComandoPiano`](../../src/main/java/powerband/model/ComandoPiano.java): `ComandoPiano(ClienteSuperCollider pClienteSuperCollider)`; `disparar(int pNota, int pDuracionMs, boolean pEsMayor)` y `ejecutar(EventoMusical.Accion pAccion, int pNota, Integer pDuracionMs, Integer pTercera, float[] pRatios, float[] pAmplitudes)`.
- [`ComandoBajo`](../../src/main/java/powerband/model/ComandoBajo.java): `ComandoBajo(ClienteSuperCollider pClienteSuperCollider)`; `disparar(int pNota, int pDuracionMs)` y `ejecutar(EventoMusical.Accion pAccion, int pNota, Integer pDuracionMs, Integer pTercera, float[] pRatios, float[] pAmplitudes)`.
- [`ComandoOrgano`](../../src/main/java/powerband/model/ComandoOrgano.java): `ComandoOrgano(ClienteSuperCollider pClienteSuperCollider)`; `noteOn(int pNota)`, `noteOn(int pNota, float[] pRatios, float[] pAmplitudes)`, `noteOff(int pNota)` y `ejecutar(EventoMusical.Accion pAccion, int pNota, Integer pDuracionMs, Integer pTercera, float[] pRatios, float[] pAmplitudes)`. Las acciones de órgano delegan ciclo de vida y actualización de amplitudes al cliente.
- [`ClienteSuperCollider`](../../src/main/java/powerband/service/ClienteSuperCollider.java): `ClienteSuperCollider()`, `ClienteSuperCollider(String pHost, int pPuerto)` y `ClienteSuperCollider(String pHost, int pPuerto, TransporteOsc pTransporte, LongSupplier pRelojMonotonico)`; `agregarObservador(IObservadorComandos pObservador)`, `quitarObservador(IObservadorComandos pObservador)`, `crearEvento(...)`, `crearNodo(...)`, `iniciarOrgano(...)`, `apagarOrgano(int pNota)`, `actualizarAmplitudesOrgano(int pNota, float[] pAmplitudes)` y `close()`. Las operaciones que notifican observadores declaran `PowerBandException`, permitiendo propagar fallos de persistencia del observador además de los errores OSC.
- [`TransporteOsc`](../../src/main/java/powerband/service/TransporteOsc.java): interfaz sustituible; `enviar(byte[] pMensaje)`.
- [`IObservadorComandos`](../../src/main/java/powerband/service/IObservadorComandos.java): Observer; `actualizar(EventoMusical pEvento)` declara `PowerBandException`.
- [`EventoMusical`](../../src/main/java/powerband/dto/EventoMusical.java): DTO inmutable; constructor `EventoMusical(long pInstanteMs, String pTipoSynth, Accion pAccion, int pNota, Integer pDuracionMs, Integer pTercera, Float pRatio1, Float pRatio2, Float pRatio3, Float pAmplitud1, Float pAmplitud2, Float pAmplitud3)` y getters `getInstanteMs()`, `getTipoSynth()`, `getAccion()`, `getNota()`, `getDuracionMs()`, `getTercera()`, `getRatio1()`, `getRatio2()`, `getRatio3()`, `getAmplitud1()`, `getAmplitud2()` y `getAmplitud3()`. `Accion` contiene `NOTE_ON`, `NOTE_OFF`, `DISPARO` y `ACTUALIZAR_PARAMETROS`.
- [`RegistroIndice`](../../src/main/java/powerband/dto/RegistroIndice.java): DTO inmutable de nombre y posición; constructor `RegistroIndice(String pNombre, long pPosicion)`, getters `getNombre()`/`getPosicion()`, `escribir(DataOutput pSalida)` y `leer(DataInput pEntrada)` para el formato binario fijo.
- [`Instrumento`](../../src/main/java/powerband/instrumentos/Instrumento.java): abstracción Bridge que contiene un `ComandoSynth`; declara `iniciar()` y `detener()`.
- [`InstrumentoControl`](../../src/main/java/powerband/instrumentos/InstrumentoControl.java): constructor `InstrumentoControl(ComandoSynth pComandoSynth)`; implementa `iniciar()` y `detener()`. Usa `com.studiohartman.jamepad.ControllerManager` y `ControllerState` en hilo propio, traduce botones a NOTE_ON/NOTE_OFF y actualiza amplitudes de notas activas. Sus tipos internos `BotonControl`, `EstadoControl` y `FuenteControl` definen el mapeo y el puerto sustituible; `FuenteJamepad` es el adaptador privado al dispositivo real.
- [`InstrumentoMicrofono`](../../src/main/java/powerband/instrumentos/InstrumentoMicrofono.java): constructor `InstrumentoMicrofono(ComandoSynth pComandoSynth)`; implementa `iniciar()` y `detener()`. Captura PCM mono signed de 16 bits little-endian a 44 100 Hz, calcula RMS y estima nota por cruces por cero. Sus tipos internos `CreadorFuenteAudio` y `FuenteAudio` permiten sustituir la captura; `FuenteAudioSistema` adapta `TargetDataLine`.
- [`ServicioGrabacion`](../../src/main/java/powerband/service/ServicioGrabacion.java): `ServicioGrabacion(ClienteSuperCollider pClienteSuperCollider)` usa repositorios y relojes predeterminados; el constructor completo recibe cliente, `RepositorioMusica`, `RepositorioIndice`, `RepositorioLista`, `LongSupplier` y `Clock`. Expone `iniciar()`, `actualizar(EventoMusical pEvento)`, `detener()` (devuelve si hubo comandos), `guardar(String pNombre)`, `descartar()` y `close()`. Implementa `IObservadorComandos`; sus operaciones de ciclo y notificación son sincronizadas.
- [`EncabezadoGrabacion`](../../src/main/java/powerband/dto/EncabezadoGrabacion.java) y [`RegistroLista`](../../src/main/java/powerband/dto/RegistroLista.java): records inmutables de encabezado y entrada cronológica, respectivamente.
- [`Main`](../../src/main/java/powerband/Main.java): entrada `main(String[] pArgs)`; elige demo o dispositivos y administra su cierre.
- [`IConstants`](../../src/main/java/powerband/util/IConstants.java): centraliza protocolo, host/puerto, notas, escalas, parámetros de dispositivos, formatos/rutas del índice y grabaciones, mensajes y valores de prueba; no tiene métodos públicos.
- [`PowerBandException`](../../src/main/java/powerband/excepciones/PowerBandException.java): excepción base; constructores `PowerBandException(String pMensaje)` y `PowerBandException(String pMensaje, Throwable pCausa)`.
- [`ArchivoDanadoException`](../../src/main/java/powerband/excepciones/ArchivoDanadoException.java): error de formato o acceso a archivos; constructores `ArchivoDanadoException(String pMensaje)` y `ArchivoDanadoException(String pMensaje, Throwable pCausa)`.
- [`GrabacionNoEncontradaException`](../../src/main/java/powerband/excepciones/GrabacionNoEncontradaException.java), [`NombreInvalidoException`](../../src/main/java/powerband/excepciones/NombreInvalidoException.java) y [`NombreRepetidoException`](../../src/main/java/powerband/excepciones/NombreRepetidoException.java): errores del índice; cada clase ofrece un constructor con `String pMensaje`.
- [`ConexionSynthException`](../../src/main/java/powerband/excepciones/ConexionSynthException.java): error OSC; constructores `ConexionSynthException(String pMensaje, Throwable pCausa)` y `ConexionSynthException(String pMensaje)`.
- [`DispositivoNoDisponibleException`](../../src/main/java/powerband/excepciones/DispositivoNoDisponibleException.java): error de dispositivo; constructores `DispositivoNoDisponibleException(String pMensaje)` y `DispositivoNoDisponibleException(String pMensaje, Throwable pCausa)`.
- `RepositorioMusica` y `RepositorioLista` en `repository/` implementan la persistencia musical descrita en `database.instructions.md`; `RepositorioIndice` conserva su contrato FT-4.

## Reglas al modificar

- Conservar Bridge: los instrumentos dependen de `ComandoSynth`, no de OSC ni del cliente. El cliente es UDP/OSC para `scsynth`; los mensajes usan `/s_new` y `/n_set`, con enteros y floats big-endian y strings OSC padded.
- `ClienteSuperCollider` notifica a `IObservadorComandos` luego del envío local exitoso. UDP no confirma recepción ni ejecución remota. Los timestamps de eventos son monotónicos en milisegundos.
- Las amplitudes del órgano se actualizan con `ACTUALIZAR_PARAMETROS` sobre el node ID activo; no crear nodos ni repetir NOTE_ON. Mantener serialización con note-off/retrigger.
- Los instrumentos tienen hilos y recursos independientes; fallos de dispositivo se reportan como `DispositivoNoDisponibleException`. No convertir la prueba sin hardware en afirmación de funcionamiento físico.
- `ServicioGrabacion` observa eventos sincronizadamente y delega el acceso a `RepositorioMusica`, `RepositorioIndice` y `RepositorioLista`; no duplica serialización binaria en el servicio.
- Abrir las clases de la sección anterior y las specs aprobadas de la función afectada antes de cambiar contratos. Mantener nombres/parámetros en español y constantes de aplicación en `IConstants`.
