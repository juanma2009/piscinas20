package com.bolsadeideas.springboot.app.migracion;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.flywaydb.core.api.output.MigrateOutput;
import org.flywaydb.core.api.output.MigrateResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Map;

/**
 * P-166: aplica los scripts pendientes de {@code src/main/resources/db/migration} en la fase
 * <em>release</em> de Heroku (línea {@code release:} del {@code Procfile}), antes de activar la versión nueva.
 *
 * <p>Es un programa Java normal, sin contexto de Spring: no arranca Tomcat, Hibernate, Redis, tareas
 * programadas ni correo. Se lanza desde el mismo JAR con
 * {@code java -Dloader.main=...MigracionesRelease -cp <jar> org.springframework.boot.loader.PropertiesLauncher}.
 *
 * <p>Si algo falla, termina con código 1: Heroku no activa el despliegue y sigue la versión anterior.
 * Cada script va en su propia transacción (PostgreSQL), así que uno que falla no deja cambios a medias.
 */
public final class MigracionesRelease {

    private static final Logger log = LoggerFactory.getLogger(MigracionesRelease.class);

    /** Carpeta de scripts (la misma que hasta ahora). */
    static final String UBICACION = "classpath:db/migration";
    /**
     * Línea base: versión anterior al primer script (V999). En la primera ejecución sobre producción,
     * sin tabla de historial, Flyway registra la línea base 998 y ejecuta todos los scripts desde V999,
     * que son idempotentes (los ya aplicados a mano no cambian nada).
     */
    static final String VERSION_LINEA_BASE = "998";
    /** Variable de entorno de emergencia: con valor {@code true} la fase release no migra nada. */
    static final String VARIABLE_DESACTIVAR = "MIGRACIONES_AUTO_DESACTIVADAS";

    private MigracionesRelease() {
    }

    public static void main(String[] args) {
        nivelLogInfo();
        int codigo = ejecutar(System.getenv());
        System.exit(codigo);
    }

    /** Devuelve el código de salida: 0 bien (o nada que hacer), 1 error. */
    static int ejecutar(Map<String, String> env) {
        if ("true".equalsIgnoreCase(String.valueOf(env.get(VARIABLE_DESACTIVAR)).trim())) {
            log.warn("Migraciones: desactivadas con {}=true; no se aplica ningún script.", VARIABLE_DESACTIVAR);
            return 0;
        }
        try {
            ConexionBd conexion = ConexionBdHeroku.desdeEntorno(env);
            log.info("Migraciones: conexión tomada de {}.", conexion.getOrigen());
            Flyway flyway = configuracion(conexion).load();

            if (esquemaVacio(flyway.getConfiguration().getDataSource())) {
                // BD recién creada: aún no hay tablas (las crea Hibernate al arrancar la web con ddl-auto=update).
                // No se crea el historial: en el siguiente despliegue se registrará la línea base y se
                // aplicarán los scripts sobre las tablas ya creadas.
                log.warn("Migraciones: el esquema está vacío; se omiten hasta que Hibernate cree las tablas.");
                return 0;
            }

            MigrateResult resultado = flyway.migrate();
            if (resultado.migrationsExecuted == 0) {
                log.info("Migraciones: no hay scripts pendientes (versión {}).", resultado.initialSchemaVersion);
            } else {
                for (MigrateOutput m : resultado.migrations) {
                    log.info("Migraciones: aplicado V{} {} ({} ms).", m.version, m.description, m.executionTime);
                }
                log.info("Migraciones: {} script(s) aplicados; versión actual {}.",
                        resultado.migrationsExecuted, resultado.targetSchemaVersion);
            }
            return 0;
        } catch (Exception e) {
            log.error("Migraciones: ERROR, el despliegue se detiene y sigue activa la versión anterior. Motivo: {}",
                    e.getMessage());
            return 1;
        }
    }

    /** Configuración de Flyway para la fase release (pública en el paquete para los tests). */
    static FluentConfiguration configuracion(ConexionBd conexion) {
        return Flyway.configure()
                .dataSource(conexion.getJdbcUrl(), conexion.getUsuario(), conexion.getPassword())
                .locations(UBICACION)
                .baselineOnMigrate(true)
                .baselineVersion(VERSION_LINEA_BASE)
                .baselineDescription("Linea base P-166: scripts anteriores aplicados a mano")
                // Los PR en paralelo reservan números (p. ej. V1011 se fusiona después de V1020).
                .outOfOrder(true)
                // Cualquier fichero de la carpeta que no siga V<número>__<descripción>.sql es un error.
                .validateMigrationNaming(true)
                // Nunca borrar el esquema desde la fase release.
                .cleanDisabled(true)
                .connectRetries(3);
    }

    static boolean esquemaVacio(DataSource ds) throws Exception {
        try (Connection c = ds.getConnection();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT count(*) FROM information_schema.tables "
                     + "WHERE table_schema = current_schema() AND table_type = 'BASE TABLE'")) {
            rs.next();
            return rs.getLong(1) == 0;
        }
    }

    /** Sin la configuración de Spring Boot, Logback arranca en DEBUG: se deja en INFO. */
    private static void nivelLogInfo() {
        org.slf4j.Logger raiz = LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME);
        if (raiz instanceof ch.qos.logback.classic.Logger) {
            ((ch.qos.logback.classic.Logger) raiz).setLevel(ch.qos.logback.classic.Level.INFO);
            // "N rows affected" por cada sentencia: ruido en el log de release.
            org.slf4j.Logger sentencias = LoggerFactory.getLogger("org.flywaydb.core.internal.sqlscript");
            if (sentencias instanceof ch.qos.logback.classic.Logger) {
                ((ch.qos.logback.classic.Logger) sentencias).setLevel(ch.qos.logback.classic.Level.WARN);
            }
        }
    }
}
