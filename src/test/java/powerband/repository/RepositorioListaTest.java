package powerband.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import powerband.dto.RegistroLista;
import powerband.util.IConstants;

class RepositorioListaTest {
    @TempDir
    private Path carpetaTemporal;

    @Test
    void agregaRegistrosFijosEnOrdenCronologico() throws Exception {
        Path rutaLista = carpetaTemporal.resolve(IConstants.RUTA_ARCHIVO_LISTA);
        RepositorioLista repositorio = new RepositorioLista(rutaLista);

        repositorio.agregar("Primera", 100L);
        repositorio.agregar("Segunda", 200L);

        assertEquals(2L * IConstants.TAM_REGISTRO_LISTA, Files.size(rutaLista));
        assertEquals(
            List.of(
                new RegistroLista("Primera", 100L),
                new RegistroLista("Segunda", 200L)
            ),
            repositorio.leerTodos()
        );
    }
}
