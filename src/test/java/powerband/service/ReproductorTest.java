package powerband.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import powerband.dto.EncabezadoGrabacion;
import powerband.dto.EventoMusical;
import powerband.excepciones.ArchivoDanadoException;
import powerband.excepciones.PowerBandException;
import powerband.model.ComandoSynth;
import powerband.repository.RepositorioIndice;
import powerband.repository.RepositorioLista;
import powerband.repository.RepositorioMusica;
import powerband.util.IConstants;

class ReproductorTest {
    private static final long LIMITE_ESPERA_MS = 5000L;
    private static final long TOLERANCIA_REPRODUCCION_MS = 150L;

    @TempDir
    private Path carpetaTemporal;

    @Test
    void reproduceEventosEnOrdenEnElSynthCorrectoYConservaNulos() throws Exception {
        List<EventoMusical> eventos = List.of(
            eventoOrgano(EventoMusical.Accion.NOTE_ON, 0L, 60),
            eventoPiano(20L, 48),
            eventoBajo(40L, 43),
            eventoOrgano(EventoMusical.Accion.ACTUALIZAR_PARAMETROS, 60L, 60),
            eventoOrgano(EventoMusical.Accion.NOTE_OFF, 80L, 60)
        );
        Fixture fixture = crearFixture(eventos, "Ensayo");
        try (ClienteSuperCollider cliente = crearCliente()) {
            OyenteFalso oyente = new OyenteFalso();
            ComandoFalso piano = new ComandoFalso(cliente, "piano", oyente.orden, 0L);
            ComandoFalso bajo = new ComandoFalso(cliente, "bajo", oyente.orden, 0L);
            ComandoFalso organo = new ComandoFalso(cliente, "organo", oyente.orden, 0L);
            try (Reproductor reproductor = crearReproductor(fixture, piano, bajo, organo, oyente)) {
                assertEquals(fixture.encabezado(), reproductor.cargar("Ensayo"));
                reproductor.iniciar();

                assertTrue(oyente.finalizo.await(LIMITE_ESPERA_MS, TimeUnit.MILLISECONDS));
                assertNull(oyente.error.get());
                assertFalse(oyente.detenida);
                assertFalse(reproductor.estaReproduciendo());
                assertEquals(
                    List.of("organo:NOTE_ON", "piano:DISPARO", "bajo:DISPARO",
                        "organo:ACTUALIZAR_PARAMETROS", "organo:NOTE_OFF"),
                    oyente.orden
                );

                assertEquals(1, piano.llamadas.size());
                assertLlamada(
                    piano.llamadas.get(0),
                    EventoMusical.Accion.DISPARO,
                    48,
                    220,
                    IConstants.TERCERA_MAYOR_SEMITONOS,
                    null,
                    null
                );
                assertEquals(1, bajo.llamadas.size());
                assertLlamada(
                    bajo.llamadas.get(0),
                    EventoMusical.Accion.DISPARO,
                    43,
                    450,
                    null,
                    null,
                    null
                );
                assertEquals(3, organo.llamadas.size());
                assertLlamada(
                    organo.llamadas.get(0),
                    EventoMusical.Accion.NOTE_ON,
                    60,
                    null,
                    null,
                    new float[] { 1.0f, 2.0f, 3.0f },
                    new float[] { 1.0f, 0.5f, 0.25f }
                );
                assertLlamada(
                    organo.llamadas.get(1),
                    EventoMusical.Accion.ACTUALIZAR_PARAMETROS,
                    60,
                    null,
                    null,
                    null,
                    new float[] { 0.8f, 0.4f, 0.2f }
                );
                assertLlamada(
                    organo.llamadas.get(2),
                    EventoMusical.Accion.NOTE_OFF,
                    60,
                    null,
                    null,
                    null,
                    null
                );
            }
        }
    }

    @Test
    void planificaCadaEventoDesdeElInicioSinAcumularTiempoDeEjecucion() throws Exception {
        Fixture fixture = crearFixture(
            List.of(eventoPiano(0L, 48), eventoPiano(300L, 53)),
            "Tiempos"
        );
        try (ClienteSuperCollider cliente = crearCliente()) {
            OyenteFalso oyente = new OyenteFalso();
            ComandoFalso piano = new ComandoFalso(
                cliente,
                "piano",
                oyente.orden,
                TimeUnit.MILLISECONDS.toNanos(200L)
            );
            ComandoFalso bajo = new ComandoFalso(cliente, "bajo", oyente.orden, 0L);
            ComandoFalso organo = new ComandoFalso(cliente, "organo", oyente.orden, 0L);
            try (Reproductor reproductor = crearReproductor(fixture, piano, bajo, organo, oyente)) {
                reproductor.cargar("Tiempos");
                reproductor.iniciar();

                assertTrue(oyente.finalizo.await(LIMITE_ESPERA_MS, TimeUnit.MILLISECONDS));
                assertNull(oyente.error.get());
                long intervaloMs = TimeUnit.NANOSECONDS.toMillis(
                    piano.llamadas.get(1).instanteNs() - piano.llamadas.get(0).instanteNs()
                );

                assertTrue(
                    intervaloMs >= 300L - TOLERANCIA_REPRODUCCION_MS,
                    "Intervalo observado demasiado corto: " + intervaloMs
                );
                assertTrue(
                    intervaloMs <= 300L + TOLERANCIA_REPRODUCCION_MS,
                    "El tiempo de ejecución se acumuló en el intervalo: " + intervaloMs
                );
            }
        }
    }

