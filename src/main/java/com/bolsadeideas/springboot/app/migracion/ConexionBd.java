package com.bolsadeideas.springboot.app.migracion;

import java.util.Objects;

/**
 * P-166: datos de conexión JDBC para las migraciones de la fase release.
 * La URL nunca lleva usuario ni contraseña (van aparte) y {@link #toString()} no los muestra,
 * para que no acaben en el log de Heroku.
 */
public final class ConexionBd {

    private final String jdbcUrl;
    private final String usuario;
    private final String password;
    private final String origen;

    public ConexionBd(String jdbcUrl, String usuario, String password, String origen) {
        this.jdbcUrl = Objects.requireNonNull(jdbcUrl, "jdbcUrl");
        this.usuario = usuario;
        this.password = password;
        this.origen = origen;
    }

    /** URL JDBC sin credenciales. */
    public String getJdbcUrl() {
        return jdbcUrl;
    }

    public String getUsuario() {
        return usuario;
    }

    public String getPassword() {
        return password;
    }

    /** Nombre de la variable de entorno de la que salió la conexión (nunca su valor). */
    public String getOrigen() {
        return origen;
    }

    @Override
    public String toString() {
        return "ConexionBd[origen=" + origen + "]";
    }
}
