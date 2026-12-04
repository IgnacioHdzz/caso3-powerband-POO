# Power Band

Power Band es una banda musical que se toca con dispositivos físicos y que suena gracias a SuperCollider. El programa está escrito en Java y conecta tres instrumentos, cada uno con su propio dispositivo, a tres sintetizadores. Además incluye un editor que muestra en vivo todo lo que suena, que permite grabar lo que se toca y que después puede cargar y reproducir esas grabaciones tal como se tocaron.

Este proyecto corresponde al Caso 3 del curso de Programación Orientada a Objetos del Tecnológico de Costa Rica, y lo desarrollamos Ignacio Hernández Camacho y Julian.

## Los instrumentos

Cada instrumento usa un dispositivo distinto y controla un sintetizador diferente, de modo que ninguno depende del teclado ni del mouse.

El **control de videojuegos** toca el órgano (`organ70s`). Cada botón corresponde a una nota de una escala, así que al presionarlo la nota empieza a sonar y al soltarlo se apaga. Las palancas cambian la intensidad de los parciales del órgano, por lo que el timbre se transforma mientras se toca. El control se lee con la librería Jamepad, que reconoce controles de PlayStation, de Xbox y la mayoría de los controles genéricos.

El **micrófono** toca el bajo (`stringBass`). El programa escucha el micrófono predeterminado de Windows y mide el volumen de cada bloque de sonido. Cuando el volumen supera un umbral, por ejemplo con un aplauso o un golpe, dispara una nota del bajo, y para elegir esa nota estima el tono del sonido a partir de cuántas veces la onda cruza el cero.

La **mezcladora DJ** (Hercules DJControl Starlight) toca el piano (`classicPiano`). Se conecta por USB como un dispositivo MIDI y se lee con `javax.sound.midi`, que ya viene incluido en Java. Cada pad dispara un acorde cuya nota fundamental sale de una escala de Do mayor. La perilla de volumen define cuánto dura el acorde, desde 200 hasta 2000 milisegundos, y el crossfader decide si el acorde es menor, cuando está hacia la izquierda, o mayor, cuando está hacia la derecha. Para que los pads respondan, la mezcladora debe estar en modo Hot Cue.

## Cómo ejecutarlo

Primero se necesita Java 25, Maven y SuperCollider instalados.

Antes de abrir el programa hay que preparar SuperCollider. Para eso se abre el archivo `supercollider/myband.sc` en el IDE de SuperCollider y se ejecuta el bloque principal con Ctrl + Enter. Luego, sobre la línea `~myband.load;`, se presiona Shift + Enter para cargar los tres sintetizadores, y finalmente `~myband.test;` permite comprobar que todo suena. SuperCollider debe quedar abierto mientras se usa el programa, porque Java le envía los mensajes a su servidor en `127.0.0.1:57110`. El sonido sale por la salida de audio predeterminada de Windows.

Con SuperCollider listo, el programa se abre desde la carpeta del proyecto.

```powershell
mvn compile exec:java
```

Este comando abre el editor y arranca los tres instrumentos. Si algún dispositivo no está conectado, el programa muestra un mensaje claro y los demás instrumentos siguen funcionando.

También existen otros dos modos. El primero toca una secuencia de prueba con los tres sintetizadores, lo cual sirve para comprobar el sonido sin conectar ningún dispositivo. El segundo arranca solo los instrumentos, sin abrir el editor.

```powershell
mvn compile exec:java -Dexec.args="--demo"
mvn compile exec:java -Dexec.args="--instrumentos"
```

Las pruebas automáticas se ejecutan con `mvn test`. Ninguna de ellas necesita los dispositivos reales ni SuperCollider, porque usan dispositivos y comandos simulados.

## Cómo se usa el editor

El editor muestra una lista con cada comando que llega a SuperCollider, sin importar qué instrumento lo envió. Con el botón **Grabar** empieza la grabación, y desde ese momento cada comando se guarda en disco junto con el momento exacto en que sonó. Al presionar **Detener**, el programa pide un nombre para la grabación y no permite repetir uno que ya exista.

Con el botón **Cargar** aparecen las grabaciones en el orden en que se hicieron, cada una con su fecha. Después de elegir una, el botón **Reproducir** la toca de nuevo con los mismos tiempos con que se grabó, y mientras suena se puede detener en cualquier momento. Grabar y reproducir no se pueden hacer al mismo tiempo, así que el editor desactiva el botón que no corresponde.

## Cómo está organizado el código