    @Test
    void detenerInterrumpeLaEsperaYApagaLasNotasDeOrganoActivas() throws Exception {
        Fixture fixture = crearFixture(
            List.of(
                eventoOrgano(EventoMusical.Accion.NOTE_ON, 0L, 60),
                eventoBajo(10000L, 43)
            ),
            "Detener"
        );
        try (ClienteSuperCollider cliente = crearCliente()) {
            OyenteFalso oyente = new OyenteFalso();
            ComandoFalso piano = new ComandoFalso(cliente, "piano", oyente.orden, 0L);
            ComandoFalso bajo = new ComandoFalso(cliente, "bajo", oyente.orden, 0L);
            ComandoFalso organo = new ComandoFalso(cliente, "organo", oyente.orden, 0L);
            try (Reproductor reproductor = crearReproductor(fixture, piano, bajo, organo, oyente)) {
                reproductor.cargar("Detener");
                reproductor.iniciar();
                assertTrue(organo.primeraLlamada.await(LIMITE_ESPERA_MS, TimeUnit.MILLISECONDS));

                reproductor.detener();

                assertTrue(oyente.finalizo.await(LIMITE_ESPERA_MS, TimeUnit.MILLISECONDS));
                assertNull(oyente.error.get());
                assertTrue(oyente.detenida);
                assertTrue(bajo.llamadas.isEmpty());
                assertEquals(2, organo.llamadas.size());
                assertEquals(EventoMusical.Accion.NOTE_ON, organo.llamadas.get(0).accion());
                assertEquals(EventoMusical.Accion.NOTE_OFF, organo.llamadas.get(1).accion());
            }
        }
    }

    @Test
    void parametrosDeParcialesIncompletosSeInformanComoArchivoDanado() throws Exception {
        EventoMusical eventoInvalido = new EventoMusical(
            0L,
            IConstants.SYNTH_ORGANO,
            EventoMusical.Accion.NOTE_ON,
            60,
            null,
            null,
            1.0f,
            null,
            3.0f,
            1.0f,
            0.5f,
            0.25f
        );
        Fixture fixture = crearFixture(List.of(eventoInvalido), "Invalido");
        try (ClienteSuperCollider cliente = crearCliente()) {
            OyenteFalso oyente = new OyenteFalso();
            ComandoFalso piano = new ComandoFalso(cliente, "piano", oyente.orden, 0L);
            ComandoFalso bajo = new ComandoFalso(cliente, "bajo", oyente.orden, 0L);
            ComandoFalso organo = new ComandoFalso(cliente, "organo", oyente.orden, 0L);
            try (Reproductor reproductor = crearReproductor(fixture, piano, bajo, organo, oyente)) {
                reproductor.cargar("Invalido");
                reproductor.iniciar();

                assertTrue(oyente.finalizo.await(LIMITE_ESPERA_MS, TimeUnit.MILLISECONDS));
                assertTrue(oyente.error.get() instanceof ArchivoDanadoException);
                assertTrue(oyente.orden.isEmpty());
            }
        }
    }

    private Fixture crearFixture(List<EventoMusical> pEventos, String pNombre) throws Exception {
        RepositorioMusica musica =
            new RepositorioMusica(carpetaTemporal.resolve(pNombre + ".music"));
        RepositorioIndice indice = new RepositorioIndice(
            carpetaTemporal.resolve(pNombre + ".index"),
            carpetaTemporal.resolve(pNombre + ".tmp")
        );
        RepositorioLista lista = new RepositorioLista(
            carpetaTemporal.resolve(pNombre + ".list")
        );
        long numeroEncabezado = musica.agregarEncabezadoProvisional();
        long primerComando = -1L;
        long ultimoComando = -1L;
        for (EventoMusical evento : pEventos) {
            long numeroComando = musica.agregarComando(evento);
            if (primerComando == -1L) {
                primerComando = numeroComando;
            }
            ultimoComando = numeroComando;
        }
        musica.completarEncabezado(
            numeroEncabezado,
            pNombre,
            primerComando,
            ultimoComando,
            123456789L
        );
        indice.agregar(pNombre, numeroEncabezado);
        lista.agregar(pNombre, 123456789L);
        return new Fixture(musica, indice, musica.leerEncabezado(numeroEncabezado));
    }

    private static ClienteSuperCollider crearCliente() throws Exception {
        return new ClienteSuperCollider(
            IConstants.HOST_SUPERCOLLIDER,
            IConstants.PUERTO_SUPERCOLLIDER,
            pMensaje -> { },
            System::nanoTime
        );
    }

