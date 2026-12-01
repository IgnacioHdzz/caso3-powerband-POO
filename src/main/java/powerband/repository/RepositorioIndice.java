package powerband.repository;

import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.OptionalLong;
import powerband.excepciones.ArchivoDanadoException;
import powerband.excepciones.GrabacionNoEncontradaException;
import powerband.excepciones.NombreInvalidoException;
import powerband.excepciones.NombreRepetidoException;
import powerband.util.IConstants;

public class RepositorioIndice {
    private final Path archivoIndice;
    private final OrdenadorBalancedMerge ordenador;

    public RepositorioIndice() {
        this(
            Path.of(IConstants.RUTA_ARCHIVO_INDICE),
            Path.of(IConstants.RUTA_CARPETA_TEMPORAL_INDICE)
        );
    }

    public RepositorioIndice(Path pArchivoIndice, Path pCarpetaTemporal) {
        if (pArchivoIndice == null) {
            throw new IllegalArgumentException(IConstants.ERROR_RUTA_INDICE_NULA);
        }
        if (pCarpetaTemporal == null) {
            throw new IllegalArgumentException(IConstants.ERROR_RUTA_TEMPORAL_NULA);
        }
        archivoIndice = pArchivoIndice;
        ordenador = new OrdenadorBalancedMerge(pCarpetaTemporal);
    }

    public void agregar(String pNombre, long pPosicion)
        throws ArchivoDanadoException, NombreInvalidoException, NombreRepetidoException {
        String nombre = normalizarNombre(pNombre);
        if (buscarEntrada(nombre).isPresent()) {
            throw new NombreRepetidoException(IConstants.ERROR_NOMBRE_INDICE_REPETIDO + nombre);
        }

        Path carpetaIndice = archivoIndice.getParent();
        try {
            if (carpetaIndice != null) {
                Files.createDirectories(carpetaIndice);
            }
            try (DataOutputStream salida = new DataOutputStream(
                new FileOutputStream(archivoIndice.toFile(), true)
            )) {
                escribirEntrada(salida, nombre, pPosicion);
            }
        } catch (IOException pExcepcion) {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_INDICE_DANADO, pExcepcion);
        }

        ordenador.ordenar(archivoIndice);
    }

    public long buscar(String pNombre)
        throws ArchivoDanadoException, GrabacionNoEncontradaException, NombreInvalidoException {
        String nombre = normalizarNombre(pNombre);
        OptionalLong posicion = buscarEntrada(nombre);
        if (posicion.isEmpty()) {
            throw new GrabacionNoEncontradaException(
                IConstants.ERROR_GRABACION_NO_ENCONTRADA + nombre
            );
        }
        return posicion.getAsLong();
    }

    public boolean existe(String pNombre) throws ArchivoDanadoException, NombreInvalidoException {
        return buscarEntrada(normalizarNombre(pNombre)).isPresent();
    }

    private OptionalLong buscarEntrada(String pNombre) throws ArchivoDanadoException {
        if (!Files.exists(archivoIndice)) {
            return OptionalLong.empty();
        }

        try (RandomAccessFile archivo = new RandomAccessFile(
            archivoIndice.toFile(),
            IConstants.MODO_ARCHIVO_LECTURA
        )) {
            long cantidadBytes = archivo.length();
            if (cantidadBytes % IConstants.TAM_REGISTRO_INDICE != IConstants.CANTIDAD_REGISTROS_VACIA) {
                throw new IOException(IConstants.ERROR_ARCHIVO_INDICE_DANADO);
            }

            long indiceInferior = IConstants.CANTIDAD_REGISTROS_VACIA;
            long indiceSuperior =
                cantidadBytes / IConstants.TAM_REGISTRO_INDICE - IConstants.CANTIDAD_REGISTROS_UNO;
            while (indiceInferior <= indiceSuperior) {
                long indiceMedio =
                    indiceInferior + (indiceSuperior - indiceInferior) / IConstants.FACTOR_DUPLICACION_CORRIDAS;
                archivo.seek(indiceMedio * IConstants.TAM_REGISTRO_INDICE);
                EntradaIndice entrada = leerEntrada(archivo);
                int comparacion = pNombre.compareTo(entrada.nombre());
                if (comparacion == IConstants.CANTIDAD_REGISTROS_VACIA) {
                    return OptionalLong.of(entrada.posicion());
                }
                if (comparacion < IConstants.CANTIDAD_REGISTROS_VACIA) {
                    indiceSuperior = indiceMedio - IConstants.CANTIDAD_REGISTROS_UNO;
                } else {
                    indiceInferior = indiceMedio + IConstants.CANTIDAD_REGISTROS_UNO;
                }
            }
            return OptionalLong.empty();
        } catch (IOException pExcepcion) {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_INDICE_DANADO, pExcepcion);
        }
    }

    private static String normalizarNombre(String pNombre) throws NombreInvalidoException {
        if (pNombre == null) {
            throw new NombreInvalidoException(IConstants.ERROR_NOMBRE_INDICE_INVALIDO);
        }
        String nombre = pNombre.trim();
        if (nombre.isEmpty() || nombre.length() > IConstants.LARGO_NOMBRE) {
            throw new NombreInvalidoException(IConstants.ERROR_NOMBRE_INDICE_INVALIDO);
        }
        return nombre;
    }

    private static void escribirEntrada(
        DataOutputStream pSalida,
        String pNombre,
        long pPosicion
    ) throws IOException {
        pSalida.writeChars(pNombre);
        for (int indice = pNombre.length(); indice < IConstants.LARGO_NOMBRE; indice++) {
            pSalida.writeChar(IConstants.CARACTER_RELLENO_INDICE);
        }
        pSalida.writeLong(pPosicion);
    }

    private static EntradaIndice leerEntrada(RandomAccessFile pArchivo) throws IOException {
        StringBuilder nombre = new StringBuilder(IConstants.LARGO_NOMBRE);
        for (int indice = IConstants.INDICE_ELEMENTO_INICIAL;
             indice < IConstants.LARGO_NOMBRE;
             indice++) {
            nombre.append(pArchivo.readChar());
        }
        while (
            !nombre.isEmpty()
                && nombre.charAt(nombre.length() - IConstants.DESPLAZAMIENTO_ULTIMO_CARACTER)
                    == IConstants.CARACTER_RELLENO_INDICE
        ) {
            nombre.setLength(nombre.length() - IConstants.DESPLAZAMIENTO_ULTIMO_CARACTER);
        }
        long posicion = pArchivo.readLong();
        return new EntradaIndice(nombre.toString(), posicion);
    }

    private record EntradaIndice(String nombre, long posicion) {
    }
}