El código vive en el paquete `powerband` y está dividido en capas, de forma que cada una tiene una sola responsabilidad.

- `instrumentos` contiene la clase abstracta `Instrumento` y sus tres versiones, `InstrumentoControl`, `InstrumentoMicrofono` e `InstrumentoMezcladora`.
- `model` contiene los comandos de los sintetizadores, que son `ComandoSynth` y sus subclases `ComandoPiano`, `ComandoBajo` y `ComandoOrgano`.
- `service` contiene `ClienteSuperCollider`, que envía los mensajes OSC, además de `ServicioGrabacion` y `Reproductor`.
- `repository` contiene las clases que leen y escriben los archivos binarios, incluido el ordenamiento externo.
- `dto` contiene los datos que viajan entre capas, como `EventoMusical`, que representa un comando con su instante.
- `ui` contiene `VentanaEditor`, la ventana del editor.
- `excepciones` contiene las excepciones propias, que heredan todas de `PowerBandException`.
- `util` contiene `IConstants`, donde están todas las constantes del programa.

### Patrón Bridge

El enunciado pide separar los instrumentos de los comandos que llegan a los sintetizadores, y para eso usamos el patrón Bridge. Por un lado está la **abstracción**, que es `Instrumento` con sus tres subclases. Cada instrumento sabe leer su dispositivo, pero no sabe nada de SuperCollider ni de OSC. Por otro lado está la **implementación**, que es `ComandoSynth` con sus tres subclases. Cada comando sabe armar los mensajes de su sintetizador, pero no sabe de qué dispositivo vienen las órdenes.

El puente entre ambas jerarquías es una sola referencia. Cada `Instrumento` recibe un `ComandoSynth` en su constructor y solo le llama a `ejecutar(...)`, que es el método común de todos los comandos. La combinación concreta se decide en `Main`, en una línea como la siguiente.

```java
instrumentos.add(new InstrumentoMezcladora(new ComandoPiano(pCliente)));
```

Gracias a esto, si la mezcladora tuviera que tocar el bajo bastaría con cambiar `ComandoPiano` por `ComandoBajo` en esa línea, sin modificar ninguna de las dos clases. El reproductor aprovecha la misma idea, porque al reproducir una grabación entrega cada comando guardado al `ComandoSynth` que corresponde, igual que lo haría un instrumento en vivo.

### Patrón Observer

`ClienteSuperCollider` avisa a todos los observadores registrados cada vez que envía un comando, y esos observadores implementan la interfaz `IObservadorComandos`. Tanto el editor, que muestra el comando en la lista, como `ServicioGrabacion`, que lo guarda en disco cuando se está grabando, son observadores. Por eso el editor conoce todo lo que suena, venga de un instrumento o de una reproducción.

La mezcladora usa una idea parecida pero del lado de Java, porque su clase interna `ReceptorMezcladora` implementa `Receiver` y Java la llama cada vez que llega un mensaje MIDI. Por esa razón la mezcladora no necesita un hilo propio, mientras que el control y el micrófono sí lo necesitan, ya que deben leer su dispositivo en un ciclo continuo.

## Los archivos de grabaciones

Las grabaciones se guardan en tres archivos binarios cuyos registros tienen siempre el mismo tamaño. Esa condición es la que permite saltar directamente a cualquier registro multiplicando su número por el tamaño del registro. Los nombres ocupan siempre 30 caracteres en UTF-16 y, cuando son más cortos, se rellenan con espacios.

`recordings.music` guarda todas las grabaciones una tras otra, en registros de 96 bytes. Cada grabación empieza con un encabezado que tiene su nombre, el número del primer y del último registro de comandos y la fecha. Después del encabezado vienen sus comandos, y cada uno guarda el instante en milisegundos, el sintetizador, la acción, la nota y los parámetros opcionales. Cuando un parámetro no aplica se guarda un valor especial, -1 para los enteros y `NaN` para los decimales, de modo que al leerlo se recupera como nulo.

`recordings.index` es el índice ordenado por nombre. Cada registro mide 68 bytes y contiene el nombre y la posición del encabezado en `recordings.music`.

`recordings.list` guarda el nombre y la fecha de cada grabación en el orden en que se hicieron, y es lo que muestra el botón Cargar.

### Balanced Merge Sort y búsqueda binaria en disco

