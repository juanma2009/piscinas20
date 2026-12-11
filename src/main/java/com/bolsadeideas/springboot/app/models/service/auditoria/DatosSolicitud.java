package com.bolsadeideas.springboot.app.models.service.auditoria;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpSession;

/**
 * Datos de la petición ya saneados (P-120, spec D3): IP, user agent, ruta sin query string, método y
 * {@code sesion_ref} (hash corto, nunca el id de sesión). Inmutable; se construye en el hilo de la petición.
 */
public final class DatosSolicitud {

    private static final DatosSolicitud VACIA = new DatosSolicitud(null, null, null, null, null);

    private final String ip;
    private final String userAgent;
    private final String ruta;
    private final String metodoHttp;
    private final String sesionRef;

    private DatosSolicitud(String ip, String userAgent, String ruta, String metodoHttp, String sesionRef) {
        this.ip = ip;
        this.userAgent = userAgent;
        this.ruta = ruta;
        this.metodoHttp = metodoHttp;
        this.sesionRef = sesionRef;
    }

    public static DatosSolicitud vacia() {
        return VACIA;
    }

    /** Sin petición (p. ej. caducidad de la sesión): solo la referencia de la sesión. */
    public static DatosSolicitud soloSesion(String sessionId) {
        return new DatosSolicitud(null, null, null, null, AuditoriaSaneador.sesionRef(sessionId));
    }

    public static DatosSolicitud de(HttpServletRequest request) {
        if (request == null) {
            return VACIA;
        }
        HttpSession session = request.getSession(false);
        String sessionId = null;
        if (session != null) {
            try {
                sessionId = session.getId();
            } catch (IllegalStateException e) {
                sessionId = null;
            }
        }
        if (sessionId == null) {
            // Tras el logout la sesión ya está invalidada: se usa el id que envió el navegador (solo su hash).
            sessionId = request.getRequestedSessionId();
        }
        String metodo = request.getMethod();
        return new DatosSolicitud(
                AuditoriaSaneador.ipCliente(request),
                AuditoriaSaneador.userAgent(request.getHeader("User-Agent")),
                AuditoriaSaneador.ruta(request),
                metodo == null ? null : AuditoriaSaneador.truncar(AuditoriaSaneador.limpiar(metodo), 10),
                AuditoriaSaneador.sesionRef(sessionId));
    }

    /** Petición ligada al hilo actual o {@link #vacia()} si no hay. */
    public static DatosSolicitud actual() {
        HttpServletRequest request = peticionActual();
        return request == null ? VACIA : de(request);
    }

    static HttpServletRequest peticionActual() {
        RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes) {
            return ((ServletRequestAttributes) attrs).getRequest();
        }
        return null;
    }

    public String getIp() {
        return ip;
    }

    public String getUserAgent() {
        return userAgent;
    }

    public String getRuta() {
        return ruta;
    }

    public String getMetodoHttp() {
        return metodoHttp;
    }

    public String getSesionRef() {
        return sesionRef;
    }
}
