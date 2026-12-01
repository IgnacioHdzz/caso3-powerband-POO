package powerband.excepciones;

import powerband.util.IConstants;

public class NombreRepetidoException extends PowerBandException {
    private static final long serialVersionUID = IConstants.SERIAL_VERSION_UID;

    public NombreRepetidoException(String pMensaje) {
        super(pMensaje);
    }
}