El enunciado prohíbe ordenar o recorrer en memoria los registros del índice, así que todo ocurre directamente sobre los archivos. Cada vez que se guarda una grabación, su entrada se agrega al final de `recordings.index` y luego `OrdenadorBalancedMerge` ordena el archivo completo con Balanced Merge Sort de dos vías. Este algoritmo primero reparte el índice en corridas, alternándolas entre dos archivos temporales. Después mezcla esas corridas de a pares hacia otros dos archivos, de manera que el largo de cada corrida se duplica en cada pasada, y repite el proceso hasta que queda una sola corrida ordenada. En ningún momento hay en memoria más de un registro por cada archivo que se está leyendo, y al terminar se borran los temporales.

Con el índice ordenado, `RepositorioIndice` encuentra un nombre con búsqueda binaria en disco. En cada paso calcula el registro del medio, salta a él con `seek(medio * 68)`, compara el nombre y descarta la mitad que no sirve. La misma búsqueda se usa antes de guardar, para impedir nombres repetidos, y al cargar, para encontrar el encabezado de la grabación elegida.

### Reproducción con buffer

Al reproducir, `RepositorioMusica` abre un lector secuencial con `BufferedInputStream` y `DataInputStream` que salta directamente al primer comando de la grabación y entrega los comandos de uno en uno. El `Reproductor` corre en su propio hilo y espera hasta el instante de cada comando medido desde el inicio de la reproducción con `System.nanoTime`. Como no mide el tiempo desde el comando anterior, los pequeños atrasos no se acumulan y la grabación suena igual que cuando se tocó. Si la reproducción se detiene, el reproductor apaga las notas del órgano que quedaron encendidas.

## Cómo lo desarrollamos

Seguimos el desarrollo guiado por especificaciones que propuso el profesor, usando GitHub Copilot con las instrucciones de la carpeta `.github`. Cada funcionalidad pasó por los mismos pasos. Primero Copilot generó un borrador de la especificación a partir de nuestra descripción, y ese borrador se guardó en un commit sin cambios. Luego lo revisamos y lo corregimos a mano, y esas correcciones quedaron en otro commit aparte, así que en el historial se puede ver exactamente qué cambiamos nosotros. Con la especificación aprobada, Copilot implementó el código y las pruebas, nosotros ejecutamos `mvn test`, probamos a mano con los dispositivos reales y finalmente marcamos la especificación como terminada.

Las especificaciones están en `specs/`, separadas por capa (`backend`, `database`, `frontend` y `testing`). Las seis funcionalidades fueron las siguientes.

- **ft-1** creó la conexión con SuperCollider y los comandos de los sintetizadores.
- **ft-2** agregó el control de videojuegos y el micrófono.
- **ft-3** construyó el editor, el monitor en vivo y la grabación.
- **ft-4** implementó el índice con Balanced Merge Sort y la búsqueda binaria en disco.
- **ft-5** añadió la carga y la reproducción.
- **ft-6** incorporó la mezcladora DJ por MIDI.

Algunas de las correcciones manuales más importantes fueron separar en ft-3 el momento de detener la grabación del momento de guardarla, porque el borrador seguía grabando mientras el usuario escribía el nombre. En ft-5 definimos que un sintetizador desconocido en el archivo se trata como un archivo dañado. En ft-6 hicimos que la mezcladora usara `ejecutar(...)` en lugar de `disparar(...)`, para que dependiera solo de `ComandoSynth` y respetara el Bridge. Además agregamos a las instrucciones de convenciones que los datos de prueba deben vivir en las clases de prueba y no en `IConstants`.

## Diagrama de clases

El diagrama muestra las dos jerarquías del patrón Bridge unidas por la referencia de `Instrumento` a `ComandoSynth`, el patrón Observer alrededor de `ClienteSuperCollider` y las clases que graban, guardan y reproducen la música. GitHub lo dibuja directamente a partir de este código Mermaid.

