package powerband.excepciones;

import powerband.util.IConstants;

public class GrabacionNoEncontradaException extends PowerBandException {
    private static final long serialVersionUID = IConstants.SERIAL_VERSION_UID;

    public GrabacionNoEncontradaException(String pMensaje) {
        super(pMensaje);
    }
}
