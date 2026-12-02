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
import powerband.dto.RegistroIndice;
import powerband.util.IConstants;

class OrdenadorBalancedMergeTest {
    private static final int CANTIDAD_CASO_VACIO = 0;
    private static final int CANTIDAD_CASO_UNO = 1;
    private static final int CANTIDAD_CASO_DOS = 2;
    private static final int CANTIDAD_CASO_MUCHOS = 50;
    private static final int CANTIDAD_CASO_IMPAR = 51;
    private static final long CANTIDAD_ARCHIVOS_FINAL = 1;
    private static final String PREFIJO_NOMBRE = "grabacion-";

    @TempDir
    private Path carpetaTemporal;

    @Test
    void ordenaCantidadesLimiteYListasGrandesIncluidoTamanoImpar() throws Exception {
        List<Integer> cantidades = List.of(
            CANTIDAD_CASO_VACIO,
            CANTIDAD_CASO_UNO,
            CANTIDAD_CASO_DOS,
            CANTIDAD_CASO_MUCHOS,
            CANTIDAD_CASO_IMPAR
        );
        Path archivoIndice = carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_INDICE);
        OrdenadorBalancedMerge ordenador = new OrdenadorBalancedMerge(carpetaTemporal);

        for (int cantidad : cantidades) {
            escribirRegistrosEnOrdenInverso(archivoIndice, cantidad);
            ordenador.ordenar(archivoIndice);
            verificarResultado(archivoIndice, cantidad);
            try (Stream<Path> archivos = Files.list(carpetaTemporal)) {
                assertEquals(CANTIDAD_ARCHIVOS_FINAL, archivos.count());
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
                indice > 0;
                indice--
            ) {
                int numero = indice - 1;
                escribirRegistro(salida, nombre(numero), numero);
            }
        }
    }

    private static void verificarResultado(Path pArchivo, int pCantidad) throws Exception {
        List<String> nombresOrdenados = new ArrayList<>();
        for (
            int indice = 0;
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
                RegistroIndice registro = RegistroIndice.leer(archivo);
                assertEquals(nombreEsperado, registro.getNombre());
                assertEquals(
                    Long.parseLong(nombreEsperado.substring(PREFIJO_NOMBRE.length())),
                    registro.getPosicion()
                );
            }
        }
    }

    private static void escribirRegistro(
        DataOutputStream pSalida,
        String pNombre,
        long pPosicion
    ) throws Exception {
        new RegistroIndice(pNombre, pPosicion).escribir(pSalida);
    }

    private static String nombre(int pNumero) {
        return PREFIJO_NOMBRE + pNumero;
    }
}
