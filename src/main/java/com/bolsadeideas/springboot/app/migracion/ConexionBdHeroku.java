package com.bolsadeideas.springboot.app.migracion;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * P-166: obtiene la conexión a PostgreSQL a partir de las variables de entorno de Heroku.
 *
 * <p>Mismo orden que {@code application-prod.properties} ({@code spring.datasource.url}), para migrar
 * exactamente la base de datos que usa la aplicación:
 * <ol>
 *   <li>{@code SPRING_DATASOURCE_URL} (+ {@code SPRING_DATASOURCE_USERNAME}/{@code _PASSWORD}),</li>
 *   <li>{@code JDBC_DATABASE_URL} (+ {@code JDBC_DATABASE_USERNAME}/{@code _PASSWORD}; la crea el buildpack Java),</li>
 *   <li>{@code DATABASE_URL} ({@code postgres://usuario:clave@host:puerto/bd}, la de Heroku Postgres),
 *       que se convierte a {@code jdbc:postgresql://host:puerto/bd?sslmode=require}.</li>
 * </ol>
 *
 * <p>Las credenciales nunca se dejan dentro de la URL resultante (se quitan los parámetros
 * {@code user}/{@code password}) y ningún mensaje de error incluye el valor de las variables.
 */
public final class ConexionBdHeroku {

    static final String SPRING_DATASOURCE_URL = "SPRING_DATASOURCE_URL";
    static final String JDBC_DATABASE_URL = "JDBC_DATABASE_URL";
    static final String DATABASE_URL = "DATABASE_URL";

    private ConexionBdHeroku() {
    }

    /** Conexión según las variables de entorno (ver orden en la documentación de la clase). */
    public static ConexionBd desdeEntorno(Map<String, String> env) {
        String url = valor(env, SPRING_DATASOURCE_URL);
        if (url != null) {
            return desdeUrl(url, valor(env, "SPRING_DATASOURCE_USERNAME"),
                    valor(env, "SPRING_DATASOURCE_PASSWORD"), SPRING_DATASOURCE_URL);
        }
        url = valor(env, JDBC_DATABASE_URL);
        if (url != null) {
            return desdeUrl(url, valor(env, "JDBC_DATABASE_USERNAME"),
                    valor(env, "JDBC_DATABASE_PASSWORD"), JDBC_DATABASE_URL);
        }
        url = valor(env, DATABASE_URL);
        if (url != null) {
            return desdeUrl(url, null, null, DATABASE_URL);
        }
        throw new IllegalStateException("No hay base de datos configurada: falta " + SPRING_DATASOURCE_URL
                + ", " + JDBC_DATABASE_URL + " o " + DATABASE_URL + ".");
    }

    /**
     * Acepta una URL JDBC ({@code jdbc:...}) o una de Heroku ({@code postgres://} / {@code postgresql://}).
     * El usuario y la contraseña explícitos tienen prioridad sobre los que vengan en la URL.
     */
    static ConexionBd desdeUrl(String url, String usuario, String password, String origen) {
        String u = url.trim();
        String minus = u.toLowerCase(Locale.ROOT);
        if (minus.startsWith("postgres://") || minus.startsWith("postgresql://")) {
            return desdeUrlHeroku(u, usuario, password, origen);
        }
        if (minus.startsWith("jdbc:")) {
            return desdeUrlJdbc(u, usuario, password, origen);
        }
        throw new IllegalArgumentException(origen + " no es una URL JDBC ni postgres:// válida.");
    }

    private static ConexionBd desdeUrlJdbc(String url, String usuario, String password, String origen) {
        int q = url.indexOf('?');
        String base = q < 0 ? url : url.substring(0, q);
        String query = q < 0 ? "" : url.substring(q + 1);
        List<String> resto = new ArrayList<>();
        String usuarioUrl = null;
        String passwordUrl = null;
        for (String par : query.split("&")) {
            if (par.isEmpty()) {
                continue;
            }
            int eq = par.indexOf('=');
            String clave = (eq < 0 ? par : par.substring(0, eq)).toLowerCase(Locale.ROOT);
            String val = eq < 0 ? "" : decodificar(par.substring(eq + 1));
            if ("user".equals(clave)) {
                usuarioUrl = val;
            } else if ("password".equals(clave)) {
                passwordUrl = val;
            } else {
                resto.add(par);
            }
        }
        String limpia = resto.isEmpty() ? base : base + "?" + String.join("&", resto);
        return new ConexionBd(limpia, primero(usuario, usuarioUrl), primero(password, passwordUrl), origen);
    }

    private static ConexionBd desdeUrlHeroku(String url, String usuario, String password, String origen) {
        String sinEsquema = url.substring(url.indexOf("://") + 3);
        int arroba = sinEsquema.lastIndexOf('@');
        String usuarioUrl = null;
        String passwordUrl = null;
        if (arroba >= 0) {
            String info = sinEsquema.substring(0, arroba);
            sinEsquema = sinEsquema.substring(arroba + 1);
            int dosPuntos = info.indexOf(':');
            usuarioUrl = decodificar(dosPuntos < 0 ? info : info.substring(0, dosPuntos));
            passwordUrl = dosPuntos < 0 ? null : decodificar(info.substring(dosPuntos + 1));
        }
        int q = sinEsquema.indexOf('?');
        String query = q < 0 ? "" : sinEsquema.substring(q + 1);
        String hostYBd = q < 0 ? sinEsquema : sinEsquema.substring(0, q);
        int barra = hostYBd.indexOf('/');
        String hostPuerto = barra < 0 ? hostYBd : hostYBd.substring(0, barra);
        String bd = barra < 0 ? "" : hostYBd.substring(barra + 1);
        if (hostPuerto.isEmpty() || bd.isEmpty()) {
            throw new IllegalArgumentException(origen + " no tiene host o nombre de base de datos.");
        }
        if (hostPuerto.indexOf(':') < 0) {
            hostPuerto = hostPuerto + ":5432";
        }
        // Heroku Postgres exige SSL; se respeta un sslmode explícito (p. ej. sslmode=disable en local).
        String jdbcQuery = query.toLowerCase(Locale.ROOT).contains("sslmode=")
                ? query
                : (query.isEmpty() ? "sslmode=require" : query + "&sslmode=require");
        String jdbc = "jdbc:postgresql://" + hostPuerto + "/" + bd + "?" + jdbcQuery;
        // Pasa por el mismo filtro que una URL JDBC: quita user/password si venían en la query.
        return desdeUrlJdbc(jdbc, primero(usuario, usuarioUrl), primero(password, passwordUrl), origen);
    }

    private static String valor(Map<String, String> env, String nombre) {
        String v = env.get(nombre);
        return v == null || v.trim().isEmpty() ? null : v.trim();
    }

    private static String primero(String a, String b) {
        return a != null && !a.isEmpty() ? a : (b != null && !b.isEmpty() ? b : null);
    }

    private static String decodificar(String s) {
        return URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8);
    }
}
