package powerband.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import powerband.excepciones.ArchivoDanadoException;
import powerband.excepciones.GrabacionNoEncontradaException;
import powerband.excepciones.NombreInvalidoException;
import powerband.excepciones.NombreRepetidoException;
import powerband.util.IConstants;

class RepositorioIndiceTest {
    private static final String NOMBRE_A = "zeta";
    private static final String NOMBRE_B = "alfa";
    private static final String NOMBRE_C = "beta";
    private static final String NOMBRE_D = "delta";
    private static final String NOMBRE_NO_EXISTE = "omega";
    private static final String NOMBRE_VACIO = "   ";
    private static final String NOMBRE_CON_ESPACIOS = "  epsilon  ";
    private static final String NOMBRE_NORMALIZADO = "epsilon";
    private static final String CARACTER_REPETIDO = "x";

    @TempDir
    private Path carpetaTemporal;

    @Test
    void ordenaInsercionesYBuscaCadaNombre() throws Exception {
        RepositorioIndice repositorio = crearRepositorio();
        List<String> nombres = List.of(
            NOMBRE_A,
            NOMBRE_B,
            NOMBRE_C,
            NOMBRE_D
        );
        Map<String, Long> posiciones = new HashMap<>();
        long posicion = 0;

        for (String nombre : nombres) {
            repositorio.agregar(nombre, posicion);
            posiciones.put(nombre, posicion);
            posicion++;
        }

        List<String> nombresOrdenados = new ArrayList<>(nombres);
        nombresOrdenados.sort(String::compareTo);
        Path archivoIndice = obtenerRutaIndice();
        assertEquals(
            (long) nombres.size() * IConstants.TAM_REGISTRO_INDICE,
            Files.size(archivoIndice)
        );

        try (RandomAccessFile archivo = new RandomAccessFile(
            archivoIndice.toFile(),
            IConstants.MODO_ARCHIVO_LECTURA
        )) {
            for (String nombreEsperado : nombresOrdenados) {
                assertEquals(nombreConRelleno(nombreEsperado), leerNombreFijo(archivo));
                assertEquals(posiciones.get(nombreEsperado).longValue(), archivo.readLong());
                assertTrue(repositorio.existe(nombreEsperado));
                assertEquals(posiciones.get(nombreEsperado).longValue(), repositorio.buscar(nombreEsperado));
            }
        }

        assertFalse(repositorio.existe(NOMBRE_NO_EXISTE));
        assertThrows(
            GrabacionNoEncontradaException.class,
            () -> repositorio.buscar(NOMBRE_NO_EXISTE)
        );
    }

    @Test
    void trataIndiceInexistenteComoVacio() throws Exception {
        RepositorioIndice repositorio = crearRepositorio();

        assertFalse(repositorio.existe(NOMBRE_A));
        assertThrows(
            GrabacionNoEncontradaException.class,
            () -> repositorio.buscar(NOMBRE_A)
        );
    }

    @Test
    void normalizaEspaciosAlGuardarYBuscar() throws Exception {
        RepositorioIndice repositorio = crearRepositorio();

        repositorio.agregar(
            NOMBRE_CON_ESPACIOS,
            0
        );

        assertTrue(repositorio.existe(NOMBRE_CON_ESPACIOS));
        assertEquals(
            0,
            repositorio.buscar(NOMBRE_NORMALIZADO)
        );
    }

    @Test
    void rechazaNombresInvalidosYRepetidos() throws Exception {
        RepositorioIndice repositorio = crearRepositorio();

        assertThrows(
            NombreInvalidoException.class,
            () -> repositorio.agregar(NOMBRE_VACIO, 0)
        );
        assertThrows(
            NombreInvalidoException.class,
            () -> repositorio.agregar(
                CARACTER_REPETIDO.repeat(IConstants.LARGO_NOMBRE + 1),
                0
            )
        );

        repositorio.agregar(NOMBRE_A, 0);
        assertThrows(
            NombreRepetidoException.class,
            () -> repositorio.agregar(NOMBRE_A, 1)
        );
    }

    @Test
    void informaIndiceTruncadoComoArchivoDanado() throws Exception {
        Path archivoIndice = obtenerRutaIndice();
        Files.write(
            archivoIndice,
            new byte[] {0}
        );

        assertThrows(ArchivoDanadoException.class, () -> crearRepositorio().existe(
            NOMBRE_A
        ));
    }

    private RepositorioIndice crearRepositorio() {
        return new RepositorioIndice(obtenerRutaIndice(), carpetaTemporal);
    }

    private Path obtenerRutaIndice() {
        return carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_INDICE);
    }

    private static String nombreConRelleno(String pNombre) {
        return pNombre + String.valueOf(IConstants.CARACTER_RELLENO_INDICE).repeat(
            IConstants.LARGO_NOMBRE - pNombre.length()
        );
    }

    private static String leerNombreFijo(RandomAccessFile pArchivo) throws Exception {
        StringBuilder nombre = new StringBuilder(IConstants.LARGO_NOMBRE);
        for (
            int indice = 0;
            indice < IConstants.LARGO_NOMBRE;
            indice++
        ) {
            nombre.append(pArchivo.readChar());
        }
        return nombre.toString();
    }
}
