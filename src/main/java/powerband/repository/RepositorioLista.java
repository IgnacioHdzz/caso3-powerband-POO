package powerband.repository;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import powerband.dto.RegistroLista;
import powerband.excepciones.ArchivoDanadoException;
import powerband.excepciones.NombreInvalidoException;
import powerband.util.IConstants;

public class RepositorioLista {
    private final Path archivoLista;

    public RepositorioLista() {
        this(Path.of(IConstants.RUTA_ARCHIVO_LISTA));
    }

    public RepositorioLista(Path pArchivoLista) {
        if (pArchivoLista == null) {
            throw new IllegalArgumentException(IConstants.ERROR_RUTA_LISTA_NULA);
        }
        archivoLista = pArchivoLista;
    }

    public synchronized void agregar(String pNombre, long pFechaMs)
        throws ArchivoDanadoException, NombreInvalidoException {
        String nombre = normalizarNombre(pNombre);
        Path carpeta = archivoLista.getParent();
        try {
            if (carpeta != null) {
                Files.createDirectories(carpeta);
            }
            try (RandomAccessFile archivo = new RandomAccessFile(
                archivoLista.toFile(),
                IConstants.MODO_ARCHIVO_LECTURA_ESCRITURA
            )) {
                validarLongitud(archivo);
                archivo.seek(archivo.length());
                for (int indice = 0; indice < IConstants.LARGO_NOMBRE; indice++) {
                    char caracter = indice < nombre.length()
                        ? nombre.charAt(indice)
                        : IConstants.CARACTER_RELLENO_INDICE;
                    archivo.writeChar(caracter);
                }
                archivo.writeLong(pFechaMs);
            }
        } catch (IOException pExcepcion) {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_LISTA_DANADO, pExcepcion);
        }
    }

    public synchronized List<RegistroLista> leerTodos() throws ArchivoDanadoException {
        if (!Files.exists(archivoLista)) {
            return List.of();
        }
        try (RandomAccessFile archivo = new RandomAccessFile(
            archivoLista.toFile(),
            IConstants.MODO_ARCHIVO_LECTURA
        )) {
            validarLongitud(archivo);
            List<RegistroLista> registros = new ArrayList<>();
            while (archivo.getFilePointer() < archivo.length()) {
                String nombre = leerNombreFijo(archivo);
                long fechaMs = archivo.readLong();
                if (nombre.isBlank()) {
                    throw new IOException(IConstants.ERROR_ARCHIVO_LISTA_DANADO);
                }
                registros.add(new RegistroLista(nombre, fechaMs));
            }
            return List.copyOf(registros);
        } catch (IOException pExcepcion) {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_LISTA_DANADO, pExcepcion);
        }
    }

    private static void validarLongitud(RandomAccessFile pArchivo) throws IOException {
        if (pArchivo.length() % IConstants.TAM_REGISTRO_LISTA != 0) {
            throw new IOException(IConstants.ERROR_ARCHIVO_LISTA_DANADO);
        }
    }

    private static String leerNombreFijo(RandomAccessFile pArchivo) throws IOException {
        StringBuilder nombre = new StringBuilder(IConstants.LARGO_NOMBRE);
        for (int indice = 0; indice < IConstants.LARGO_NOMBRE; indice++) {
            nombre.append(pArchivo.readChar());
        }
        while (!nombre.isEmpty()
            && nombre.charAt(nombre.length() - 1) == IConstants.CARACTER_RELLENO_INDICE) {
            nombre.setLength(nombre.length() - 1);
        }
        return nombre.toString();
    }

    private static String normalizarNombre(String pNombre) throws NombreInvalidoException {
        if (pNombre == null) {
            throw new NombreInvalidoException(IConstants.ERROR_NOMBRE_GRABACION_INVALIDO);
        }
        String nombre = pNombre.trim();
        if (nombre.isEmpty() || nombre.length() > IConstants.LARGO_NOMBRE) {
            throw new NombreInvalidoException(IConstants.ERROR_NOMBRE_GRABACION_INVALIDO);
        }
        return nombre;
    }
}