    private static Reproductor crearReproductor(
        Fixture pFixture,
        ComandoFalso pPiano,
        ComandoFalso pBajo,
        ComandoFalso pOrgano,
        OyenteFalso pOyente
    ) {
        Reproductor reproductor = new Reproductor(
            pFixture.indice(),
            pFixture.musica(),
            pPiano,
            pBajo,
            pOrgano
        );
        reproductor.establecerOyente(pOyente);
        return reproductor;
    }

    private static EventoMusical eventoPiano(long pInstanteMs, int pNota) {
        return new EventoMusical(
            pInstanteMs,
            IConstants.SYNTH_PIANO,
            EventoMusical.Accion.DISPARO,
            pNota,
            220,
            IConstants.TERCERA_MAYOR_SEMITONOS,
            null,
            null,
            null,
            null,
            null,
            null
        );
    }

    private static EventoMusical eventoBajo(long pInstanteMs, int pNota) {
        return new EventoMusical(
            pInstanteMs,
            IConstants.SYNTH_BAJO,
            EventoMusical.Accion.DISPARO,
            pNota,
            450,
            null,
            null,
            null,
            null,
            null,
            null,
            null
        );
    }

    private static EventoMusical eventoOrgano(
        EventoMusical.Accion pAccion,
        long pInstanteMs,
        int pNota
    ) {
        boolean esNoteOn = pAccion == EventoMusical.Accion.NOTE_ON;
        boolean esActualizacion = pAccion == EventoMusical.Accion.ACTUALIZAR_PARAMETROS;
        return new EventoMusical(
            pInstanteMs,
            IConstants.SYNTH_ORGANO,
            pAccion,
            pNota,
            null,
            null,
            esNoteOn ? 1.0f : null,
            esNoteOn ? 2.0f : null,
            esNoteOn ? 3.0f : null,
            esActualizacion ? Float.valueOf(0.8f) : esNoteOn ? 1.0f : null,
            esActualizacion ? Float.valueOf(0.4f) : esNoteOn ? 0.5f : null,
            esActualizacion ? Float.valueOf(0.2f) : esNoteOn ? 0.25f : null
        );
    }

    private static void assertLlamada(
        Llamada pActual,
        EventoMusical.Accion pAccion,
        int pNota,
        Integer pDuracionMs,
        Integer pTercera,
        float[] pRatios,
        float[] pAmplitudes
    ) {
        assertEquals(pAccion, pActual.accion());
        assertEquals(pNota, pActual.nota());
        assertEquals(pDuracionMs, pActual.duracionMs());
        assertEquals(pTercera, pActual.tercera());
        if (pRatios == null) {
            assertNull(pActual.ratios());
        } else {
            assertArrayEquals(pRatios, pActual.ratios());
        }
        if (pAmplitudes == null) {
            assertNull(pActual.amplitudes());
        } else {
            assertArrayEquals(pAmplitudes, pActual.amplitudes());
        }
    }

    private record Fixture(
        RepositorioMusica musica,
        RepositorioIndice indice,
        EncabezadoGrabacion encabezado
    ) {
    }

    private record Llamada(
        EventoMusical.Accion accion,
        int nota,
        Integer duracionMs,
        Integer tercera,
        float[] ratios,
        float[] amplitudes,
        long instanteNs
    ) {
    }

    private static final class OyenteFalso implements Reproductor.Oyente {
        private final CountDownLatch finalizo = new CountDownLatch(1);
        private final List<String> orden = new ArrayList<>();
        private final AtomicReference<PowerBandException> error = new AtomicReference<>();
        private volatile boolean detenida;

        @Override
        public void alFinalizar(boolean pDetenida) {
            detenida = pDetenida;
            finalizo.countDown();
        }

        @Override
        public void alFallar(PowerBandException pError) {
            error.set(pError);
            finalizo.countDown();
        }
    }

    private static final class ComandoFalso extends ComandoSynth {
        private final String nombre;
        private final List<String> orden;
        private final long retrasoPrimeraLlamadaNs;
        private final AtomicInteger cantidadLlamadas = new AtomicInteger();
        private final CountDownLatch primeraLlamada = new CountDownLatch(1);
        private final List<Llamada> llamadas = new java.util.concurrent.CopyOnWriteArrayList<>();

        private ComandoFalso(
            ClienteSuperCollider pCliente,
            String pNombre,
            List<String> pOrden,
            long pRetrasoPrimeraLlamadaNs
        ) {
            super(pCliente);
            nombre = pNombre;
            orden = pOrden;
            retrasoPrimeraLlamadaNs = pRetrasoPrimeraLlamadaNs;
        }

        @Override
        public void ejecutar(
            EventoMusical.Accion pAccion,
            int pNota,
            Integer pDuracionMs,
            Integer pTercera,
            float[] pRatios,
            float[] pAmplitudes
        ) {
            llamadas.add(new Llamada(
                pAccion,
                pNota,
                pDuracionMs,
                pTercera,
                pRatios == null ? null : pRatios.clone(),
                pAmplitudes == null ? null : pAmplitudes.clone(),
                System.nanoTime()
            ));
            orden.add(nombre + ":" + pAccion);
            if (cantidadLlamadas.getAndIncrement() == 0) {
                primeraLlamada.countDown();
                LockSupport.parkNanos(retrasoPrimeraLlamadaNs);
            }
        }
    }
}