```mermaid
classDiagram
    direction LR

    %% Abstracción del Bridge
    class Instrumento {
        <<abstract>>
        -ComandoSynth comandoSynth
        #obtenerComandoSynth() ComandoSynth
        +iniciar()* void
        +detener()* void
    }
    class InstrumentoControl {
        -Thread hilo
        +iniciar() void
        +detener() void
    }
    class InstrumentoMicrofono {
        -Thread hilo
        +iniciar() void
        +detener() void
    }
    class InstrumentoMezcladora {
        -int duracionMs
        -boolean esMayor
        +iniciar() void
        +detener() void
    }
    class ReceptorMezcladora {
        <<clase interna>>
        +send(MidiMessage pMensaje, long pInstante) void
    }

    %% Implementación del Bridge
    class ComandoSynth {
        <<abstract>>
        -ClienteSuperCollider clienteSuperCollider
        +ejecutar(pAccion, pNota, pDuracionMs, pTercera, pRatios, pAmplitudes)* void
    }
    class ComandoPiano {
        +disparar(int pNota, int pDuracionMs, boolean pEsMayor) void
    }
    class ComandoBajo {
        +disparar(int pNota, int pDuracionMs) void
    }
    class ComandoOrgano {
        +noteOn(int pNota, float[] pRatios, float[] pAmplitudes) void
        +noteOff(int pNota) void
    }

    %% Servicios
    class ClienteSuperCollider {
        -List~IObservadorComandos~ observadores
        +agregarObservador(IObservadorComandos pObservador) void
    }
    class IObservadorComandos {
        <<interface>>
        +actualizar(EventoMusical pEvento) void
    }
    class ServicioGrabacion {
        -EstadoGrabacion estado
        +iniciar() void
        +detener() boolean
        +guardar(String pNombre) void
        +descartar() void
    }
    class Reproductor {
        -Thread hilo
        +cargar(String pNombre) EncabezadoGrabacion
        +iniciar() void
        +detener() void
    }

    %% Repositorios
    class RepositorioMusica {
        +agregarComando(EventoMusical pEvento) long
        +leerEncabezado(long pNumeroRegistro) EncabezadoGrabacion
        +abrirLectorComandos(EncabezadoGrabacion pEncabezado) LectorComandos
    }
    class RepositorioIndice {
        +agregar(String pNombre, long pPosicion) void
        +buscar(String pNombre) long
        +existe(String pNombre) boolean
    }
    class OrdenadorBalancedMerge {
        +ordenar(Path pArchivo) void
    }
    class RepositorioLista {
        +agregar(String pNombre, long pFechaMs) void
        +leerTodos() List~RegistroLista~
    }

    %% Datos e interfaz
    class EventoMusical {
        -long instanteMs
        -String tipoSynth
        -Accion accion
        -int nota
    }
    class EncabezadoGrabacion {
        <<record>>
    }
    class RegistroIndice
    class RegistroLista {
        <<record>>
    }
    class VentanaEditor
    class Main {
        +main(String[] pArgs)$ void
    }

    %% Excepciones
    class PowerBandException
    class ConexionSynthException
    class DispositivoNoDisponibleException
    class ArchivoDanadoException
    class GrabacionNoEncontradaException
    class NombreInvalidoException
    class NombreRepetidoException

    %% Herencia
    Instrumento <|-- InstrumentoControl
    Instrumento <|-- InstrumentoMicrofono
    Instrumento <|-- InstrumentoMezcladora
    ComandoSynth <|-- ComandoPiano
    ComandoSynth <|-- ComandoBajo
    ComandoSynth <|-- ComandoOrgano
    IObservadorComandos <|.. VentanaEditor
    IObservadorComandos <|.. ServicioGrabacion
    PowerBandException <|-- ConexionSynthException
    PowerBandException <|-- DispositivoNoDisponibleException
    PowerBandException <|-- ArchivoDanadoException
    PowerBandException <|-- GrabacionNoEncontradaException
    PowerBandException <|-- NombreInvalidoException
    PowerBandException <|-- NombreRepetidoException

    %% El puente del Bridge
    Instrumento "1" o-- "1" ComandoSynth : puente
    InstrumentoMezcladora *-- ReceptorMezcladora

    %% Comandos y Observer
    ComandoSynth --> ClienteSuperCollider : envía OSC
    ClienteSuperCollider "1" o-- "*" IObservadorComandos : notifica

    %% Grabación y reproducción
    ServicioGrabacion --> RepositorioMusica
    ServicioGrabacion --> RepositorioIndice
    ServicioGrabacion --> RepositorioLista
    Reproductor --> RepositorioIndice
    Reproductor --> RepositorioMusica
    Reproductor --> ComandoSynth : reenvía comandos
    RepositorioIndice --> OrdenadorBalancedMerge
    RepositorioIndice ..> RegistroIndice
    RepositorioMusica ..> EncabezadoGrabacion
    RepositorioMusica ..> EventoMusical
    RepositorioLista ..> RegistroLista

    %% Interfaz y arranque
    VentanaEditor --> ServicioGrabacion
    VentanaEditor --> Reproductor
    VentanaEditor --> RepositorioLista
    Main ..> Instrumento : crea
    Main ..> ComandoSynth : crea
    Main ..> VentanaEditor : crea
```
