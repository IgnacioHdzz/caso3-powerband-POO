package powerband.excepciones;

import powerband.util.IConstants;

public class ArchivoDanadoException extends PowerBandException {
    private static final long serialVersionUID = IConstants.SERIAL_VERSION_UID;

    public ArchivoDanadoException(String pMensaje, Throwable pCausa) {
        super(pMensaje, pCausa);
    }

    public ArchivoDanadoException(String pMensaje) {
        super(pMensaje);
    }
}
