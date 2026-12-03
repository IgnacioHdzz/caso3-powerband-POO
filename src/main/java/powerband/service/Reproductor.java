package powerband.service;

import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import powerband.dto.EncabezadoGrabacion;
import powerband.dto.EventoMusical;
import powerband.excepciones.ArchivoDanadoException;
import powerband.excepciones.GrabacionNoEncontradaException;
import powerband.excepciones.NombreInvalidoException;
import powerband.excepciones.PowerBandException;
import powerband.model.ComandoSynth;
import powerband.repository.RepositorioIndice;
import powerband.repository.RepositorioMusica;
import powerband.util.IConstants;

public final class Reproductor implements AutoCloseable {
    private final RepositorioIndice repositorioIndice;
    private final RepositorioMusica repositorioMusica;
    private final ComandoSynth comandoPiano;
    private final ComandoSynth comandoBajo;
    private final ComandoSynth comandoOrgano;
    private volatile Oyente oyente;
    private EncabezadoGrabacion encabezadoCargado;
    private Thread hilo;
    private boolean detenerSolicitado;

    public Reproductor(
        RepositorioIndice pRepositorioIndice,
        RepositorioMusica pRepositorioMusica,
        ComandoSynth pComandoPiano,
        ComandoSynth pComandoBajo,
        ComandoSynth pComandoOrgano
    ) {
        repositorioIndice = Objects.requireNonNull(pRepositorioIndice);
        repositorioMusica = Objects.requireNonNull(pRepositorioMusica);
        comandoPiano = Objects.requireNonNull(pComandoPiano);
        comandoBajo = Objects.requireNonNull(pComandoBajo);
        comandoOrgano = Objects.requireNonNull(pComandoOrgano);
    }

    public void establecerOyente(Oyente pOyente) {
        oyente = Objects.requireNonNull(pOyente);
    }

