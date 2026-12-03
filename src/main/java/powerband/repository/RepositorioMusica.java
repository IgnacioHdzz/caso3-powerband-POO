package powerband.repository;

import java.io.BufferedInputStream;
import java.io.DataInput;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import powerband.dto.EncabezadoGrabacion;
import powerband.dto.EventoMusical;
import powerband.excepciones.ArchivoDanadoException;
import powerband.excepciones.NombreInvalidoException;
import powerband.util.IConstants;

public class RepositorioMusica {
    private final Path archivoMusica;

    public RepositorioMusica() {
        this(Path.of(IConstants.RUTA_ARCHIVO_MUSICA));
    }

    public RepositorioMusica(Path pArchivoMusica) {
        if (pArchivoMusica == null) {
            throw new IllegalArgumentException(IConstants.ERROR_RUTA_MUSICA_NULA);
        }
        archivoMusica = pArchivoMusica;
    }

    public synchronized long agregarEncabezadoProvisional() throws ArchivoDanadoException {
        try {
            prepararCarpeta();
            try (RandomAccessFile archivo = abrirParaEscritura()) {
                validarLongitud(archivo);
                long numeroRegistro = archivo.length() / IConstants.TAM_REGISTRO_MUSICA;
                archivo.seek(archivo.length());
                escribirEncabezado(
                    archivo,
                    "",
                    IConstants.VALOR_AUSENTE_LONG,
                    IConstants.VALOR_AUSENTE_LONG,
                    IConstants.VALOR_AUSENTE_LONG
                );
                return numeroRegistro;
            }
        } catch (IOException pExcepcion) {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_MUSICA_DANADO, pExcepcion);
        }
    }

    public synchronized long agregarComando(EventoMusical pEvento) throws ArchivoDanadoException {
        Objects.requireNonNull(pEvento);
        try {
            prepararCarpeta();
            try (RandomAccessFile archivo = abrirParaEscritura()) {
                validarLongitud(archivo);
                long numeroRegistro = archivo.length() / IConstants.TAM_REGISTRO_MUSICA;
                archivo.seek(archivo.length());
                escribirComando(archivo, pEvento);
                return numeroRegistro;
            }
        } catch (IOException pExcepcion) {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_MUSICA_DANADO, pExcepcion);
        }
    }

    public synchronized void completarEncabezado(
        long pNumeroRegistro,
        String pNombre,
        long pPrimerRegistroComando,
        long pUltimoRegistroComando,
        long pFechaMs
    ) throws ArchivoDanadoException, NombreInvalidoException {
        String nombre = normalizarNombre(pNombre);
        try (RandomAccessFile archivo = abrirParaLecturaEscritura()) {
            validarLongitud(archivo);
            long cantidadRegistros = archivo.length() / IConstants.TAM_REGISTRO_MUSICA;
            validarNumeroRegistro(pNumeroRegistro, cantidadRegistros);
            if (pPrimerRegistroComando <= pNumeroRegistro
                || pUltimoRegistroComando < pPrimerRegistroComando
                || pUltimoRegistroComando >= cantidadRegistros) {
                throw new IOException(IConstants.ERROR_REGISTRO_MUSICA_INVALIDO);
            }

            archivo.seek(offsetRegistro(pNumeroRegistro));
            if (archivo.readByte() != IConstants.TIPO_REGISTRO_ENCABEZADO) {
                throw new IOException(IConstants.ERROR_REGISTRO_MUSICA_INVALIDO);
            }
            archivo.seek(offsetRegistro(pNumeroRegistro));
            escribirEncabezado(
                archivo,
                nombre,
                pPrimerRegistroComando,
                pUltimoRegistroComando,
                pFechaMs
            );
        } catch (IOException pExcepcion) {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_MUSICA_DANADO, pExcepcion);
        }
    }

    public synchronized EncabezadoGrabacion leerEncabezado(long pNumeroRegistro)
        throws ArchivoDanadoException {
        try (RandomAccessFile archivo = abrirParaLectura()) {
            validarLongitud(archivo);
            long cantidadRegistros = archivo.length() / IConstants.TAM_REGISTRO_MUSICA;
            validarNumeroRegistro(pNumeroRegistro, cantidadRegistros);
            archivo.seek(offsetRegistro(pNumeroRegistro));
            if (archivo.readByte() != IConstants.TIPO_REGISTRO_ENCABEZADO) {
                throw new IOException(IConstants.ERROR_REGISTRO_MUSICA_INVALIDO);
            }

            String nombre = leerNombreFijo(archivo);
            long primerRegistro = archivo.readLong();
            long ultimoRegistro = archivo.readLong();
            long fechaMs = archivo.readLong();
            if (nombre.isBlank()
                || primerRegistro <= pNumeroRegistro
                || ultimoRegistro < primerRegistro
                || ultimoRegistro >= cantidadRegistros) {
                throw new IOException(IConstants.ERROR_REGISTRO_MUSICA_INVALIDO);
            }
            return new EncabezadoGrabacion(
                pNumeroRegistro,
                nombre,
                primerRegistro,
                ultimoRegistro,
                fechaMs
            );
        } catch (IOException pExcepcion) {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_MUSICA_DANADO, pExcepcion);
        }
    }

    public synchronized List<EventoMusical> leerComandos(long pNumeroRegistroEncabezado)
        throws ArchivoDanadoException {
        EncabezadoGrabacion encabezado = leerEncabezado(pNumeroRegistroEncabezado);
        try (RandomAccessFile archivo = abrirParaLectura()) {
            validarLongitud(archivo);
            List<EventoMusical> eventos = new ArrayList<>();
            for (
                long numeroRegistro = encabezado.primerRegistroComando();
                numeroRegistro <= encabezado.ultimoRegistroComando();
                numeroRegistro++
            ) {
                archivo.seek(offsetRegistro(numeroRegistro));
                eventos.add(leerComando(archivo));
            }
            return List.copyOf(eventos);
        } catch (IOException pExcepcion) {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_MUSICA_DANADO, pExcepcion);
        }
    }

    public synchronized LectorComandos abrirLectorComandos(EncabezadoGrabacion pEncabezado)
        throws ArchivoDanadoException {
        Objects.requireNonNull(pEncabezado);
        DataInputStream entrada = null;
        try {
            long cantidadBytes = Files.size(archivoMusica);
            if (cantidadBytes % IConstants.TAM_REGISTRO_MUSICA != 0) {
                throw new IOException(IConstants.ERROR_REGISTRO_MUSICA_INVALIDO);
            }
            EncabezadoGrabacion encabezadoReal = leerEncabezado(pEncabezado.numeroRegistro());
            if (!encabezadoReal.equals(pEncabezado)) {
                throw new IOException(IConstants.ERROR_REGISTRO_MUSICA_INVALIDO);
            }
            entrada = new DataInputStream(new BufferedInputStream(Files.newInputStream(archivoMusica)));
            entrada.skipNBytes(offsetRegistro(encabezadoReal.primerRegistroComando()));
            return new LectorComandos(entrada, encabezadoReal.ultimoRegistroComando()
                - encabezadoReal.primerRegistroComando() + 1);
        } catch (IOException pExcepcion) {
            if (entrada != null) {
                try {
                    entrada.close();
                } catch (IOException pErrorCierre) {
                    pExcepcion.addSuppressed(pErrorCierre);
                }
            }
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_MUSICA_DANADO, pExcepcion);
        }
    }

    public synchronized void truncarHasta(long pLongitudBytes) throws ArchivoDanadoException {
        try (RandomAccessFile archivo = abrirParaLecturaEscritura()) {
            validarLongitud(archivo);
            if (pLongitudBytes < 0
                || pLongitudBytes > archivo.length()
                || pLongitudBytes % IConstants.TAM_REGISTRO_MUSICA != 0) {
                throw new IOException(IConstants.ERROR_REGISTRO_MUSICA_INVALIDO);
            }
            archivo.setLength(pLongitudBytes);
        } catch (IOException pExcepcion) {
            throw new ArchivoDanadoException(IConstants.ERROR_ARCHIVO_MUSICA_DANADO, pExcepcion);
        }
    }

    private RandomAccessFile abrirParaEscritura() throws IOException {
        return new RandomAccessFile(archivoMusica.toFile(), IConstants.MODO_ARCHIVO_LECTURA_ESCRITURA);
    }

    private RandomAccessFile abrirParaLecturaEscritura() throws IOException {
        return new RandomAccessFile(archivoMusica.toFile(), IConstants.MODO_ARCHIVO_LECTURA_ESCRITURA);
    }

    private RandomAccessFile abrirParaLectura() throws IOException {
        return new RandomAccessFile(archivoMusica.toFile(), IConstants.MODO_ARCHIVO_LECTURA);
    }

    private void prepararCarpeta() throws IOException {
        Path carpeta = archivoMusica.getParent();
        if (carpeta != null) {
            Files.createDirectories(carpeta);
        }
    }

    private static void validarLongitud(RandomAccessFile pArchivo) throws IOException {
        if (pArchivo.length() % IConstants.TAM_REGISTRO_MUSICA != 0) {
            throw new IOException(IConstants.ERROR_REGISTRO_MUSICA_INVALIDO);
        }
    }

    private static void validarNumeroRegistro(long pNumeroRegistro, long pCantidadRegistros)
        throws IOException {
        if (pNumeroRegistro < 0 || pNumeroRegistro >= pCantidadRegistros) {
            throw new IOException(IConstants.ERROR_REGISTRO_MUSICA_INVALIDO);
        }
    }

    private static long offsetRegistro(long pNumeroRegistro) {
        return pNumeroRegistro * IConstants.TAM_REGISTRO_MUSICA;
    }

    private static void escribirEncabezado(
        RandomAccessFile pArchivo,
        String pNombre,
        long pPrimerRegistroComando,
        long pUltimoRegistroComando,
        long pFechaMs
    ) throws IOException {
        long inicio = pArchivo.getFilePointer();
        pArchivo.writeByte(IConstants.TIPO_REGISTRO_ENCABEZADO);
        escribirNombreFijo(pArchivo, pNombre);
        pArchivo.writeLong(pPrimerRegistroComando);
        pArchivo.writeLong(pUltimoRegistroComando);
        pArchivo.writeLong(pFechaMs);
        rellenarRegistro(pArchivo, inicio);
    }

    private static void escribirComando(RandomAccessFile pArchivo, EventoMusical pEvento)
        throws IOException {
        long inicio = pArchivo.getFilePointer();
        pArchivo.writeByte(IConstants.TIPO_REGISTRO_COMANDO);
        pArchivo.writeLong(pEvento.getInstanteMs());
        pArchivo.writeByte(codigoSynth(pEvento.getTipoSynth()));
        pArchivo.writeByte(pEvento.getAccion().ordinal());
        pArchivo.writeInt(pEvento.getNota());
        pArchivo.writeInt(valorEntero(pEvento.getDuracionMs()));
        pArchivo.writeInt(valorEntero(pEvento.getTercera()));
        pArchivo.writeFloat(valorDecimal(pEvento.getRatio1()));
        pArchivo.writeFloat(valorDecimal(pEvento.getRatio2()));
        pArchivo.writeFloat(valorDecimal(pEvento.getRatio3()));
        pArchivo.writeFloat(valorDecimal(pEvento.getAmplitud1()));
        pArchivo.writeFloat(valorDecimal(pEvento.getAmplitud2()));
        pArchivo.writeFloat(valorDecimal(pEvento.getAmplitud3()));
        rellenarRegistro(pArchivo, inicio);
    }

    private static void rellenarRegistro(RandomAccessFile pArchivo, long pInicio) throws IOException {
        long bytesEscritos = pArchivo.getFilePointer() - pInicio;
        if (bytesEscritos > IConstants.TAM_REGISTRO_MUSICA) {
            throw new IOException(IConstants.ERROR_REGISTRO_MUSICA_INVALIDO);
        }
        while (bytesEscritos < IConstants.TAM_REGISTRO_MUSICA) {
            pArchivo.writeByte(IConstants.BYTE_NULO);
            bytesEscritos++;
        }
    }

    private static void escribirNombreFijo(RandomAccessFile pArchivo, String pNombre)
        throws IOException {
        for (int indice = 0; indice < IConstants.LARGO_NOMBRE; indice++) {
            char caracter = indice < pNombre.length()
                ? pNombre.charAt(indice)
                : IConstants.CARACTER_RELLENO_INDICE;
            pArchivo.writeChar(caracter);
        }
    }

    private static String leerNombreFijo(DataInput pArchivo) throws IOException {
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

    private static EventoMusical leerComando(DataInput pArchivo) throws IOException {
        if (pArchivo.readByte() != IConstants.TIPO_REGISTRO_COMANDO) {
            throw new IOException(IConstants.ERROR_REGISTRO_MUSICA_INVALIDO);
        }
        long instanteMs = pArchivo.readLong();
        String tipoSynth = nombreSynth(pArchivo.readByte());
        int ordinalAccion = pArchivo.readUnsignedByte();
        EventoMusical.Accion[] acciones = EventoMusical.Accion.values();
        if (ordinalAccion >= acciones.length) {
            throw new IOException(IConstants.ERROR_REGISTRO_MUSICA_INVALIDO);
        }
        int nota = pArchivo.readInt();
        Integer duracionMs = leerEntero(pArchivo.readInt());
        Integer tercera = leerEntero(pArchivo.readInt());
        Float ratio1 = leerDecimal(pArchivo.readFloat());
        Float ratio2 = leerDecimal(pArchivo.readFloat());
        Float ratio3 = leerDecimal(pArchivo.readFloat());
        Float amplitud1 = leerDecimal(pArchivo.readFloat());
        Float amplitud2 = leerDecimal(pArchivo.readFloat());
        Float amplitud3 = leerDecimal(pArchivo.readFloat());
        int bytesRelleno = IConstants.TAM_REGISTRO_MUSICA
            - IConstants.BYTES_DATOS_COMANDO_MUSICA;
        for (int indice = 0; indice < bytesRelleno; indice++) {
            pArchivo.readByte();
        }
        return new EventoMusical(
            instanteMs,
            tipoSynth,
            acciones[ordinalAccion],
            nota,
            duracionMs,
            tercera,
            ratio1,
            ratio2,
            ratio3,
            amplitud1,
            amplitud2,
            amplitud3
        );
    }

    private static byte codigoSynth(String pTipoSynth) throws IOException {
        if (IConstants.SYNTH_PIANO.equals(pTipoSynth)) {
            return IConstants.CODIGO_SYNTH_PIANO;
        }
        if (IConstants.SYNTH_BAJO.equals(pTipoSynth)) {
            return IConstants.CODIGO_SYNTH_BAJO;
        }
        if (IConstants.SYNTH_ORGANO.equals(pTipoSynth)) {
            return IConstants.CODIGO_SYNTH_ORGANO;
        }
        throw new IOException(IConstants.ERROR_REGISTRO_MUSICA_INVALIDO);
    }

    private static String nombreSynth(byte pCodigoSynth) throws IOException {
        if (pCodigoSynth == IConstants.CODIGO_SYNTH_PIANO) {
            return IConstants.SYNTH_PIANO;
        }
        if (pCodigoSynth == IConstants.CODIGO_SYNTH_BAJO) {
            return IConstants.SYNTH_BAJO;
        }
        if (pCodigoSynth == IConstants.CODIGO_SYNTH_ORGANO) {
            return IConstants.SYNTH_ORGANO;
        }
        throw new IOException(IConstants.ERROR_REGISTRO_MUSICA_INVALIDO);
    }

    private static int valorEntero(Integer pValor) {
        return pValor == null ? IConstants.VALOR_AUSENTE_ENTERO : pValor;
    }

    private static float valorDecimal(Float pValor) {
        return pValor == null ? IConstants.VALOR_AUSENTE_DECIMAL : pValor;
    }

    private static Integer leerEntero(int pValor) {
        return pValor == IConstants.VALOR_AUSENTE_ENTERO ? null : pValor;
    }

    private static Float leerDecimal(float pValor) {
        return Float.isNaN(pValor) ? null : pValor;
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

    public static final class LectorComandos implements AutoCloseable {
        private final DataInputStream entrada;
        private long comandosRestantes;
        private boolean cerrado;

        private LectorComandos(DataInputStream pEntrada, long pComandosRestantes) {
            entrada = pEntrada;
            comandosRestantes = pComandosRestantes;
        }

        public EventoMusical leerSiguiente() throws ArchivoDanadoException {
            if (cerrado || comandosRestantes == 0) {
                return null;
            }
            try {
                EventoMusical evento = leerComando(entrada);
                comandosRestantes--;
                return evento;
            } catch (IOException pExcepcion) {
                throw new ArchivoDanadoException(
                    IConstants.ERROR_ARCHIVO_MUSICA_DANADO,
                    pExcepcion
                );
            }
        }

        @Override
        public void close() throws ArchivoDanadoException {
            if (cerrado) {
                return;
            }
            cerrado = true;
            try {
                entrada.close();
            } catch (IOException pExcepcion) {
                throw new ArchivoDanadoException(
                    IConstants.ERROR_ARCHIVO_MUSICA_DANADO,
                    pExcepcion
                );
            }
        }
    }
}
