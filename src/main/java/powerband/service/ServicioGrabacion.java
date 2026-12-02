package powerband.service;

import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import powerband.dto.EventoMusical;
import powerband.excepciones.ArchivoDanadoException;
import powerband.excepciones.NombreRepetidoException;
import powerband.excepciones.PowerBandException;
import powerband.repository.RepositorioIndice;
import powerband.repository.RepositorioLista;
import powerband.repository.RepositorioMusica;
import powerband.util.IConstants;

public final class ServicioGrabacion implements IObservadorComandos, AutoCloseable {
    private final ClienteSuperCollider clienteSuperCollider;
    private final RepositorioMusica repositorioMusica;
    private final RepositorioIndice repositorioIndice;
    private final RepositorioLista repositorioLista;
    private final LongSupplier relojMonotonicoMs;
    private final Clock relojPared;
    private EstadoGrabacion estado;
    private long longitudAnterior;
    private long numeroRegistroEncabezado;
    private long primerRegistroComando;
    private long ultimoRegistroComando;
    private long instanteInicioMs;

    public ServicioGrabacion(ClienteSuperCollider pClienteSuperCollider) {
        this(
            pClienteSuperCollider,
            new RepositorioMusica(),
            new RepositorioIndice(),
            new RepositorioLista(),
            () -> TimeUnit.NANOSECONDS.toMillis(System.nanoTime()),
            Clock.systemDefaultZone()
        );
    }

    public ServicioGrabacion(
        ClienteSuperCollider pClienteSuperCollider,
        RepositorioMusica pRepositorioMusica,
        RepositorioIndice pRepositorioIndice,
        RepositorioLista pRepositorioLista,
        LongSupplier pRelojMonotonicoMs,
        Clock pRelojPared
    ) {
        clienteSuperCollider = Objects.requireNonNull(pClienteSuperCollider);
        repositorioMusica = Objects.requireNonNull(pRepositorioMusica);
        repositorioIndice = Objects.requireNonNull(pRepositorioIndice);
        repositorioLista = Objects.requireNonNull(pRepositorioLista);
        relojMonotonicoMs = Objects.requireNonNull(pRelojMonotonicoMs);
        relojPared = Objects.requireNonNull(pRelojPared);
        estado = EstadoGrabacion.INACTIVA;
        clienteSuperCollider.agregarObservador(this);
    }

    public synchronized void iniciar() throws ArchivoDanadoException {
        if (estado == EstadoGrabacion.GRABANDO) {
            throw new IllegalStateException(IConstants.ERROR_GRABACION_YA_ACTIVA);
        }
        if (estado == EstadoGrabacion.DETENIDA) {
            throw new IllegalStateException(IConstants.ERROR_GRABACION_YA_ACTIVA);
        }

        numeroRegistroEncabezado = repositorioMusica.agregarEncabezadoProvisional();
        longitudAnterior = numeroRegistroEncabezado * IConstants.TAM_REGISTRO_MUSICA;
        primerRegistroComando = IConstants.VALOR_AUSENTE_LONG;
        ultimoRegistroComando = IConstants.VALOR_AUSENTE_LONG;
        instanteInicioMs = relojMonotonicoMs.getAsLong();
        estado = EstadoGrabacion.GRABANDO;
    }

    @Override
    public synchronized void actualizar(EventoMusical pEvento) throws ArchivoDanadoException {
        Objects.requireNonNull(pEvento);
        if (estado != EstadoGrabacion.GRABANDO) {
            return;
        }
        long instanteRelativo;
        try {
            instanteRelativo = Math.subtractExact(pEvento.getInstanteMs(), instanteInicioMs);
        } catch (ArithmeticException pExcepcion) {
            throw new IllegalArgumentException(IConstants.ERROR_INSTANTE_GRABACION_INVALIDO, pExcepcion);
        }
        if (instanteRelativo < 0) {
            throw new IllegalArgumentException(IConstants.ERROR_INSTANTE_GRABACION_INVALIDO);
        }

        EventoMusical eventoRelativo = new EventoMusical(
            instanteRelativo,
            pEvento.getTipoSynth(),
            pEvento.getAccion(),
            pEvento.getNota(),
            pEvento.getDuracionMs(),
            pEvento.getTercera(),
            pEvento.getRatio1(),
            pEvento.getRatio2(),
            pEvento.getRatio3(),
            pEvento.getAmplitud1(),
            pEvento.getAmplitud2(),
            pEvento.getAmplitud3()
        );
        long numeroRegistroComando = repositorioMusica.agregarComando(eventoRelativo);
        if (primerRegistroComando == IConstants.VALOR_AUSENTE_LONG) {
            primerRegistroComando = numeroRegistroComando;
        }
        ultimoRegistroComando = numeroRegistroComando;
    }

    public synchronized boolean detener() throws ArchivoDanadoException {
        if (estado != EstadoGrabacion.GRABANDO) {
            throw new IllegalStateException(IConstants.ERROR_GRABACION_NO_ACTIVA);
        }
        estado = EstadoGrabacion.DETENIDA;
        if (primerRegistroComando == IConstants.VALOR_AUSENTE_LONG) {
            descartarInterno();
            return false;
        }
        return true;
    }

    public synchronized void guardar(String pNombre) throws PowerBandException {
        if (estado != EstadoGrabacion.DETENIDA) {
            throw new IllegalStateException(IConstants.ERROR_GRABACION_NO_ACTIVA);
        }
        if (repositorioIndice.existe(pNombre)) {
            throw new NombreRepetidoException(IConstants.ERROR_NOMBRE_INDICE_REPETIDO + pNombre);
        }

        String nombre = pNombre.trim();

        long fechaMs = relojPared.millis();
        repositorioMusica.completarEncabezado(
            numeroRegistroEncabezado,
            nombre,
            primerRegistroComando,
            ultimoRegistroComando,
            fechaMs
        );
        repositorioIndice.agregar(nombre, numeroRegistroEncabezado);
        repositorioLista.agregar(nombre, fechaMs);
        estado = EstadoGrabacion.INACTIVA;
    }

    public synchronized void descartar() throws ArchivoDanadoException {
        if (estado == EstadoGrabacion.INACTIVA) {
            return;
        }
        descartarInterno();
    }

    @Override
    public synchronized void close() throws ArchivoDanadoException {
        try {
            descartar();
        } finally {
            clienteSuperCollider.quitarObservador(this);
            estado = EstadoGrabacion.INACTIVA;
        }
    }

    private void descartarInterno() throws ArchivoDanadoException {
        repositorioMusica.truncarHasta(longitudAnterior);
        estado = EstadoGrabacion.INACTIVA;
        primerRegistroComando = IConstants.VALOR_AUSENTE_LONG;
        ultimoRegistroComando = IConstants.VALOR_AUSENTE_LONG;
    }

    private enum EstadoGrabacion {
        INACTIVA,
        GRABANDO,
        DETENIDA
    }
}
