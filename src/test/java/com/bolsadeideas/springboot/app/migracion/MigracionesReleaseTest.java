package com.bolsadeideas.springboot.app.migracion;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.MigrationState;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-166: configuración de las migraciones de la fase release y reglas de la carpeta db/migration.
 * Si dos PR eligen el mismo número de script, o alguien deja un fichero sin prefijo V, falla aquí
 * (en el CI) y no en el despliegue de Heroku.
 */
class MigracionesReleaseTest {

    private static final Path CARPETA = Paths.get("src/main/resources/db/migration");
    private static final Pattern NOMBRE = Pattern.compile("V(\\d+)__[A-Za-z0-9_]+\\.sql");

    @Test
    void configuracionDeLaFaseRelease() {
        FluentConfiguration conf = MigracionesRelease.configuracion(
                new ConexionBd("jdbc:h2:mem:p166conf;DB_CLOSE_DELAY=-1", "sa", "", "TEST"));
        assertTrue(conf.isBaselineOnMigrate());
        assertEquals("998", conf.getBaselineVersion().getVersion());
        assertTrue(conf.isOutOfOrder());
        assertTrue(conf.isCleanDisabled());
        assertTrue(conf.isValidateMigrationNaming());
        assertEquals(1, conf.getLocations().length);
        assertEquals("db/migration", conf.getLocations()[0].getPath());
    }

    @Test
    void ficherosDeLaCarpetaSiguenElPatronYNoRepitenVersion() throws IOException {
        Set<Long> versiones = new HashSet<>();
        try (Stream<Path> ficheros = Files.list(CARPETA)) {
            for (Path f : ficheros.collect(Collectors.toList())) {
                String nombre = f.getFileName().toString();
                Matcher m = NOMBRE.matcher(nombre);
                assertTrue(m.matches(), "Nombre no válido en db/migration (usar V<número>__<descripcion>.sql "
                        + "o mover a db/manual): " + nombre);
                assertTrue(versiones.add(Long.parseLong(m.group(1))), "Versión repetida: " + nombre);
            }
        }
        assertTrue(versiones.contains(999L) && versiones.contains(1020L));
    }

    @Test
    void ningunScriptUsaSentenciasQueNoVanEnTransaccion() throws IOException {
        // Flyway mete cada script en una transacción: CREATE INDEX CONCURRENTLY o VACUUM fallarían en el despliegue.
        try (Stream<Path> ficheros = Files.list(CARPETA)) {
            for (Path f : ficheros.collect(Collectors.toList())) {
                List<String> lineas = Files.readAllLines(f, StandardCharsets.UTF_8).stream()
                        .map(l -> l.replaceAll("--.*$", "").toUpperCase())
                        .collect(Collectors.toList());
                for (String l : lineas) {
                    assertFalse(l.contains("CONCURRENTLY"), f.getFileName() + ": CONCURRENTLY no va en transacción");
                    assertFalse(l.matches("\\s*VACUUM\\b.*"), f.getFileName() + ": VACUUM no va en transacción");
                }
            }
        }
    }

    @Test
    void flywayEncuentraTodosLosScriptsEnElClasspath() {
        // Solo lista (info), no ejecuta: los scripts son de PostgreSQL y esto es H2.
        Flyway flyway = MigracionesRelease.configuracion(
                new ConexionBd("jdbc:h2:mem:p166info;DB_CLOSE_DELAY=-1", "sa", "", "TEST")).load();
        MigrationInfo[] todos = flyway.info().all();
        long enCarpeta;
        try (Stream<Path> ficheros = Files.list(CARPETA)) {
            enCarpeta = ficheros.count();
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        assertEquals(enCarpeta, todos.length);
        assertTrue(Arrays.stream(todos).allMatch(i -> i.getState() == MigrationState.PENDING));
        assertEquals("999", todos[0].getVersion().getVersion());
    }

    @Test
    void desactivadasPorVariableNoHaceNada() {
        Map<String, String> env = new HashMap<>();
        env.put(MigracionesRelease.VARIABLE_DESACTIVAR, "true");
        assertEquals(0, MigracionesRelease.ejecutar(env));
    }

    @Test
    void sinBaseDeDatosConfiguradaDevuelveError() {
        assertEquals(1, MigracionesRelease.ejecutar(new HashMap<>()));
    }

    @Test
    void procfileLanzaEstaClaseEnLaFaseReleaseConElMismoJarQueLaWeb() throws IOException {
        List<String> procfile = Files.readAllLines(Paths.get("Procfile"), StandardCharsets.UTF_8);
        String release = procfile.stream().filter(l -> l.startsWith("release:")).findFirst()
                .orElseThrow(() -> new AssertionError("El Procfile no tiene línea release:"));
        String web = procfile.stream().filter(l -> l.startsWith("web:")).findFirst()
                .orElseThrow(() -> new AssertionError("El Procfile no tiene línea web:"));
        assertTrue(release.contains("-Dloader.main=" + MigracionesRelease.class.getName() + " "));
        assertTrue(release.contains("org.springframework.boot.loader.PropertiesLauncher"));
        Matcher jar = Pattern.compile("target/\\S+\\.jar").matcher(web);
        assertTrue(jar.find());
        assertTrue(release.contains("-cp " + jar.group()), "release y web deben usar el mismo JAR");
    }
}
