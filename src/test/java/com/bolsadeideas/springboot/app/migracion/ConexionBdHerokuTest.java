package com.bolsadeideas.springboot.app.migracion;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** P-166: conversión de las variables de entorno de Heroku a conexión JDBC. */
class ConexionBdHerokuTest {

    private static Map<String, String> env(String... claveValor) {
        Map<String, String> m = new HashMap<>();
        for (int i = 0; i < claveValor.length; i += 2) {
            m.put(claveValor[i], claveValor[i + 1]);
        }
        return m;
    }

    @Test
    void convierteDatabaseUrlDeHerokuAJdbcConSsl() {
        ConexionBd c = ConexionBdHeroku.desdeEntorno(env(
                "DATABASE_URL", "postgres://usu:cl4ve@ec2-1-2-3-4.compute-1.amazonaws.com:5432/d8abc"));
        assertEquals("jdbc:postgresql://ec2-1-2-3-4.compute-1.amazonaws.com:5432/d8abc?sslmode=require",
                c.getJdbcUrl());
        assertEquals("usu", c.getUsuario());
        assertEquals("cl4ve", c.getPassword());
        assertEquals("DATABASE_URL", c.getOrigen());
    }

    @Test
    void aceptaEsquemaPostgresqlPuertoPorDefectoYSslmodeExplicito() {
        ConexionBd c = ConexionBdHeroku.desdeUrl("postgresql://u:p@localhost/bd?sslmode=disable", null, null, "X");
        assertEquals("jdbc:postgresql://localhost:5432/bd?sslmode=disable", c.getJdbcUrl());
        assertEquals("u", c.getUsuario());
        assertEquals("p", c.getPassword());
    }

    @Test
    void decodificaCaracteresEspecialesDeLaClave() {
        ConexionBd c = ConexionBdHeroku.desdeUrl("postgres://u%40x:a%3Ab%2Fc+d@h:6543/bd", null, null, "X");
        assertEquals("u@x", c.getUsuario());
        assertEquals("a:b/c+d", c.getPassword());
        assertEquals("jdbc:postgresql://h:6543/bd?sslmode=require", c.getJdbcUrl());
    }

    @Test
    void springDatasourceUrlTienePrioridadComoEnApplicationProd() {
        ConexionBd c = ConexionBdHeroku.desdeEntorno(env(
                "SPRING_DATASOURCE_URL", "jdbc:postgresql://a:5432/app",
                "SPRING_DATASOURCE_USERNAME", "ua",
                "SPRING_DATASOURCE_PASSWORD", "pa",
                "JDBC_DATABASE_URL", "jdbc:postgresql://b:5432/otra",
                "DATABASE_URL", "postgres://u:p@c:5432/tercera"));
        assertEquals("jdbc:postgresql://a:5432/app", c.getJdbcUrl());
        assertEquals("ua", c.getUsuario());
        assertEquals("pa", c.getPassword());
        assertEquals("SPRING_DATASOURCE_URL", c.getOrigen());
    }

    @Test
    void jdbcDatabaseUrlAntesQueDatabaseUrlYSinCredencialesEnLaUrl() {
        ConexionBd c = ConexionBdHeroku.desdeEntorno(env(
                "SPRING_DATASOURCE_URL", "  ",
                "JDBC_DATABASE_URL", "jdbc:postgresql://b:5432/bd?password=pw&sslmode=require&user=us",
                "DATABASE_URL", "postgres://u:p@c:5432/tercera"));
        assertEquals("jdbc:postgresql://b:5432/bd?sslmode=require", c.getJdbcUrl());
        assertEquals("us", c.getUsuario());
        assertEquals("pw", c.getPassword());
        assertEquals("JDBC_DATABASE_URL", c.getOrigen());
    }

    @Test
    void usuarioYClaveExplicitosGananALosDeLaUrl() {
        ConexionBd c = ConexionBdHeroku.desdeEntorno(env(
                "JDBC_DATABASE_URL", "jdbc:postgresql://b:5432/bd?user=viejo&password=vieja",
                "JDBC_DATABASE_USERNAME", "nuevo",
                "JDBC_DATABASE_PASSWORD", "nueva"));
        assertEquals("jdbc:postgresql://b:5432/bd", c.getJdbcUrl());
        assertEquals("nuevo", c.getUsuario());
        assertEquals("nueva", c.getPassword());
    }

    @Test
    void toStringYErroresNoMuestranCredenciales() {
        ConexionBd c = ConexionBdHeroku.desdeEntorno(env("DATABASE_URL", "postgres://usu:supersecreta@h:5432/bd"));
        assertFalse(c.toString().contains("supersecreta"));
        assertFalse(c.toString().contains("usu"));

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> ConexionBdHeroku.desdeEntorno(env("DATABASE_URL", "mysql://usu:supersecreta@h/bd")));
        assertFalse(e.getMessage().contains("supersecreta"));
        IllegalArgumentException sinBd = assertThrows(IllegalArgumentException.class,
                () -> ConexionBdHeroku.desdeEntorno(env("DATABASE_URL", "postgres://usu:supersecreta@h:5432")));
        assertFalse(sinBd.getMessage().contains("supersecreta"));
    }

    @Test
    void sinVariablesFallaConMensajeClaro() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> ConexionBdHeroku.desdeEntorno(env()));
        assertTrue(e.getMessage().contains("DATABASE_URL"));
    }
}
