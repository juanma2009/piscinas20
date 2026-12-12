package com.bolsadeideas.springboot.app.models.service.auditoria;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** P-165 (SonarCloud java:S2254): la referencia de sesión nunca sale del id que envía el navegador. */
class DatosSolicitudSesionTest {

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void conSesionActivaUsaSuId() {
        MockHttpServletRequest r = new MockHttpServletRequest("GET", "/listar");
        r.setSession(new MockHttpSession(null, "SESION-SERVIDOR"));
        assertEquals(AuditoriaSaneador.sesionRef("SESION-SERVIDOR"), DatosSolicitud.de(r).getSesionRef());
    }

    @Test
    void noUsaElIdDeSesionQueEnviaElNavegador() {
        MockHttpServletRequest r = new MockHttpServletRequest("POST", "/logout");
        r.setRequestedSessionId("ID-INVENTADO-POR-EL-CLIENTE");
        assertNull(DatosSolicitud.de(r).getSesionRef());
    }

    @Test
    void trasInvalidarLaSesionUsaElIdQueGuardoElServidor() {
        MockHttpServletRequest r = new MockHttpServletRequest("POST", "/logout");
        r.setRequestedSessionId("ID-INVENTADO-POR-EL-CLIENTE");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(r));

        DatosSolicitud.recordarSesionInvalidada("SESION-SERVIDOR");

        assertEquals(AuditoriaSaneador.sesionRef("SESION-SERVIDOR"), DatosSolicitud.actual().getSesionRef());
    }

    @Test
    void recordarSinPeticionNoFalla() {
        DatosSolicitud.recordarSesionInvalidada("SESION-SERVIDOR");
        assertNull(DatosSolicitud.vacia().getSesionRef());
    }
}
