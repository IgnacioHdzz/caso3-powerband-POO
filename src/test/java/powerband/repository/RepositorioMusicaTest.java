package powerband.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import powerband.dto.EncabezadoGrabacion;
import powerband.dto.EventoMusical;
import powerband.excepciones.ArchivoDanadoException;
import powerband.excepciones.NombreInvalidoException;
import powerband.util.IConstants;

class RepositorioMusicaTest {
    private static final String NOMBRE_GRABACION = "Ensayo";
    private static final long FECHA_GRABACION_MS = 123456789L;

    @TempDir
    private Path carpetaTemporal;

    @Test
    void persisteRegistrosFijosYLeeEncabezadoYComandos() throws Exception {
        Path rutaMusica = carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_MUSICA);
        RepositorioMusica repositorio = new RepositorioMusica(rutaMusica);
        long numeroEncabezado = repositorio.agregarEncabezadoProvisional();
        EventoMusical eventoConNulos = new EventoMusical(
            12L,
            IConstants.SYNTH_ORGANO,
            EventoMusical.Accion.NOTE_ON,
            60,
            null,
            null,
            IConstants.RATIO_DEFAULT_1,
            IConstants.RATIO_DEFAULT_2,
            IConstants.RATIO_DEFAULT_3,
            null,
            IConstants.AMPLITUD_DEFAULT_2,
            null
        );
        EventoMusical eventoCompleto = new EventoMusical(
            35L,
            IConstants.SYNTH_PIANO,
            EventoMusical.Accion.DISPARO,
            48,
            450,
            IConstants.TERCERA_MAYOR_SEMITONOS,
            null,
            null,
            null,
            null,
            null,
            null
        );
        long primerComando = repositorio.agregarComando(eventoConNulos);
        long ultimoComando = repositorio.agregarComando(eventoCompleto);
        repositorio.completarEncabezado(
            numeroEncabezado,
            NOMBRE_GRABACION,
            primerComando,
            ultimoComando,
            FECHA_GRABACION_MS
        );

        assertEquals(
            3L * IConstants.TAM_REGISTRO_MUSICA,
            Files.size(rutaMusica)
        );
        assertEquals(
            new EncabezadoGrabacion(
                numeroEncabezado,
                NOMBRE_GRABACION,
                primerComando,
                ultimoComando,
                FECHA_GRABACION_MS
            ),
            repositorio.leerEncabezado(numeroEncabezado)
        );

