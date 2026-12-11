package com.bolsadeideas.springboot.app.models.service.auditoria;

import com.bolsadeideas.springboot.app.models.entity.TipoEventoAuditoria;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.session.HttpSessionDestroyedEvent;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import javax.servlet.http.HttpSession;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** P-120 criterio 6: caducidad de sesión autenticada → SESION_CADUCADA; logout o sin usuario → nada. */
class AuditoriaSesionCaducadaTest {

    private final AuditoriaService auditoria = mock(AuditoriaService.class);
    private final AuditoriaAccesosListener listener = new AuditoriaAccesosListener(auditoria);

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    private static HttpSession sesion(long ultimoAcceso, int maxInactivo, boolean autenticada) {
        HttpSession s = mock(HttpSession.class);
        when(s.getId()).thenReturn("ID-SESION-PRUEBA");
        when(s.getLastAccessedTime()).thenReturn(ultimoAcceso);
        when(s.getMaxInactiveInterval()).thenReturn(maxInactivo);
        when(s.getAttributeNames()).thenAnswer(inv -> Collections.enumeration(autenticada
                ? List.of(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY) : List.<String>of()));
        if (autenticada) {
            SecurityContextImpl ctx = new SecurityContextImpl(new UsernamePasswordAuthenticationToken(
                    "ana", null, AuthorityUtils.createAuthorityList("ROLE_ADMIN")));
            when(s.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY)).thenReturn(ctx);
        }
        return s;
    }

    @Test
    void sesionCaducadaConUsuarioRegistraSesionCaducada() {
        long hace31min = System.currentTimeMillis() - 31 * 60_000L;
        listener.alDestruirSesion(new HttpSessionDestroyedEvent(sesion(hace31min, 1800, true)));
        verify(auditoria).registrarAcceso(eq(TipoEventoAuditoria.SESION_CADUCADA), any(DatosSolicitud.class),
                argThat((org.springframework.security.core.Authentication a) -> "ana".equals(a.getName())), isNull());
    }

    @Test
    void sesionInvalidadaDentroDeSuPlazoNoRegistraNada() {
        listener.alDestruirSesion(new HttpSessionDestroyedEvent(sesion(System.currentTimeMillis(), 1800, true)));
        verifyNoInteractions(auditoria);
    }

    @Test
    void sesionSinUsuarioNoRegistraNada() {
        long hace31min = System.currentTimeMillis() - 31 * 60_000L;
        listener.alDestruirSesion(new HttpSessionDestroyedEvent(sesion(hace31min, 1800, false)));
        verifyNoInteractions(auditoria);
    }

    @Test
    void sesionYaInvalidadaDependeDeSiHayPeticion() {
        HttpSession invalida = mock(HttpSession.class);
        when(invalida.getLastAccessedTime()).thenThrow(new IllegalStateException("invalidada"));
        assertTrue(AuditoriaAccesosListener.esCaducidad(invalida, false, System.currentTimeMillis()));
        assertFalse(AuditoriaAccesosListener.esCaducidad(invalida, true, System.currentTimeMillis()));

        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        HttpSession s = sesion(0L, 1800, true);
        when(s.getLastAccessedTime()).thenThrow(new IllegalStateException("invalidada"));
        listener.alDestruirSesion(new HttpSessionDestroyedEvent(s));
        verifyNoInteractions(auditoria);
    }

    @Test
    void elListenerNoPropagaErrores() {
        doThrow(new IllegalStateException("fallo")).when(auditoria)
                .registrarAcceso(any(), any(), any(org.springframework.security.core.Authentication.class), any());
        long hace31min = System.currentTimeMillis() - 31 * 60_000L;
        listener.alDestruirSesion(new HttpSessionDestroyedEvent(sesion(hace31min, 1800, true)));
    }

    @Test
    void sesionDeMockDeSpringTambienSirve() {
        MockHttpSession s = new MockHttpSession();
        assertFalse(AuditoriaAccesosListener.esCaducidad(s, true, System.currentTimeMillis()));
    }
}
