package com.bolsadeideas.springboot.app.models.service.auditoria;

import com.bolsadeideas.springboot.app.models.entity.AuditoriaEvento;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import javax.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Saneado de los datos que llegan al log de auditoría (P-120, spec D5 y D6). Nunca deja pasar
 * contraseñas, códigos, tokens, id de sesión (solo su hash corto), query string ni caracteres de control.
 */
public final class AuditoriaSaneador {

    /** Campos cuyo valor nunca se guarda (comparación sin mayúsculas y por "contiene"). */
    public static final List<String> CAMPOS_SENSIBLES = List.of(
            "password", "contrasena", "secret", "token", "totp", "codigo2fa", "clave", "apikey", "credential");

    public static final String VALOR_OCULTO = "valor oculto";
    public static final String VALOR_MODIFICADO = "modificado";
    static final String MARCA_TRUNCADO = "…(truncado)";

    private static final ObjectMapper JSON = new ObjectMapper();

    private AuditoriaSaneador() {
    }

    /** IP del cliente: último valor de {@code X-Forwarded-For} (el que pone el router) o {@code getRemoteAddr()}. */
    public static String ipCliente(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String xff = request.getHeader("X-Forwarded-For");
        String ip = null;
        if (xff != null && !xff.isBlank()) {
            String[] partes = xff.split(",");
            for (int i = partes.length - 1; i >= 0 && (ip == null || ip.isEmpty()); i--) {
                ip = partes[i].trim();
            }
        }
        if (ip == null || ip.isEmpty()) {
            ip = request.getRemoteAddr();
        }
        return truncar(limpiar(ip), AuditoriaEvento.LARGO_IP);
    }

    /** Ruta sin query string, sin parámetros de ruta ({@code ;jsessionid=...}) y truncada. */
    public static String ruta(String ruta) {
        if (ruta == null) {
            return null;
        }
        String r = ruta;
        int corte = indiceMinimo(r, '?', ';', '#');
        if (corte >= 0) {
            r = r.substring(0, corte);
        }
        return truncar(limpiar(r), AuditoriaEvento.LARGO_RUTA);
    }

    /** Ruta de la petición relativa al context path, saneada. */
    public static String ruta(HttpServletRequest request) {
        if (request == null || request.getRequestURI() == null) {
            return null;
        }
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        if (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) {
            uri = uri.substring(ctx.length());
        }
        return ruta(uri);
    }

    public static String userAgent(String ua) {
        return truncar(limpiar(ua), AuditoriaEvento.LARGO_USER_AGENT);
    }

    /** Primeros 16 hex del SHA-256 del id de sesión: agrupa eventos sin guardar el id. */
    public static String sesionRef(String sessionId) {
        if (sessionId == null || sessionId.isEmpty()) {
            return null;
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(sessionId.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < AuditoriaEvento.LARGO_SESION_REF / 2; i++) {
                sb.append(String.format("%02x", hash[i]));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    /** {@code true} si el nombre del campo es de la lista negra. */
    public static boolean esCampoSensible(String campo) {
        if (campo == null) {
            return false;
        }
        String c = campo.toLowerCase(Locale.ROOT);
        return CAMPOS_SENSIBLES.stream().anyMatch(c::contains);
    }

    /** Elimina caracteres de control (saltos de línea, tabuladores, etc.). */
    public static String limpiar(String texto) {
        if (texto == null) {
            return null;
        }
        return texto.replaceAll("\\p{Cntrl}", "");
    }

    /** Recorta a {@code max} caracteres (nulo si es nulo). */
    public static String truncar(String texto, int max) {
        if (texto == null || texto.length() <= max) {
            return texto;
        }
        return texto.substring(0, max);
    }

    /** Texto corto limpio y truncado (username, referencias...). */
    public static String texto(String texto, int max) {
        String t = limpiar(texto);
        if (t != null) {
            t = t.trim();
            if (t.isEmpty()) {
                return null;
            }
        }
        return truncar(t, max);
    }

    /** Recorta el detalle a 4000 caracteres con la marca "…(truncado)". */
    public static String truncarDetalle(String detalle) {
        if (detalle == null || detalle.length() <= AuditoriaEvento.LARGO_DETALLE) {
            return detalle;
        }
        return detalle.substring(0, AuditoriaEvento.LARGO_DETALLE - MARCA_TRUNCADO.length()) + MARCA_TRUNCADO;
    }

    /**
     * JSON de cambios {@code {"campo":{"antes":"…","despues":"…"}}}. Los campos de la lista negra o marcados
     * como ocultos quedan {@code {"cambio":"valor oculto"}}; los marcados como "solo modificado",
     * {@code {"cambio":"modificado"}}.
     */
    public static String detalleCambios(Map<String, CambioCampo> cambios) {
        if (cambios == null || cambios.isEmpty()) {
            return null;
        }
        ObjectNode raiz = JSON.createObjectNode();
        cambios.forEach((campo, cambio) -> {
            if (campo == null) {
                return;
            }
            String nombre = limpiar(campo);
            ObjectNode nodo = raiz.putObject(nombre);
            if (esCampoSensible(nombre) || cambio == null || cambio.isOculto()) {
                nodo.put("cambio", VALOR_OCULTO);
            } else if (cambio.isSoloModificado()) {
                nodo.put("cambio", VALOR_MODIFICADO);
            } else {
                nodo.put("antes", limpiar(cambio.getAntes()));
                nodo.put("despues", limpiar(cambio.getDespues()));
            }
        });
        return serializar(raiz);
    }

    /** JSON plano {@code {"clave":"valor"}} (datos de envío, p. ej. canal y plantilla). Oculta claves sensibles. */
    public static String detalleDatos(Map<String, String> datos) {
        if (datos == null || datos.isEmpty()) {
            return null;
        }
        ObjectNode raiz = JSON.createObjectNode();
        datos.forEach((k, v) -> {
            if (k != null) {
                raiz.put(limpiar(k), esCampoSensible(k) ? VALOR_OCULTO : limpiar(v));
            }
        });
        return serializar(raiz);
    }

    private static String serializar(ObjectNode raiz) {
        try {
            return truncarDetalle(JSON.writeValueAsString(raiz));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("No se pudo serializar el detalle de auditoría", e);
        }
    }

    private static int indiceMinimo(String s, char... caracteres) {
        int min = -1;
        for (char c : caracteres) {
            int i = s.indexOf(c);
            if (i >= 0 && (min < 0 || i < min)) {
                min = i;
            }
        }
        return min;
    }
}
