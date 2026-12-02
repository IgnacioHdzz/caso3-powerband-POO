package powerband.dto;

public record EncabezadoGrabacion(
    long numeroRegistro,
    String nombre,
    long primerRegistroComando,
    long ultimoRegistroComando,
    long fechaMs
) {
}
