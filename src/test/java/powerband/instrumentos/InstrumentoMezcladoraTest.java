package powerband.instrumentos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import javax.sound.midi.Receiver;
import javax.sound.midi.ShortMessage;
import org.junit.jupiter.api.Test;
import powerband.dto.EventoMusical;
import powerband.helpers.TransporteOscFalso;
import powerband.service.ClienteSuperCollider;
import powerband.util.IConstants;

class InstrumentoMezcladoraTest {
    @Test
    void cadaPadDisparaSuNotaDeLaEscala() throws Exception {
        try (ClienteSuperCollider cliente = crearCliente()) {
            ComandoSynthFalso comando = new ComandoSynthFalso(cliente);
            InstrumentoMezcladora instrumento = new InstrumentoMezcladora(comando);
            Receiver receptor = instrumento.obtenerReceptor();
            int[] notas = {
                IConstants.NOTA_MEZCLADORA_ESCALA_01,
                IConstants.NOTA_MEZCLADORA_ESCALA_02,
                IConstants.NOTA_MEZCLADORA_ESCALA_03,
                IConstants.NOTA_MEZCLADORA_ESCALA_04,
                IConstants.NOTA_MEZCLADORA_ESCALA_05,
                IConstants.NOTA_MEZCLADORA_ESCALA_06,
                IConstants.NOTA_MEZCLADORA_ESCALA_07,
                IConstants.NOTA_MEZCLADORA_ESCALA_08
            };

            for (int pad = IConstants.MIDI_NOTA_PAD_INICIAL; pad < notas.length; pad++) {
                receptor.send(
                    crearMensaje(
                        ShortMessage.NOTE_ON,
                        IConstants.MIDI_CANAL_PADS,
                        pad,
                        IConstants.MIDI_VALOR_CONTROL_MAXIMO
                    ),
                    0
                );
                ComandoSynthFalso.Llamada llamada = comando.obtenerLlamadas().get(pad);
                assertEquals(EventoMusical.Accion.DISPARO, llamada.accion());
                assertEquals(notas[pad], llamada.nota());
                assertEquals(IConstants.DURACION_ACORDE_INICIAL_MS, llamada.duracionMs());
                assertEquals(IConstants.TERCERA_MAYOR_SEMITONOS, llamada.tercera());
                assertNull(llamada.ratios());
                assertNull(llamada.amplitudes());
            }
            assertEquals(IConstants.CANTIDAD_PADS_MEZCLADORA, comando.obtenerLlamadas().size());
        }
    }

    @Test
    void mensajesDeSoltarPadYCanalesDePadIncorrectosSeIgnoran() throws Exception {
        try (ClienteSuperCollider cliente = crearCliente()) {
            ComandoSynthFalso comando = new ComandoSynthFalso(cliente);
            InstrumentoMezcladora instrumento = new InstrumentoMezcladora(comando);
            Receiver receptor = instrumento.obtenerReceptor();

            receptor.send(
                crearMensaje(
                    ShortMessage.NOTE_ON,
                    IConstants.MIDI_CANAL_PADS,
                    IConstants.MIDI_NOTA_PAD_INICIAL,
                    IConstants.MIDI_VELOCIDAD_SILENCIO
                ),
                0
            );
            receptor.send(
                crearMensaje(
                    ShortMessage.NOTE_OFF,
                    IConstants.MIDI_CANAL_PADS,
                    IConstants.MIDI_NOTA_PAD_INICIAL,
                    IConstants.MIDI_VALOR_CONTROL_MAXIMO
                ),
                0
            );
            receptor.send(
                crearMensaje(
                    ShortMessage.NOTE_ON,
                    IConstants.MIDI_CANAL_VOLUMEN,
                    IConstants.MIDI_NOTA_PAD_INICIAL,
                    IConstants.MIDI_VALOR_CONTROL_MAXIMO
                ),
                0
            );

            assertEquals(0, comando.obtenerLlamadas().size());
        }
    }

