package powerband.service;

import powerband.dto.EventoMusical;
import powerband.excepciones.PowerBandException;

@FunctionalInterface
public interface IObservadorComandos {
    void actualizar(EventoMusical pEvento) throws PowerBandException;
}
