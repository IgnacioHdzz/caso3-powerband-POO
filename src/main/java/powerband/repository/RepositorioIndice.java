package powerband.repository;

import java.io.DataOutputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.OptionalLong;
import powerband.dto.RegistroIndice;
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
                new RegistroIndice(nombre, pPosicion).escribir(salida);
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
            if (cantidadBytes % IConstants.TAM_REGISTRO_INDICE != 0) {
                throw new IOException(IConstants.ERROR_ARCHIVO_INDICE_DANADO);
            }

            long indiceInferior = 0;
            long indiceSuperior =
                cantidadBytes / IConstants.TAM_REGISTRO_INDICE - 1;
            while (indiceInferior <= indiceSuperior) {
                long indiceMedio =
                    indiceInferior + (indiceSuperior - indiceInferior) / 2;
                archivo.seek(indiceMedio * IConstants.TAM_REGISTRO_INDICE);
                RegistroIndice registro = RegistroIndice.leer(archivo);
                int comparacion = pNombre.compareTo(registro.getNombre());
                if (comparacion == 0) {
                    return OptionalLong.of(registro.getPosicion());
                }
                if (comparacion < 0) {
                    indiceSuperior = indiceMedio - 1;
                } else {
                    indiceInferior = indiceMedio + 1;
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
}