    @Test
    void perillaDefineDuracionSinCambiarLaCualidadYCrossfaderNoCambiaDuracion() throws Exception {
        try (ClienteSuperCollider cliente = crearCliente()) {
            ComandoSynthFalso comando = new ComandoSynthFalso(cliente);
            InstrumentoMezcladora instrumento = new InstrumentoMezcladora(comando);
            Receiver receptor = instrumento.obtenerReceptor();

            receptor.send(
                crearMensaje(
                    ShortMessage.CONTROL_CHANGE,
                    IConstants.MIDI_CANAL_VOLUMEN,
                    IConstants.MIDI_CONTROLADOR_VOLUMEN,
                    0
                ),
                0
            );
            enviarPad(receptor);
            assertEquals(IConstants.DURACION_ACORDE_MINIMA_MS, comando.obtenerLlamadas().get(0).duracionMs());
            assertEquals(IConstants.TERCERA_MAYOR_SEMITONOS, comando.obtenerLlamadas().get(0).tercera());

            receptor.send(
                crearMensaje(
                    ShortMessage.CONTROL_CHANGE,
                    IConstants.MIDI_CANAL_CROSSFADER,
                    IConstants.MIDI_CONTROLADOR_CROSSFADER,
                    IConstants.MIDI_UMBRAL_CROSSFADE_MAYOR - 1
                ),
                0
            );
            enviarPad(receptor);
            assertEquals(IConstants.DURACION_ACORDE_MINIMA_MS, comando.obtenerLlamadas().get(1).duracionMs());
            assertEquals(IConstants.TERCERA_MENOR_SEMITONOS, comando.obtenerLlamadas().get(1).tercera());

            receptor.send(
                crearMensaje(
                    ShortMessage.CONTROL_CHANGE,
                    IConstants.MIDI_CANAL_CROSSFADER,
                    IConstants.MIDI_CONTROLADOR_CROSSFADER,
                    IConstants.MIDI_UMBRAL_CROSSFADE_MAYOR
                ),
                0
            );
            receptor.send(
                crearMensaje(
                    ShortMessage.CONTROL_CHANGE,
                    IConstants.MIDI_CANAL_VOLUMEN,
                    IConstants.MIDI_CONTROLADOR_VOLUMEN,
                    IConstants.MIDI_VALOR_CONTROL_MAXIMO
                ),
                0
            );
            enviarPad(receptor);
            ComandoSynthFalso.Llamada ultima = comando.obtenerLlamadas().get(2);
            assertEquals(IConstants.DURACION_ACORDE_MAXIMA_MS, ultima.duracionMs());
            assertEquals(IConstants.TERCERA_MAYOR_SEMITONOS, ultima.tercera());
        }
    }

    @Test
    void controladoresDeAltaResolucionSeIgnoran() throws Exception {
        try (ClienteSuperCollider cliente = crearCliente()) {
            ComandoSynthFalso comando = new ComandoSynthFalso(cliente);
            InstrumentoMezcladora instrumento = new InstrumentoMezcladora(comando);
            Receiver receptor = instrumento.obtenerReceptor();

            receptor.send(
                crearMensaje(
                    ShortMessage.CONTROL_CHANGE,
                    IConstants.MIDI_CANAL_VOLUMEN,
                    IConstants.MIDI_CONTROLADOR_ALTA_RESOLUCION_INICIAL,
                    0
                ),
                0
            );
            receptor.send(
                crearMensaje(
                    ShortMessage.CONTROL_CHANGE,
                    IConstants.MIDI_CANAL_CROSSFADER,
                    IConstants.MIDI_CONTROLADOR_ALTA_RESOLUCION_INICIAL,
                    0
                ),
                0
            );
            receptor.send(
                crearMensaje(
                    ShortMessage.PROGRAM_CHANGE,
                    IConstants.MIDI_CANAL_PADS,
                    IConstants.MIDI_NOTA_PAD_INICIAL,
                    0
                ),
                0
            );
            enviarPad(receptor);

            ComandoSynthFalso.Llamada llamada = comando.obtenerLlamadas().get(0);
            assertEquals(IConstants.DURACION_ACORDE_INICIAL_MS, llamada.duracionMs());
            assertEquals(IConstants.TERCERA_MAYOR_SEMITONOS, llamada.tercera());
        }
    }

    private static void enviarPad(Receiver pReceptor) throws Exception {
        pReceptor.send(
            crearMensaje(
                ShortMessage.NOTE_ON,
                IConstants.MIDI_CANAL_PADS,
                IConstants.MIDI_NOTA_PAD_INICIAL,
                IConstants.MIDI_VALOR_CONTROL_MAXIMO
            ),
            0
        );
    }

    private static ShortMessage crearMensaje(int pComando, int pCanal, int pDato1, int pDato2)
        throws Exception {
        ShortMessage mensaje = new ShortMessage();
        mensaje.setMessage(pComando, pCanal, pDato1, pDato2);
        return mensaje;
    }

    private static ClienteSuperCollider crearCliente() throws Exception {
        return new ClienteSuperCollider(
            IConstants.HOST_SUPERCOLLIDER,
            IConstants.PUERTO_SUPERCOLLIDER,
            new TransporteOscFalso(),
            System::nanoTime
        );
    }
}