        List<EventoMusical> comandosLeidos = repositorio.leerComandos(numeroEncabezado);
        assertEquals(2, comandosLeidos.size());
        assertEventoIgual(eventoConNulos, comandosLeidos.get(0));
        assertEventoIgual(eventoCompleto, comandosLeidos.get(1));
        assertNull(comandosLeidos.get(0).getDuracionMs());
        assertNull(comandosLeidos.get(0).getAmplitud1());
        assertNull(comandosLeidos.get(0).getAmplitud3());
        assertNull(comandosLeidos.get(1).getRatio1());
    }

    @Test
    void rechazaNombreInvalidoAlCompletarEncabezado() throws Exception {
        RepositorioMusica repositorio =
            new RepositorioMusica(carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_MUSICA));
        long numeroEncabezado = repositorio.agregarEncabezadoProvisional();
        long numeroComando = repositorio.agregarComando(eventoPiano());

        org.junit.jupiter.api.Assertions.assertThrows(
            NombreInvalidoException.class,
            () -> repositorio.completarEncabezado(
                numeroEncabezado,
                " ",
                numeroComando,
                numeroComando,
                FECHA_GRABACION_MS
            )
        );
    }

    @Test
    void lectorSecuencialLeeSoloLosComandosDelEncabezado() throws Exception {
        RepositorioMusica repositorio =
            new RepositorioMusica(carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_MUSICA));
        long primerEncabezado = repositorio.agregarEncabezadoProvisional();
        EventoMusical primero = eventoPiano();
        EventoMusical segundo = new EventoMusical(
            25L,
            IConstants.SYNTH_BAJO,
            EventoMusical.Accion.DISPARO,
            43,
            450,
            null,
            null,
            null,
            null,
            null,
            null,
            null
        );
        long primerComando = repositorio.agregarComando(primero);
        long ultimoComando = repositorio.agregarComando(segundo);
        repositorio.completarEncabezado(
            primerEncabezado,
            NOMBRE_GRABACION,
            primerComando,
            ultimoComando,
            FECHA_GRABACION_MS
        );

        long segundoEncabezado = repositorio.agregarEncabezadoProvisional();
        long comandoOtraGrabacion = repositorio.agregarComando(eventoPiano());
        repositorio.completarEncabezado(
            segundoEncabezado,
            "Otra",
            comandoOtraGrabacion,
            comandoOtraGrabacion,
            FECHA_GRABACION_MS
        );

        try (RepositorioMusica.LectorComandos lector =
                 repositorio.abrirLectorComandos(repositorio.leerEncabezado(primerEncabezado))) {
            assertEventoIgual(primero, lector.leerSiguiente());
            assertEventoIgual(segundo, lector.leerSiguiente());
            assertNull(lector.leerSiguiente());
        }
    }

    @Test
    void lectorSecuencialRechazaLimitesQueNoCoincidenConElEncabezado() throws Exception {
        RepositorioMusica repositorio =
            new RepositorioMusica(carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_MUSICA));
        long numeroEncabezado = repositorio.agregarEncabezadoProvisional();
        long numeroComando = repositorio.agregarComando(eventoPiano());
        repositorio.completarEncabezado(
            numeroEncabezado,
            NOMBRE_GRABACION,
            numeroComando,
            numeroComando,
            FECHA_GRABACION_MS
        );
        EncabezadoGrabacion encabezado = repositorio.leerEncabezado(numeroEncabezado);
        EncabezadoGrabacion encabezadoConLimiteAlterado = new EncabezadoGrabacion(
            encabezado.numeroRegistro(),
            encabezado.nombre(),
            encabezado.primerRegistroComando(),
            encabezado.ultimoRegistroComando() + 1,
            encabezado.fechaMs()
        );

        org.junit.jupiter.api.Assertions.assertThrows(
            ArchivoDanadoException.class,
            () -> repositorio.abrirLectorComandos(encabezadoConLimiteAlterado)
        );
    }

    private static EventoMusical eventoPiano() {
        return new EventoMusical(
            1L,
            IConstants.SYNTH_PIANO,
            EventoMusical.Accion.DISPARO,
            60,
            200,
            IConstants.TERCERA_MENOR_SEMITONOS,
            null,
            null,
            null,
            null,
            null,
            null
        );
    }

    private static void assertEventoIgual(EventoMusical pEsperado, EventoMusical pActual) {
        assertEquals(pEsperado.getInstanteMs(), pActual.getInstanteMs());
        assertEquals(pEsperado.getTipoSynth(), pActual.getTipoSynth());
        assertEquals(pEsperado.getAccion(), pActual.getAccion());
        assertEquals(pEsperado.getNota(), pActual.getNota());
        assertEquals(pEsperado.getDuracionMs(), pActual.getDuracionMs());
        assertEquals(pEsperado.getTercera(), pActual.getTercera());
        assertEquals(pEsperado.getRatio1(), pActual.getRatio1());
        assertEquals(pEsperado.getRatio2(), pActual.getRatio2());
        assertEquals(pEsperado.getRatio3(), pActual.getRatio3());
        assertEquals(pEsperado.getAmplitud1(), pActual.getAmplitud1());
        assertEquals(pEsperado.getAmplitud2(), pActual.getAmplitud2());
        assertEquals(pEsperado.getAmplitud3(), pActual.getAmplitud3());
    }
}
