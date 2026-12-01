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
    @TempDir
    private Path carpetaTemporal;

    @Test
    void ordenaInsercionesYBuscaCadaNombre() throws Exception {
        RepositorioIndice repositorio = crearRepositorio();
        List<String> nombres = List.of(
            IConstants.NOMBRE_INDICE_PRUEBA_A,
            IConstants.NOMBRE_INDICE_PRUEBA_B,
            IConstants.NOMBRE_INDICE_PRUEBA_C,
            IConstants.NOMBRE_INDICE_PRUEBA_D
        );
        Map<String, Long> posiciones = new HashMap<>();
        long posicion = IConstants.CANTIDAD_REGISTROS_VACIA;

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

        assertFalse(repositorio.existe(IConstants.NOMBRE_INDICE_PRUEBA_NO_EXISTE));
        assertThrows(
            GrabacionNoEncontradaException.class,
            () -> repositorio.buscar(IConstants.NOMBRE_INDICE_PRUEBA_NO_EXISTE)
        );
    }

    @Test
    void trataIndiceInexistenteComoVacio() throws Exception {
        RepositorioIndice repositorio = crearRepositorio();

        assertFalse(repositorio.existe(IConstants.NOMBRE_INDICE_PRUEBA_A));
        assertThrows(
            GrabacionNoEncontradaException.class,
            () -> repositorio.buscar(IConstants.NOMBRE_INDICE_PRUEBA_A)
        );
    }

    @Test
    void normalizaEspaciosAlGuardarYBuscar() throws Exception {
        RepositorioIndice repositorio = crearRepositorio();

        repositorio.agregar(
            IConstants.NOMBRE_INDICE_PRUEBA_CON_ESPACIOS,
            IConstants.CANTIDAD_REGISTROS_VACIA
        );

        assertTrue(repositorio.existe(IConstants.NOMBRE_INDICE_PRUEBA_CON_ESPACIOS));
        assertEquals(
            IConstants.CANTIDAD_REGISTROS_VACIA,
            repositorio.buscar(IConstants.NOMBRE_INDICE_PRUEBA_NORMALIZADO)
        );
    }

    @Test
    void rechazaNombresInvalidosYRepetidos() throws Exception {
        RepositorioIndice repositorio = crearRepositorio();

        assertThrows(
            NombreInvalidoException.class,
            () -> repositorio.agregar(IConstants.NOMBRE_INDICE_PRUEBA_VACIO, IConstants.CANTIDAD_REGISTROS_VACIA)
        );
        assertThrows(
            NombreInvalidoException.class,
            () -> repositorio.agregar(
                IConstants.CARACTER_PRUEBA_INDICE_REPETIDO.repeat(
                    IConstants.LARGO_NOMBRE + IConstants.CANTIDAD_REGISTROS_PRUEBA_UNO
                ),
                IConstants.CANTIDAD_REGISTROS_VACIA
            )
        );

        repositorio.agregar(IConstants.NOMBRE_INDICE_PRUEBA_A, IConstants.CANTIDAD_REGISTROS_VACIA);
        assertThrows(
            NombreRepetidoException.class,
            () -> repositorio.agregar(
                IConstants.NOMBRE_INDICE_PRUEBA_A,
                IConstants.CANTIDAD_REGISTROS_PRUEBA_UNO
            )
        );
    }

    @Test
    void informaIndiceTruncadoComoArchivoDanado() throws Exception {
        Path archivoIndice = obtenerRutaIndice();
        Files.write(
            archivoIndice,
            new byte[] {(byte) IConstants.BYTE_NULO}
        );

        assertThrows(ArchivoDanadoException.class, () -> crearRepositorio().existe(
            IConstants.NOMBRE_INDICE_PRUEBA_A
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
            int indice = IConstants.CANTIDAD_REGISTROS_PRUEBA_VACIA;
            indice < IConstants.LARGO_NOMBRE;
            indice++
        ) {
            nombre.append(pArchivo.readChar());
        }
        return nombre.toString();
    }
}
