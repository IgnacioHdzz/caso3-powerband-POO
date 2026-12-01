package powerband.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import powerband.util.IConstants;

class OrdenadorBalancedMergeTest {
    @TempDir
    private Path carpetaTemporal;

    @Test
    void ordenaCantidadesLimiteYListasGrandesIncluidoTamanoImpar() throws Exception {
        List<Integer> cantidades = List.of(
            IConstants.CANTIDAD_REGISTROS_PRUEBA_VACIA,
            IConstants.CANTIDAD_REGISTROS_PRUEBA_UNO,
            IConstants.CANTIDAD_REGISTROS_PRUEBA_DOS,
            IConstants.CANTIDAD_REGISTROS_PRUEBA_MUCHOS,
            IConstants.CANTIDAD_REGISTROS_PRUEBA_IMPAR
        );
        Path archivoIndice = carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_INDICE);
        OrdenadorBalancedMerge ordenador = new OrdenadorBalancedMerge(carpetaTemporal);

        for (int cantidad : cantidades) {
            escribirRegistrosEnOrdenInverso(archivoIndice, cantidad);
            ordenador.ordenar(archivoIndice);
            verificarResultado(archivoIndice, cantidad);
            try (Stream<Path> archivos = Files.list(carpetaTemporal)) {
                assertEquals(IConstants.CANTIDAD_ARCHIVOS_INDICE_FINAL, archivos.count());
            }
        }
    }

    private static void escribirRegistrosEnOrdenInverso(Path pArchivo, int pCantidad)
        throws Exception {
        try (
            DataOutputStream salida = new DataOutputStream(
                new BufferedOutputStream(
                    Files.newOutputStream(
                        pArchivo,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.TRUNCATE_EXISTING,
                        StandardOpenOption.WRITE
                    )
                )
            )
        ) {
            for (
                int indice = pCantidad;
                indice > IConstants.CANTIDAD_REGISTROS_PRUEBA_VACIA;
                indice--
            ) {
                int numero = indice - IConstants.CANTIDAD_REGISTROS_PRUEBA_UNO;
                escribirRegistro(salida, nombre(numero), numero);
            }
        }
    }

    private static void verificarResultado(Path pArchivo, int pCantidad) throws Exception {
        List<String> nombresOrdenados = new ArrayList<>();
        for (
            int indice = IConstants.CANTIDAD_REGISTROS_PRUEBA_VACIA;
            indice < pCantidad;
            indice++
        ) {
            nombresOrdenados.add(nombre(indice));
        }
        nombresOrdenados.sort(String::compareTo);

        assertEquals(
            (long) pCantidad * IConstants.TAM_REGISTRO_INDICE,
            Files.size(pArchivo)
        );
        try (RandomAccessFile archivo = new RandomAccessFile(
            pArchivo.toFile(),
            IConstants.MODO_ARCHIVO_LECTURA
        )) {
            for (String nombreEsperado : nombresOrdenados) {
                assertEquals(nombreEsperado, leerNombre(archivo));
                assertEquals(
                    Long.parseLong(nombreEsperado.substring(IConstants.PREFIJO_NOMBRE_PRUEBA_INDICE.length())),
                    archivo.readLong()
                );
            }
        }
    }

    private static void escribirRegistro(
        DataOutputStream pSalida,
        String pNombre,
        long pPosicion
    ) throws Exception {
        pSalida.writeChars(pNombre);
        for (int indice = pNombre.length(); indice < IConstants.LARGO_NOMBRE; indice++) {
            pSalida.writeChar(IConstants.CARACTER_RELLENO_INDICE);
        }
        pSalida.writeLong(pPosicion);
    }

    private static String leerNombre(RandomAccessFile pArchivo) throws Exception {
        StringBuilder nombre = new StringBuilder(IConstants.LARGO_NOMBRE);
        for (
            int indice = IConstants.CANTIDAD_REGISTROS_PRUEBA_VACIA;
            indice < IConstants.LARGO_NOMBRE;
            indice++
        ) {
            nombre.append(pArchivo.readChar());
        }
        while (
            !nombre.isEmpty()
                && nombre.charAt(nombre.length() - IConstants.CANTIDAD_REGISTROS_PRUEBA_UNO)
                    == IConstants.CARACTER_RELLENO_INDICE
        ) {
            nombre.setLength(nombre.length() - IConstants.CANTIDAD_REGISTROS_PRUEBA_UNO);
        }
        return nombre.toString();
    }

    private static String nombre(int pNumero) {
        return IConstants.PREFIJO_NOMBRE_PRUEBA_INDICE + pNumero;
    }
}