    public synchronized EncabezadoGrabacion cargar(String pNombre)
        throws ArchivoDanadoException, GrabacionNoEncontradaException, NombreInvalidoException {
        if (hilo != null) {
            throw new IllegalStateException(IConstants.ERROR_REPRODUCCION_ACTIVA);
        }
        long numeroRegistro = repositorioIndice.buscar(pNombre);
        EncabezadoGrabacion encabezado = repositorioMusica.leerEncabezado(numeroRegistro);
        if (!encabezado.nombre().equals(pNombre.trim())) {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_MUSICA_DANADO);
        }
        encabezadoCargado = encabezado;
        return encabezado;
    }

    public synchronized void iniciar() {
        if (hilo != null) {
            throw new IllegalStateException(IConstants.ERROR_REPRODUCCION_ACTIVA);
        }
        if (encabezadoCargado == null) {
            throw new IllegalStateException(IConstants.ERROR_REPRODUCCION_NO_CARGADA);
        }
        if (oyente == null) {
            throw new IllegalStateException(IConstants.ERROR_OYENTE_REPRODUCCION_NO_CONFIGURADO);
        }
        detenerSolicitado = false;
        Thread nuevoHilo = new Thread(this::reproducir, IConstants.NOMBRE_HILO_REPRODUCTOR);
        hilo = nuevoHilo;
        nuevoHilo.start();
    }

    public synchronized void detener() {
        if (hilo != null) {
            detenerSolicitado = true;
            hilo.interrupt();
        }
    }

    public synchronized boolean estaReproduciendo() {
        return hilo != null;
    }

    public synchronized EncabezadoGrabacion obtenerEncabezadoCargado() {
        return encabezadoCargado;
    }

    @Override
    public void close() {
        Thread hiloDetenido;
        synchronized (this) {
            hiloDetenido = hilo;
            if (hiloDetenido == null) {
                return;
            }
            detenerSolicitado = true;
            hiloDetenido.interrupt();
        }
        if (Thread.currentThread() == hiloDetenido) {
            return;
        }
        boolean interrumpido = false;
        while (hiloDetenido.isAlive()) {
            try {
                hiloDetenido.join();
            } catch (InterruptedException pExcepcion) {
                interrumpido = true;
                hiloDetenido.interrupt();
            }
        }
        if (interrumpido) {
            Thread.currentThread().interrupt();
        }
    }

    private void reproducir() {
        Thread hiloActual = Thread.currentThread();
        Set<Integer> notasOrganoActivas = new LinkedHashSet<>();
        PowerBandException error = null;
        boolean interrumpido = false;
        long inicioNs = System.nanoTime();

        try (RepositorioMusica.LectorComandos lector =
                 repositorioMusica.abrirLectorComandos(encabezadoCargado)) {
            EventoMusical evento;
            while ((evento = lector.leerSiguiente()) != null) {
                verificarInterrupcion();
                esperarHasta(inicioNs, evento.getInstanteMs());
                verificarInterrupcion();
                despachar(evento, notasOrganoActivas);
                verificarInterrupcion();
            }
        } catch (InterruptedException pExcepcion) {
            interrumpido = true;
        } catch (PowerBandException pExcepcion) {
            error = pExcepcion;
        } finally {
            error = apagarNotasActivas(notasOrganoActivas, error);
            boolean detenido;
            synchronized (this) {
                detenido = detenerSolicitado || interrumpido;
                detenerSolicitado = false;
                if (hilo == hiloActual) {
                    hilo = null;
                }
            }
            Oyente oyenteActual = oyente;
            if (error == null) {
                oyenteActual.alFinalizar(detenido);
            } else {
                oyenteActual.alFallar(error);
            }
        }
    }

    private void despachar(EventoMusical pEvento, Set<Integer> pNotasOrganoActivas)
        throws PowerBandException {
        float[] ratios = crearArreglo(
            pEvento.getRatio1(),
            pEvento.getRatio2(),
            pEvento.getRatio3()
        );
        float[] amplitudes = crearArreglo(
            pEvento.getAmplitud1(),
            pEvento.getAmplitud2(),
            pEvento.getAmplitud3()
        );
        ComandoSynth comando;
        if (IConstants.SYNTH_PIANO.equals(pEvento.getTipoSynth())) {
            comando = comandoPiano;
        } else if (IConstants.SYNTH_BAJO.equals(pEvento.getTipoSynth())) {
            comando = comandoBajo;
        } else if (IConstants.SYNTH_ORGANO.equals(pEvento.getTipoSynth())) {
            comando = comandoOrgano;
        } else {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_REPRODUCCION_INVALIDO);
        }

        try {
            comando.ejecutar(
                pEvento.getAccion(),
                pEvento.getNota(),
                pEvento.getDuracionMs(),
                pEvento.getTercera(),
                ratios,
                amplitudes
            );
        } catch (IllegalArgumentException pExcepcion) {
            throw new ArchivoDanadoException(
                IConstants.ERROR_ARCHIVO_REPRODUCCION_INVALIDO,
                pExcepcion
            );
        }

        if (IConstants.SYNTH_ORGANO.equals(pEvento.getTipoSynth())) {
            if (pEvento.getAccion() == EventoMusical.Accion.NOTE_ON) {
                pNotasOrganoActivas.add(pEvento.getNota());
            } else if (pEvento.getAccion() == EventoMusical.Accion.NOTE_OFF) {
                pNotasOrganoActivas.remove(pEvento.getNota());
            }
        }
    }

    private PowerBandException apagarNotasActivas(
        Set<Integer> pNotasOrganoActivas,
        PowerBandException pError
    ) {
        PowerBandException error = pError;
        Iterator<Integer> iterador = pNotasOrganoActivas.iterator();
        while (iterador.hasNext()) {
            int nota = iterador.next();
            try {
                comandoOrgano.ejecutar(
                    EventoMusical.Accion.NOTE_OFF,
                    nota,
                    null,
                    null,
                    null,
                    null
                );
            } catch (PowerBandException | IllegalArgumentException pExcepcion) {
                PowerBandException errorLiberacion = pExcepcion instanceof PowerBandException
                    ? (PowerBandException) pExcepcion
                    : new ArchivoDanadoException(
                        IConstants.ERROR_ARCHIVO_REPRODUCCION_INVALIDO,
                        pExcepcion
                    );
                if (error == null) {
                    error = errorLiberacion;
                } else {
                    error.addSuppressed(errorLiberacion);
                }
            } finally {
                iterador.remove();
            }
        }
        return error;
    }

    private static float[] crearArreglo(Float pPrimero, Float pSegundo, Float pTercero)
        throws ArchivoDanadoException {
        boolean primeroNulo = pPrimero == null;
        boolean segundoNulo = pSegundo == null;
        boolean terceroNulo = pTercero == null;
        if (primeroNulo && segundoNulo && terceroNulo) {
            return null;
        }
        if (primeroNulo || segundoNulo || terceroNulo) {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_REPRODUCCION_INVALIDO);
        }
        return new float[] { pPrimero, pSegundo, pTercero };
    }

    private static void esperarHasta(long pInicioNs, long pInstanteMs)
        throws ArchivoDanadoException, InterruptedException {
        if (pInstanteMs < 0) {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_REPRODUCCION_INVALIDO);
        }
        long plazoNs;
        try {
            plazoNs = Math.addExact(
                pInicioNs,
                Math.multiplyExact(pInstanteMs, IConstants.NANOSEGUNDOS_POR_MILISEGUNDO)
            );
        } catch (ArithmeticException pExcepcion) {
            throw new ArchivoDanadoException(
                IConstants.ERROR_ARCHIVO_REPRODUCCION_INVALIDO,
                pExcepcion
            );
        }

        long restanteNs;
        while ((restanteNs = plazoNs - System.nanoTime()) > 0) {
            long esperaMs = TimeUnit.NANOSECONDS.toMillis(restanteNs);
            int restoNs = (int) (
                restanteNs - TimeUnit.MILLISECONDS.toNanos(esperaMs)
            );
            Thread.sleep(esperaMs, restoNs);
        }
    }

    private static void verificarInterrupcion() throws InterruptedException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException();
        }
    }

    public interface Oyente {
        void alFinalizar(boolean pDetenida);

        void alFallar(PowerBandException pError);
    }
}
