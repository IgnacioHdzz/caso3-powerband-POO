package powerband.repository;

import java.io.BufferedOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import powerband.excepciones.ArchivoDanadoException;
import powerband.util.IConstants;

public class OrdenadorBalancedMerge {
    private final Path carpetaTemporal;
    private final Path archivoTemporal1;
    private final Path archivoTemporal2;
    private final Path archivoTemporal3;
    private final Path archivoTemporal4;

    public OrdenadorBalancedMerge(Path pCarpetaTemporal) {
        if (pCarpetaTemporal == null) {
            throw new IllegalArgumentException(IConstants.ERROR_RUTA_TEMPORAL_NULA);
        }
        carpetaTemporal = pCarpetaTemporal;
        archivoTemporal1 = carpetaTemporal.resolve(IConstants.NOMBRE_TEMPORAL_INDICE_1);
        archivoTemporal2 = carpetaTemporal.resolve(IConstants.NOMBRE_TEMPORAL_INDICE_2);
        archivoTemporal3 = carpetaTemporal.resolve(IConstants.NOMBRE_TEMPORAL_INDICE_3);
        archivoTemporal4 = carpetaTemporal.resolve(IConstants.NOMBRE_TEMPORAL_INDICE_4);
    }

    public void ordenar(Path pArchivo) throws ArchivoDanadoException {
        if (pArchivo == null) {
            throw new IllegalArgumentException(IConstants.ERROR_RUTA_INDICE_NULA);
        }

        ArchivoDanadoException fallo = null;
        try {
            Files.createDirectories(carpetaTemporal);
            if (!Files.exists(pArchivo)) {
                Path carpetaArchivo = pArchivo.getParent();
                if (carpetaArchivo != null) {
                    Files.createDirectories(carpetaArchivo);
                }
                Files.createFile(pArchivo);
            }

            long cantidadRegistros = obtenerCantidadRegistros(pArchivo);
            if (cantidadRegistros > IConstants.CANTIDAD_REGISTROS_VACIA) {
                distribuirCorridasIniciales(pArchivo, cantidadRegistros);
                Path entrada1 = archivoTemporal1;
                Path entrada2 = archivoTemporal2;
                Path salida1 = archivoTemporal3;
                Path salida2 = archivoTemporal4;
                long largoCorrida = IConstants.CANTIDAD_REGISTROS_UNO;

                while (largoCorrida < cantidadRegistros) {
                    mezclarPasada(entrada1, entrada2, salida1, salida2, largoCorrida);

                    Path intercambio = entrada1;
                    entrada1 = salida1;
                    salida1 = intercambio;
                    intercambio = entrada2;
                    entrada2 = salida2;
                    salida2 = intercambio;

                    if (
                        largoCorrida
                            > cantidadRegistros / IConstants.FACTOR_DUPLICACION_CORRIDAS
                    ) {
                        largoCorrida = cantidadRegistros;
                    } else {
                        largoCorrida *= IConstants.FACTOR_DUPLICACION_CORRIDAS;
                    }
                }

                Files.copy(entrada1, pArchivo, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException pExcepcion) {
            fallo = new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_INDICE_DANADO, pExcepcion);
        }

        IOException falloLimpieza = limpiarTemporales();
        if (fallo != null) {
            if (falloLimpieza != null) {
                fallo.addSuppressed(falloLimpieza);
            }
            throw fallo;
        }
        if (falloLimpieza != null) {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_INDICE_DANADO, falloLimpieza);
        }
    }

    private void distribuirCorridasIniciales(Path pArchivo, long pCantidadRegistros)
        throws IOException {
        try (
            RandomAccessFile entrada = new RandomAccessFile(
                pArchivo.toFile(),
                IConstants.MODO_ARCHIVO_LECTURA
            );
            DataOutputStream salida1 = crearSalida(archivoTemporal1);
            DataOutputStream salida2 = crearSalida(archivoTemporal2)
        ) {
            boolean escribirEnPrimera = true;
            for (
                long indice = IConstants.CANTIDAD_REGISTROS_VACIA;
                indice < pCantidadRegistros;
                indice++
            ) {
                EntradaIndice registro = leerEntrada(entrada);
                escribirEntrada(escribirEnPrimera ? salida1 : salida2, registro);
                escribirEnPrimera = !escribirEnPrimera;
            }
        }
    }

    private void mezclarPasada(
        Path pEntrada1,
        Path pEntrada2,
        Path pSalida1,
        Path pSalida2,
        long pLargoCorrida
    ) throws IOException {
        long registrosEntrada1 = obtenerCantidadRegistros(pEntrada1);
        long registrosEntrada2 = obtenerCantidadRegistros(pEntrada2);

        try (
            RandomAccessFile entrada1 = new RandomAccessFile(
                pEntrada1.toFile(),
                IConstants.MODO_ARCHIVO_LECTURA
            );
            RandomAccessFile entrada2 = new RandomAccessFile(
                pEntrada2.toFile(),
                IConstants.MODO_ARCHIVO_LECTURA
            );
            DataOutputStream salida1 = crearSalida(pSalida1);
            DataOutputStream salida2 = crearSalida(pSalida2)
        ) {
            boolean escribirEnPrimera = true;
            while (
                registrosEntrada1 > IConstants.CANTIDAD_REGISTROS_VACIA
                    && registrosEntrada2 > IConstants.CANTIDAD_REGISTROS_VACIA
            ) {
                long largo1 = Math.min(pLargoCorrida, registrosEntrada1);
                long largo2 = Math.min(pLargoCorrida, registrosEntrada2);
                DataOutputStream salida = escribirEnPrimera ? salida1 : salida2;
                mezclarCorridas(entrada1, entrada2, salida, largo1, largo2);
                registrosEntrada1 -= largo1;
                registrosEntrada2 -= largo2;
                escribirEnPrimera = !escribirEnPrimera;
            }

            long registrosRestantes = Math.max(registrosEntrada1, registrosEntrada2);
            if (registrosRestantes > pLargoCorrida) {
                throw new IOException(IConstants.ERROR_CORRIDAS_INDICE_INCOHERENTES);
            }
            if (registrosRestantes > IConstants.CANTIDAD_REGISTROS_VACIA) {
                RandomAccessFile entradaRestante =
                    registrosEntrada1 > IConstants.CANTIDAD_REGISTROS_VACIA ? entrada1 : entrada2;
                DataOutputStream salida = escribirEnPrimera ? salida1 : salida2;
                copiarCorrida(entradaRestante, salida, registrosRestantes);
            }
        }
    }

