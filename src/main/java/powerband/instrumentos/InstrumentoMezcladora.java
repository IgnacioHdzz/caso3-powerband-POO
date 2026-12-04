package powerband.instrumentos;

import javax.sound.midi.MidiDevice;
import javax.sound.midi.MidiMessage;
import javax.sound.midi.MidiSystem;
import javax.sound.midi.MidiUnavailableException;
import javax.sound.midi.Receiver;
import javax.sound.midi.Sequencer;
import javax.sound.midi.ShortMessage;
import javax.sound.midi.Synthesizer;
import javax.sound.midi.Transmitter;
import powerband.dto.EventoMusical;
import powerband.excepciones.DispositivoNoDisponibleException;
import powerband.excepciones.PowerBandException;
import powerband.model.ComandoSynth;
import powerband.util.IConstants;

public final class InstrumentoMezcladora extends Instrumento {
    private final Receiver receptor;
    private int duracionMs = IConstants.DURACION_ACORDE_INICIAL_MS;
    private boolean esMayor = true;
    private MidiDevice dispositivo;
    private Transmitter transmisor;

    public InstrumentoMezcladora(ComandoSynth pComandoSynth) {
        super(pComandoSynth);
        receptor = new ReceptorMezcladora();
    }

    @Override
    public synchronized void iniciar() throws DispositivoNoDisponibleException {
        if (transmisor != null) {
            return;
        }

        MidiDevice dispositivoSeleccionado = buscarDispositivo();
        Transmitter transmisorAbierto = null;
        try {
            dispositivoSeleccionado.open();
            transmisorAbierto = dispositivoSeleccionado.getTransmitter();
            transmisorAbierto.setReceiver(receptor);
            dispositivo = dispositivoSeleccionado;
            transmisor = transmisorAbierto;
        } catch (MidiUnavailableException | IllegalArgumentException | IllegalStateException
                 | SecurityException pExcepcion) {
            cerrarRecursosParciales(dispositivoSeleccionado, transmisorAbierto);
            throw new DispositivoNoDisponibleException(
                IConstants.ERROR_INICIALIZAR_MEZCLADORA_MIDI,
                pExcepcion
            );
        }
    }

    @Override
    public synchronized void detener() {
        Transmitter transmisorDetener = transmisor;
        MidiDevice dispositivoDetener = dispositivo;
        transmisor = null;
        dispositivo = null;

        if (transmisorDetener != null) {
            transmisorDetener.close();
        }
        if (dispositivoDetener != null && dispositivoDetener.isOpen()) {
            dispositivoDetener.close();
        }
    }

    Receiver obtenerReceptor() {
        return receptor;
    }

    private static MidiDevice buscarDispositivo() throws DispositivoNoDisponibleException {
        try {
            for (MidiDevice.Info informacion : MidiSystem.getMidiDeviceInfo()) {
                MidiDevice dispositivoCandidato = MidiSystem.getMidiDevice(informacion);
                if (!(dispositivoCandidato instanceof Sequencer)
                    && !(dispositivoCandidato instanceof Synthesizer)
                    && dispositivoCandidato.getMaxTransmitters() != IConstants.MIDI_CANTIDAD_TRANSMISORES_NINGUNO) {
                    return dispositivoCandidato;
                }
            }
        } catch (MidiUnavailableException | SecurityException pExcepcion) {
            throw new DispositivoNoDisponibleException(
                IConstants.ERROR_INICIALIZAR_MEZCLADORA_MIDI,
                pExcepcion
            );
        }
        throw new DispositivoNoDisponibleException(IConstants.ERROR_MEZCLADORA_MIDI_NO_DISPONIBLE);
    }

    private static void cerrarRecursosParciales(MidiDevice pDispositivo, Transmitter pTransmisor) {
        if (pTransmisor != null) {
            pTransmisor.close();
        }
        if (pDispositivo.isOpen()) {
            pDispositivo.close();
        }
    }

    private static int[] obtenerEscala() {
        return new int[] {
            IConstants.NOTA_MEZCLADORA_ESCALA_01,
            IConstants.NOTA_MEZCLADORA_ESCALA_02,
            IConstants.NOTA_MEZCLADORA_ESCALA_03,
            IConstants.NOTA_MEZCLADORA_ESCALA_04,
            IConstants.NOTA_MEZCLADORA_ESCALA_05,
            IConstants.NOTA_MEZCLADORA_ESCALA_06,
            IConstants.NOTA_MEZCLADORA_ESCALA_07,
            IConstants.NOTA_MEZCLADORA_ESCALA_08
        };
    }

    private final class ReceptorMezcladora implements Receiver {
        @Override
        public synchronized void send(MidiMessage pMensaje, long pInstante) {
            if (!(pMensaje instanceof ShortMessage mensajeCorto)) {
                return;
            }
            if (mensajeCorto.getCommand() == ShortMessage.NOTE_ON) {
                procesarNota(mensajeCorto);
            } else if (mensajeCorto.getCommand() == ShortMessage.CONTROL_CHANGE) {
                procesarControl(mensajeCorto);
            }
        }

        @Override
        public void close() {
        }

        private void procesarNota(ShortMessage pMensaje) {
            int notaPad = pMensaje.getData1();
            if (pMensaje.getChannel() != IConstants.MIDI_CANAL_PADS
                || pMensaje.getData2() <= IConstants.MIDI_VELOCIDAD_SILENCIO
                || notaPad < IConstants.MIDI_NOTA_PAD_INICIAL
                || notaPad >= IConstants.MIDI_NOTA_PAD_INICIAL + IConstants.CANTIDAD_PADS_MEZCLADORA) {
                return;
            }
            ejecutarDisparo(obtenerEscala()[notaPad - IConstants.MIDI_NOTA_PAD_INICIAL]);
        }

        private void procesarControl(ShortMessage pMensaje) {
            int canal = pMensaje.getChannel();
            int controlador = pMensaje.getData1();
            int valor = pMensaje.getData2();
            if (controlador >= IConstants.MIDI_CONTROLADOR_ALTA_RESOLUCION_INICIAL) {
                return;
            }
            if (canal == IConstants.MIDI_CANAL_VOLUMEN
                && controlador == IConstants.MIDI_CONTROLADOR_VOLUMEN) {
                duracionMs = interpolarDuracion(valor);
            } else if (canal == IConstants.MIDI_CANAL_CROSSFADER
                && controlador == IConstants.MIDI_CONTROLADOR_CROSSFADER) {
                esMayor = valor >= IConstants.MIDI_UMBRAL_CROSSFADE_MAYOR;
            }
        }

        private int interpolarDuracion(int pValor) {
            double proporcion = pValor / (double) IConstants.MIDI_VALOR_CONTROL_MAXIMO;
            double duracion = IConstants.DURACION_ACORDE_MINIMA_MS
                + proporcion * (IConstants.DURACION_ACORDE_MAXIMA_MS - IConstants.DURACION_ACORDE_MINIMA_MS);
            return (int) Math.round(duracion);
        }

        private void ejecutarDisparo(int pNota) {
            try {
                obtenerComandoSynth().ejecutar(
                    EventoMusical.Accion.DISPARO,
                    pNota,
                    duracionMs,
                    esMayor ? IConstants.TERCERA_MAYOR_SEMITONOS : IConstants.TERCERA_MENOR_SEMITONOS,
                    null,
                    null
                );
            } catch (PowerBandException pExcepcion) {
                System.err.println(IConstants.ERROR_INTERNO_INSTRUMENTO + pExcepcion.getMessage());
            }
        }
    }
}
