package powerband.dto;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import powerband.util.IConstants;

public final class RegistroIndice {
    private final String nombre;
    private final long posicion;

    public RegistroIndice(String pNombre, long pPosicion) {
        nombre = pNombre;
        posicion = pPosicion;
    }

    public String getNombre() {
        return nombre;
    }

    public long getPosicion() {
        return posicion;
    }

    public void escribir(DataOutput pSalida) throws IOException {
        pSalida.writeChars(nombre);
        for (int indice = nombre.length(); indice < IConstants.LARGO_NOMBRE; indice++) {
            pSalida.writeChar(IConstants.CARACTER_RELLENO_INDICE);
        }
        pSalida.writeLong(posicion);
    }

    public static RegistroIndice leer(DataInput pEntrada) throws IOException {
        StringBuilder nombre = new StringBuilder(IConstants.LARGO_NOMBRE);
        for (int indice = 0; indice < IConstants.LARGO_NOMBRE; indice++) {
            nombre.append(pEntrada.readChar());
        }
        while (
            !nombre.isEmpty()
                && nombre.charAt(nombre.length() - 1) == IConstants.CARACTER_RELLENO_INDICE
        ) {
            nombre.setLength(nombre.length() - 1);
        }
        return new RegistroIndice(nombre.toString(), pEntrada.readLong());
    }
}