    private static void mezclarCorridas(
        RandomAccessFile pEntrada1,
        RandomAccessFile pEntrada2,
        DataOutputStream pSalida,
        long pCantidad1,
        long pCantidad2
    ) throws IOException {
        long restantes1 = pCantidad1;
        long restantes2 = pCantidad2;
        EntradaIndice registro1 = restantes1 > IConstants.CANTIDAD_REGISTROS_VACIA
            ? leerEntrada(pEntrada1)
            : null;
        EntradaIndice registro2 = restantes2 > IConstants.CANTIDAD_REGISTROS_VACIA
            ? leerEntrada(pEntrada2)
            : null;

        while (
            restantes1 > IConstants.CANTIDAD_REGISTROS_VACIA
                || restantes2 > IConstants.CANTIDAD_REGISTROS_VACIA
        ) {
            boolean tomarPrimero = restantes2 == IConstants.CANTIDAD_REGISTROS_VACIA
                || (
                    restantes1 > IConstants.CANTIDAD_REGISTROS_VACIA
                        && registro1.nombre().compareTo(registro2.nombre()) <= IConstants.CANTIDAD_REGISTROS_VACIA
                );
            if (tomarPrimero) {
                escribirEntrada(pSalida, registro1);
                restantes1--;
                registro1 = restantes1 > IConstants.CANTIDAD_REGISTROS_VACIA
                    ? leerEntrada(pEntrada1)
                    : null;
            } else {
                escribirEntrada(pSalida, registro2);
                restantes2--;
                registro2 = restantes2 > IConstants.CANTIDAD_REGISTROS_VACIA
                    ? leerEntrada(pEntrada2)
                    : null;
            }
        }
    }

    private static void copiarCorrida(
        RandomAccessFile pEntrada,
        DataOutputStream pSalida,
        long pCantidadRegistros
    ) throws IOException {
        for (
            long restantes = pCantidadRegistros;
            restantes > IConstants.CANTIDAD_REGISTROS_VACIA;
            restantes--
        ) {
            escribirEntrada(pSalida, leerEntrada(pEntrada));
        }
    }

    private long obtenerCantidadRegistros(Path pArchivo) throws IOException {
        long cantidadBytes = Files.size(pArchivo);
        if (cantidadBytes % IConstants.TAM_REGISTRO_INDICE != IConstants.CANTIDAD_REGISTROS_VACIA) {
            throw new IOException(IConstants.ERROR_ARCHIVO_INDICE_DANADO);
        }
        return cantidadBytes / IConstants.TAM_REGISTRO_INDICE;
    }

    private static EntradaIndice leerEntrada(RandomAccessFile pArchivo) throws IOException {
        StringBuilder nombre = new StringBuilder(IConstants.LARGO_NOMBRE);
        for (
            int indice = IConstants.INDICE_ELEMENTO_INICIAL;
            indice < IConstants.LARGO_NOMBRE;
            indice++
        ) {
            nombre.append(pArchivo.readChar());
        }
        while (
            !nombre.isEmpty()
                && nombre.charAt(nombre.length() - IConstants.DESPLAZAMIENTO_ULTIMO_CARACTER)
                    == IConstants.CARACTER_RELLENO_INDICE
        ) {
            nombre.setLength(nombre.length() - IConstants.DESPLAZAMIENTO_ULTIMO_CARACTER);
        }
        return new EntradaIndice(nombre.toString(), pArchivo.readLong());
    }

    private static void escribirEntrada(DataOutputStream pSalida, EntradaIndice pEntrada)
        throws IOException {
        pSalida.writeChars(pEntrada.nombre());
        for (
            int indice = pEntrada.nombre().length();
            indice < IConstants.LARGO_NOMBRE;
            indice++
        ) {
            pSalida.writeChar(IConstants.CARACTER_RELLENO_INDICE);
        }
        pSalida.writeLong(pEntrada.posicion());
    }

    private static DataOutputStream crearSalida(Path pArchivo) throws IOException {
        return new DataOutputStream(
            new BufferedOutputStream(
                Files.newOutputStream(
                    pArchivo,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE
                )
            )
        );
    }

    private IOException limpiarTemporales() {
        IOException fallo = null;
        fallo = eliminarTemporal(archivoTemporal1, fallo);
        fallo = eliminarTemporal(archivoTemporal2, fallo);
        fallo = eliminarTemporal(archivoTemporal3, fallo);
        fallo = eliminarTemporal(archivoTemporal4, fallo);
        return fallo;
    }

    private static IOException eliminarTemporal(Path pArchivo, IOException pFalloPrevio) {
        try {
            Files.deleteIfExists(pArchivo);
            return pFalloPrevio;
        } catch (IOException pExcepcion) {
            if (pFalloPrevio == null) {
                return pExcepcion;
            }
            pFalloPrevio.addSuppressed(pExcepcion);
            return pFalloPrevio;
        }
    }

    private record EntradaIndice(String nombre, long posicion) {
    }
}
