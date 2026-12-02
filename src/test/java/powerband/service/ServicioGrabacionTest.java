package powerband.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import powerband.dto.EncabezadoGrabacion;
import powerband.dto.EventoMusical;
import powerband.dto.RegistroLista;
import powerband.excepciones.NombreInvalidoException;
import powerband.excepciones.NombreRepetidoException;
import powerband.helpers.TransporteOscFalso;
import powerband.repository.RepositorioIndice;
import powerband.repository.RepositorioLista;
import powerband.repository.RepositorioMusica;
import powerband.util.IConstants;

class ServicioGrabacionTest {
    private static final long FECHA_GRABACION_MS = 123456789L;

    @TempDir
    private Path carpetaTemporal;

    @Test
    void persisteEventosRelativosYCompletaEncabezadoIndiceYLista() throws Exception {
        try (ClienteSuperCollider cliente = crearCliente();
             ServicioGrabacion servicio = crearServicio(cliente, new AtomicLong(1000L))) {
            servicio.iniciar();
            servicio.actualizar(eventoBajo(1020L, 36));
            servicio.actualizar(eventoPiano(1055L, 48));

            assertTrue(servicio.detener());
            servicio.guardar("Toma");

            RepositorioMusica musica = crearRepositorioMusica();
            EncabezadoGrabacion encabezado = musica.leerEncabezado(0);
            assertEquals("Toma", encabezado.nombre());
            assertEquals(1L, encabezado.primerRegistroComando());
            assertEquals(2L, encabezado.ultimoRegistroComando());
            assertEquals(FECHA_GRABACION_MS, encabezado.fechaMs());
            List<EventoMusical> comandos = musica.leerComandos(0);
            assertEquals(20L, comandos.get(0).getInstanteMs());
            assertEquals(55L, comandos.get(1).getInstanteMs());
            assertEquals(IConstants.SYNTH_BAJO, comandos.get(0).getTipoSynth());
            assertEquals(IConstants.SYNTH_PIANO, comandos.get(1).getTipoSynth());
            assertEquals(0L, crearRepositorioIndice().buscar("Toma"));
            assertEquals(
                List.of(new RegistroLista("Toma", FECHA_GRABACION_MS)),
                crearRepositorioLista().leerTodos()
            );
        }
    }

    @Test
    void permiteReintentarNombreInvalidoORepetidoSinPerderLaGrabacionDetenida() throws Exception {
        RepositorioIndice indice = crearRepositorioIndice();
        indice.agregar("Existente", 0L);
        try (ClienteSuperCollider cliente = crearCliente();
             ServicioGrabacion servicio = crearServicio(cliente, new AtomicLong(2000L))) {
            servicio.iniciar();
            servicio.actualizar(eventoBajo(2001L, 43));
            assertTrue(servicio.detener());

            assertThrows(NombreRepetidoException.class, () -> servicio.guardar("Existente"));
            assertThrows(NombreInvalidoException.class, () -> servicio.guardar(" "));
            servicio.guardar("Nueva");

            assertTrue(indice.existe("Nueva"));
        }
    }

    @Test
    void descartaGrabacionSinComandosYConservaElContenidoAnterior() throws Exception {
        RepositorioMusica musica = crearRepositorioMusica();
        long encabezadoPrevio = musica.agregarEncabezadoProvisional();
        long numeroComandoPrevio = musica.agregarComando(eventoBajo(1L, 36));
        musica.completarEncabezado(encabezadoPrevio, "Anterior", numeroComandoPrevio, numeroComandoPrevio, 2L);
        byte[] contenidoPrevio = Files.readAllBytes(carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_MUSICA));

        try (ClienteSuperCollider cliente = crearCliente();
             ServicioGrabacion servicio = crearServicio(cliente, new AtomicLong(3000L))) {
            servicio.iniciar();

            assertFalse(servicio.detener());
            assertEquals(
                contenidoPrevio.length,
                Files.size(carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_MUSICA))
            );
            assertEquals(
                crearRepositorioMusica().leerEncabezado(0),
                musica.leerEncabezado(0)
            );
            assertTrue(java.util.Arrays.equals(
                contenidoPrevio,
                Files.readAllBytes(carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_MUSICA))
            ));
        }
    }

    @Test
    void serializaNotificacionesConcurrentesSinPerderComandos() throws Exception {
        try (ClienteSuperCollider cliente = crearCliente();
             ServicioGrabacion servicio = crearServicio(cliente, new AtomicLong(4000L));
             ExecutorService ejecutor = Executors.newFixedThreadPool(IConstants.HILOS_PRUEBA_CONCURRENCIA)) {
            servicio.iniciar();
            List<Future<?>> tareas = new ArrayList<>();
            for (int indice = 0; indice < IConstants.CANTIDAD_COMANDOS_CONCURRENTES; indice++) {
                int nota = indice;
                tareas.add(ejecutor.submit(() -> {
                    try {
                        servicio.actualizar(eventoBajo(4001L, nota));
                    } catch (Exception pExcepcion) {
                        throw new IllegalStateException(pExcepcion);
                    }
                }));
            }
            for (Future<?> tarea : tareas) {
                tarea.get();
            }

            assertTrue(servicio.detener());
            servicio.guardar("Concurrente");
            List<EventoMusical> comandos = crearRepositorioMusica().leerComandos(0);
            assertEquals(IConstants.CANTIDAD_COMANDOS_CONCURRENTES, comandos.size());
            assertEquals(
                IConstants.CANTIDAD_COMANDOS_CONCURRENTES + 1L,
                Files.size(carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_MUSICA))
                    / IConstants.TAM_REGISTRO_MUSICA
            );
        }
    }

    private ServicioGrabacion crearServicio(ClienteSuperCollider pCliente, AtomicLong pReloj) {
        return new ServicioGrabacion(
            pCliente,
            crearRepositorioMusica(),
            crearRepositorioIndice(),
            crearRepositorioLista(),
            pReloj::get,
            Clock.fixed(Instant.ofEpochMilli(FECHA_GRABACION_MS), ZoneOffset.UTC)
        );
    }

    private ClienteSuperCollider crearCliente() throws Exception {
        return new ClienteSuperCollider(
            IConstants.HOST_SUPERCOLLIDER,
            IConstants.PUERTO_SUPERCOLLIDER,
            new TransporteOscFalso(),
            System::nanoTime
        );
    }

    private RepositorioMusica crearRepositorioMusica() {
        return new RepositorioMusica(carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_MUSICA));
    }

    private RepositorioIndice crearRepositorioIndice() {
        return new RepositorioIndice(
            carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_INDICE),
            carpetaTemporal.resolve("temporales")
        );
    }

    private RepositorioLista crearRepositorioLista() {
        return new RepositorioLista(carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_LISTA));
    }

    private static EventoMusical eventoBajo(long pInstanteMs, int pNota) {
        return new EventoMusical(
            pInstanteMs,
            IConstants.SYNTH_BAJO,
            EventoMusical.Accion.DISPARO,
            pNota,
            IConstants.DURACION_DISPARO_BAJO_MS,
            null,
            null,
            null,
            null,
            null,
            null,
            null
        );
    }

    private static EventoMusical eventoPiano(long pInstanteMs, int pNota) {
        return new EventoMusical(
            pInstanteMs,
            IConstants.SYNTH_PIANO,
            EventoMusical.Accion.DISPARO,
            pNota,
            300,
            IConstants.TERCERA_MAYOR_SEMITONOS,
            null,
            null,
            null,
            null,
            null,
            null
        );
    }
}
