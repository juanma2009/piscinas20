package com.bolsadeideas.springboot.app.migracion;

import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationContext;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-166: ni la aplicación web ni los tests ejecutan Flyway; solo la fase release de Heroku.
 * {@code @DataJpaTest} incluye la autoconfiguración de Flyway: si estuviera activa, aquí habría un bean
 * Flyway (y fallaría al ejecutar scripts de PostgreSQL sobre H2).
 */
@DataJpaTest
class FlywayDesactivadoTest {

    @Autowired ApplicationContext contexto;
    @MockBean IUploadFileService uploadFileService;

    @Test
    void elContextoDeTestNoCreaFlyway() {
        assertEquals(0, contexto.getBeanNamesForType(Flyway.class).length);
    }

    @Test
    void laConfiguracionPrincipalDesactivaFlywayYNingunPerfilLoActiva() throws IOException {
        Path recursos = Paths.get("src/main/resources");
        // Se lee del disco: en el classpath de test application.properties es el de src/test/resources.
        assertEquals("false", leer(recursos.resolve("application.properties")).getProperty("spring.flyway.enabled"));
        List<Path> perfiles;
        try (Stream<Path> s = Files.list(recursos)) {
            perfiles = s.filter(p -> p.getFileName().toString().matches("application.*\\.properties"))
                    .collect(Collectors.toList());
        }
        assertFalse(perfiles.isEmpty());
        for (Path p : perfiles) {
            String valor = leer(p).getProperty("spring.flyway.enabled");
            assertFalse("true".equalsIgnoreCase(valor == null ? "" : valor.trim()),
                    p.getFileName() + " activa Flyway en la aplicación web");
        }
    }

    private static Properties leer(Path p) throws IOException {
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(p)) {
            props.load(in);
        }
        return props;
    }
}
