package powerband.excepciones;

import powerband.util.IConstants;

public class NombreInvalidoException extends PowerBandException {
    private static final long serialVersionUID = IConstants.SERIAL_VERSION_UID;

    public NombreInvalidoException(String pMensaje) {
        super(pMensaje);
    }
}
