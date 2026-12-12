package com.bolsadeideas.springboot.app.models.service.auditoria;

import com.bolsadeideas.springboot.app.models.entity.TipoEventoAuditoria;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationFailureBadCredentialsEvent;
import org.springframework.security.authentication.event.AuthenticationFailureCredentialsExpiredEvent;
import org.springframework.security.authentication.event.AuthenticationFailureDisabledEvent;
import org.springframework.security.authentication.event.AuthenticationFailureExpiredEvent;
import org.springframework.security.authentication.event.AuthenticationFailureLockedEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.authentication.event.LogoutSuccessEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.session.HttpSessionDestroyedEvent;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpSession;
import java.util.List;

/**
 * Accesos a partir de los eventos de Spring Security (P-120, spec D2), sin tocar {@code SecurityConfig}.
 * Nunca lee {@code getCredentials()}. Los errores no se propagan: el login y el logout siguen igual.
 */
@Component
public class AuditoriaAccesosListener {

    private static final Logger log = LoggerFactory.getLogger(AuditoriaAccesosListener.class);

    private final AuditoriaService auditoria;

    public AuditoriaAccesosListener(AuditoriaService auditoria) {
        this.auditoria = auditoria;
    }

    /** Login correcto. No se escucha {@code InteractiveAuthenticationSuccessEvent} (sería un duplicado). */
    @EventListener
    public void alAutenticar(AuthenticationSuccessEvent event) {
        try {
            auditoria.registrarAcceso(TipoEventoAuditoria.LOGIN_OK, DatosSolicitud.actual(),
                    event.getAuthentication(), null);
        } catch (RuntimeException e) {
            log.error("Auditoría: no se pudo registrar el evento {} de la empresa {}", TipoEventoAuditoria.LOGIN_OK, null, e);
        }
    }

    /** Login fallido: solo el nombre tecleado (se guarda únicamente si el usuario existe). */
    @EventListener
    public void alFallar(AbstractAuthenticationFailureEvent event) {
        try {
            Authentication intento = event.getAuthentication();
            String usuario = intento == null ? null : intento.getName();
            auditoria.registrarAcceso(TipoEventoAuditoria.LOGIN_FALLIDO, DatosSolicitud.actual(), usuario,
                    motivo(event).name());
        } catch (RuntimeException e) {
            log.error("Auditoría: no se pudo registrar el evento {} de la empresa {}", TipoEventoAuditoria.LOGIN_FALLIDO, null, e);
        }
    }

    @EventListener
    public void alSalir(LogoutSuccessEvent event) {
        try {
            auditoria.registrarAcceso(TipoEventoAuditoria.LOGOUT, DatosSolicitud.actual(),
                    event.getAuthentication(), null);
        } catch (RuntimeException e) {
            log.error("Auditoría: no se pudo registrar el evento {} de la empresa {}", TipoEventoAuditoria.LOGOUT, null, e);
        }
    }

    /**
     * Fin de sesión. Llega al invalidar (logout) y al caducar: solo se registra la caducidad de una sesión
     * con usuario autenticado (regla de la spec D2).
     */
    @EventListener
    public void alDestruirSesion(HttpSessionDestroyedEvent event) {
        try {
            HttpSession session = event.getSession();
            if (session != null) {
                recordarSesion(session);
            }
            if (session == null || !esCaducidad(session, DatosSolicitud.peticionActual() != null,
                    System.currentTimeMillis())) {
                return;
            }
            Authentication auth = autenticado(event.getSecurityContexts());
            if (auth == null) {
                return;
            }
            auditoria.registrarAcceso(TipoEventoAuditoria.SESION_CADUCADA, DatosSolicitud.soloSesion(session.getId()),
                    auth, null);
        } catch (RuntimeException e) {
            log.error("Auditoría: no se pudo registrar el evento {} de la empresa {}", TipoEventoAuditoria.SESION_CADUCADA, null, e);
        }
    }

    /** Para el sesion_ref del evento LOGOUT que llega después en la misma petición (P-165, java:S2254). */
    private static void recordarSesion(HttpSession session) {
        try {
            DatosSolicitud.recordarSesionInvalidada(session.getId());
        } catch (IllegalStateException e) {
            log.debug("Auditoría: sesión sin id al destruirse ({})", e.getMessage());
        }
    }

    static boolean esCaducidad(HttpSession session, boolean hayPeticion, long ahora) {
        long ultimoAcceso;
        int maxInactivo;
        try {
            ultimoAcceso = session.getLastAccessedTime();
            maxInactivo = session.getMaxInactiveInterval();
        } catch (IllegalStateException e) {
            // Sesión ya invalidada: si hay petición es un logout (ya registrado); si no, caducidad.
            return !hayPeticion;
        }
        if (maxInactivo <= 0) {
            return !hayPeticion;
        }
        return ahora - ultimoAcceso >= maxInactivo * 1000L - 1000L;
    }

    private static Authentication autenticado(List<SecurityContext> contextos) {
        if (contextos == null) {
            return null;
        }
        for (SecurityContext c : contextos) {
            Authentication a = c == null ? null : c.getAuthentication();
            if (a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken)) {
                return a;
            }
        }
        return null;
    }

    static MotivoAuditoria motivo(AbstractAuthenticationFailureEvent event) {
        if (event instanceof AuthenticationFailureBadCredentialsEvent) {
            return MotivoAuditoria.CREDENCIALES;
        }
        if (event instanceof AuthenticationFailureDisabledEvent) {
            return MotivoAuditoria.USUARIO_DESACTIVADO;
        }
        if (event instanceof AuthenticationFailureLockedEvent) {
            return MotivoAuditoria.CUENTA_BLOQUEADA;
        }
        if (event instanceof AuthenticationFailureExpiredEvent
                || event instanceof AuthenticationFailureCredentialsExpiredEvent) {
            return MotivoAuditoria.CUENTA_CADUCADA;
        }
        return MotivoAuditoria.OTRO;
    }
}
