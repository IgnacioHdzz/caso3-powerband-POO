package powerband.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingUtilities;
import powerband.dto.EncabezadoGrabacion;
import powerband.dto.EventoMusical;
import powerband.dto.RegistroLista;
import powerband.excepciones.ArchivoDanadoException;
import powerband.excepciones.NombreInvalidoException;
import powerband.excepciones.NombreRepetidoException;
import powerband.excepciones.PowerBandException;
import powerband.repository.RepositorioLista;
import powerband.service.ClienteSuperCollider;
import powerband.service.IObservadorComandos;
import powerband.service.Reproductor;
import powerband.service.ServicioGrabacion;
import powerband.util.IConstants;

public final class VentanaEditor extends JFrame implements IObservadorComandos {
    private final ClienteSuperCollider clienteSuperCollider;
    private final ServicioGrabacion servicioGrabacion;
    private final Reproductor reproductor;
    private final RepositorioLista repositorioLista;
    private final Runnable alCerrar;
    private final DefaultListModel<String> modeloComandos;
    private final JButton botonCargar;
    private final JButton botonGrabacion;
    private final JButton botonReproduccion;
    private final JLabel etiquetaGrabacion;
    private final JLabel etiquetaEstado;
    private volatile boolean cerrada;
    private boolean grabando;
    private EncabezadoGrabacion grabacionCargada;

    public VentanaEditor(
        ClienteSuperCollider pClienteSuperCollider,
        ServicioGrabacion pServicioGrabacion,
        Reproductor pReproductor,
        RepositorioLista pRepositorioLista,
        Runnable pAlCerrar
    ) {
        super(IConstants.TITULO_VENTANA_EDITOR);
        clienteSuperCollider = Objects.requireNonNull(pClienteSuperCollider);
        servicioGrabacion = Objects.requireNonNull(pServicioGrabacion);
        reproductor = Objects.requireNonNull(pReproductor);
        repositorioLista = Objects.requireNonNull(pRepositorioLista);
        alCerrar = Objects.requireNonNull(pAlCerrar);
        modeloComandos = new DefaultListModel<>();
        botonCargar = new JButton(IConstants.TEXTO_BOTON_CARGAR);
        botonGrabacion = new JButton(IConstants.TEXTO_BOTON_GRABAR);
        botonReproduccion = new JButton(IConstants.TEXTO_BOTON_REPRODUCIR);
        botonReproduccion.setEnabled(false);
        etiquetaGrabacion = new JLabel(
            IConstants.TEXTO_GRABACION_CARGADA + IConstants.TEXTO_GRABACION_SIN_CARGAR
        );
        etiquetaEstado = new JLabel(IConstants.TEXTO_ETIQUETA_ESTADO + IConstants.ESTADO_LISTO);

        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setPreferredSize(new Dimension(
            IConstants.ANCHO_VENTANA_EDITOR,
            IConstants.ALTO_VENTANA_EDITOR
        ));
        setLayout(new BorderLayout());
        agregarMonitor();
        agregarControles();
        botonCargar.addActionListener(pEvento -> cargarGrabacion());
        botonGrabacion.addActionListener(pEvento -> cambiarEstadoGrabacion());
        botonReproduccion.addActionListener(pEvento -> cambiarEstadoReproduccion());
        reproductor.establecerOyente(new Reproductor.Oyente() {
            @Override
            public void alFinalizar(boolean pDetenida) {
                SwingUtilities.invokeLater(() -> finalizarReproduccion(pDetenida));
            }

            @Override
            public void alFallar(PowerBandException pError) {
                SwingUtilities.invokeLater(() -> fallarReproduccion(pError));
            }
        });
        clienteSuperCollider.agregarObservador(this);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent pEvento) {
                cerrada = true;
                clienteSuperCollider.quitarObservador(VentanaEditor.this);
                reproductor.close();
                alCerrar.run();
            }
        });
        pack();
        setLocationRelativeTo(null);
    }

    @Override
    public void actualizar(EventoMusical pEvento) {
        SwingUtilities.invokeLater(() -> {
            if (cerrada) {
                return;
            }
            modeloComandos.addElement(formatearEvento(pEvento));
            while (modeloComandos.size() > IConstants.MAX_COMANDOS_MONITOR) {
                modeloComandos.remove(0);
            }
        });
    }

    private void agregarMonitor() {
        JList<String> listaComandos = new JList<>(modeloComandos);
        listaComandos.setVisibleRowCount(IConstants.FILAS_LISTA_MONITOR);
        add(new JScrollPane(listaComandos), BorderLayout.CENTER);
    }

    private void agregarControles() {
        JPanel controles = new JPanel(new FlowLayout(FlowLayout.LEADING));
        controles.add(botonCargar);
        controles.add(botonGrabacion);
        controles.add(botonReproduccion);
        controles.add(etiquetaGrabacion);
        controles.add(etiquetaEstado);
        add(controles, BorderLayout.SOUTH);
    }

    private void cargarGrabacion() {
        try {
            List<RegistroLista> registros = repositorioLista.leerTodos();
            if (registros.isEmpty()) {
                JOptionPane.showMessageDialog(
                    this,
                    IConstants.MENSAJE_NO_HAY_GRABACIONES,
                    IConstants.TITULO_DIALOGO_CARGAR,
                    JOptionPane.INFORMATION_MESSAGE
                );
                return;
            }
            OpcionGrabacion[] opciones = registros.stream()
                .map(pRegistro -> new OpcionGrabacion(pRegistro, formatearFecha(pRegistro.fechaMs())))
                .toArray(OpcionGrabacion[]::new);
            OpcionGrabacion seleccion = (OpcionGrabacion) JOptionPane.showInputDialog(
                this,
                IConstants.MENSAJE_SELECCIONAR_GRABACION,
                IConstants.TITULO_DIALOGO_CARGAR,
                JOptionPane.QUESTION_MESSAGE,
                null,
                opciones,
                opciones[0]
            );
            if (seleccion == null) {
                return;
            }
            grabacionCargada = reproductor.cargar(seleccion.registro().nombre());
            etiquetaGrabacion.setText(
                IConstants.TEXTO_GRABACION_CARGADA + grabacionCargada.nombre()
            );
            actualizarControles();
        } catch (PowerBandException | IllegalStateException pExcepcion) {
            mostrarError(pExcepcion);
        }
    }

    private void cambiarEstadoGrabacion() {
        if (grabando) {
            detenerGrabacion();
        } else {
            iniciarGrabacion();
        }
    }

    private void iniciarGrabacion() {
        try {
            servicioGrabacion.iniciar();
            grabando = true;
            botonGrabacion.setText(IConstants.TEXTO_BOTON_DETENER);
            actualizarEstado(IConstants.ESTADO_GRABANDO);
            actualizarControles();
        } catch (PowerBandException | IllegalStateException pExcepcion) {
            mostrarError(pExcepcion);
        }
    }

    private void detenerGrabacion() {
        try {
            grabando = false;
            botonGrabacion.setText(IConstants.TEXTO_BOTON_GRABAR);
            if (!servicioGrabacion.detener()) {
                actualizarEstado(IConstants.ESTADO_SIN_COMANDOS);
                actualizarControles();
                return;
            }
            actualizarEstado(IConstants.ESTADO_DETENIDA);
            actualizarControles();
            solicitarNombre();
        } catch (PowerBandException | IllegalStateException pExcepcion) {
            mostrarError(pExcepcion);
        }
    }

    private void solicitarNombre() {
        while (true) {
            String nombre = JOptionPane.showInputDialog(
                this,
                IConstants.MENSAJE_DIALOGO_NOMBRE,
                IConstants.TITULO_DIALOGO_NOMBRE,
                JOptionPane.QUESTION_MESSAGE
            );
            if (nombre == null) {
                descartarGrabacion();
                return;
            }
            try {
                servicioGrabacion.guardar(nombre);
                actualizarEstado(IConstants.ESTADO_GRABACION_GUARDADA + nombre.trim());
                return;
            } catch (NombreRepetidoException pExcepcion) {
                JOptionPane.showMessageDialog(
                    this,
                    IConstants.MENSAJE_NOMBRE_REPETIDO,
                    IConstants.TITULO_DIALOGO_NOMBRE,
                    JOptionPane.ERROR_MESSAGE
                );
            } catch (NombreInvalidoException pExcepcion) {
                JOptionPane.showMessageDialog(
                    this,
                    IConstants.MENSAJE_NOMBRE_INVALIDO,
                    IConstants.TITULO_DIALOGO_NOMBRE,
                    JOptionPane.ERROR_MESSAGE
                );
            } catch (PowerBandException pExcepcion) {
                actualizarEstado(IConstants.ESTADO_ERROR_GRABACION + pExcepcion.getMessage());
                mostrarError(pExcepcion);
                return;
            }
        }
    }

    private void descartarGrabacion() {
        try {
            servicioGrabacion.descartar();
            actualizarEstado(IConstants.ESTADO_GRABACION_DESCARTADA);
        } catch (ArchivoDanadoException pExcepcion) {
            actualizarEstado(IConstants.ESTADO_ERROR_GRABACION + pExcepcion.getMessage());
            mostrarError(pExcepcion);
        }
    }

    private void actualizarEstado(String pEstado) {
        etiquetaEstado.setText(IConstants.TEXTO_ETIQUETA_ESTADO + pEstado);
    }

    private void cambiarEstadoReproduccion() {
        if (reproductor.estaReproduciendo()) {
            reproductor.detener();
            return;
        }
        if (grabando || grabacionCargada == null) {
            return;
        }
        try {
            reproductor.iniciar();
            botonReproduccion.setText(IConstants.TEXTO_BOTON_DETENER_REPRODUCCION);
            actualizarEstado(IConstants.ESTADO_REPRODUCIENDO);
            actualizarControles();
        } catch (IllegalStateException pExcepcion) {
            mostrarError(pExcepcion);
        }
    }

    private void finalizarReproduccion(boolean pDetenida) {
        if (cerrada) {
            return;
        }
        botonReproduccion.setText(IConstants.TEXTO_BOTON_REPRODUCIR);
        actualizarEstado(pDetenida
            ? IConstants.ESTADO_REPRODUCCION_DETENIDA
            : IConstants.ESTADO_REPRODUCCION_FINALIZADA);
        actualizarControles();
    }

    private void fallarReproduccion(PowerBandException pError) {
        if (cerrada) {
            return;
        }
        botonReproduccion.setText(IConstants.TEXTO_BOTON_REPRODUCIR);
        actualizarEstado(IConstants.ESTADO_ERROR_REPRODUCCION + pError.getMessage());
        actualizarControles();
        mostrarError(pError);
    }

    private void actualizarControles() {
        boolean reproduciendo = reproductor.estaReproduciendo();
        botonCargar.setEnabled(!grabando && !reproduciendo);
        botonGrabacion.setEnabled(!reproduciendo);
        botonReproduccion.setEnabled(
            !grabando && (reproduciendo || grabacionCargada != null)
        );
    }

    private static String formatearFecha(long pFechaMs) {
        return DateTimeFormatter.ofPattern(
            IConstants.FORMATO_FECHA_GRABACION,
            Locale.forLanguageTag(IConstants.IDIOMA_FECHA_GRABACION)
        ).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(pFechaMs));
    }

    private void mostrarError(Exception pExcepcion) {
        JOptionPane.showMessageDialog(
            this,
            pExcepcion.getMessage(),
            IConstants.TITULO_VENTANA_EDITOR,
            JOptionPane.ERROR_MESSAGE
        );
    }

    private static String formatearEvento(EventoMusical pEvento) {
        return pEvento.getTipoSynth()
            + IConstants.SEPARADOR_MONITOR
            + pEvento.getAccion()
            + IConstants.SEPARADOR_MONITOR
            + IConstants.ETIQUETA_NOTA_MONITOR
            + pEvento.getNota()
            + IConstants.SEPARADOR_MONITOR
            + pEvento.getInstanteMs()
            + IConstants.SUFIJO_INSTANTE_MONITOR;
    }

    private record OpcionGrabacion(RegistroLista registro, String fechaLegible) {
        @Override
        public String toString() {
            return registro.nombre()
                + IConstants.SEPARADOR_FECHA_GRABACION
                + fechaLegible
                + IConstants.CIERRE_FECHA_GRABACION;
        }
    }
}
