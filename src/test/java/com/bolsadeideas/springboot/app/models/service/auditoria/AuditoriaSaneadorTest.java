package com.bolsadeideas.springboot.app.models.service.auditoria;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** P-120 D5/D6: IP, ruta sin query string, truncados y lista negra de campos. */
class AuditoriaSaneadorTest {

    @Test
    void ipDelUltimoValorDeXForwardedFor() {
        MockHttpServletRequest r = new MockHttpServletRequest();
        r.setRemoteAddr("10.1.2.3");
        r.addHeader("X-Forwarded-For", "6.6.6.6, 81.33.1.2");
        assertEquals("81.33.1.2", AuditoriaSaneador.ipCliente(r));
    }

    @Test
    void ipSinCabeceraEsRemoteAddr() {
        MockHttpServletRequest r = new MockHttpServletRequest();
        r.setRemoteAddr("192.0.2.4");
        assertEquals("192.0.2.4", AuditoriaSaneador.ipCliente(r));
        assertNull(AuditoriaSaneador.ipCliente(null));
    }

    @Test
    void quitaQueryStringYParametrosDeRuta() {
        assertEquals("/activar-cuenta", AuditoriaSaneador.ruta("/activar-cuenta?token=abc"));
        assertEquals("/pedidos/ver/3", AuditoriaSaneador.ruta("/pedidos/ver/3;jsessionid=ABCDEF"));
        MockHttpServletRequest r = new MockHttpServletRequest("GET", "/app/magic/login");
        r.setContextPath("/app");
        r.setQueryString("token=secreto");
        assertEquals("/magic/login", AuditoriaSaneador.ruta(r));
    }

    @Test
    void truncaYLimpiaCaracteresDeControl() {
        assertEquals(255, AuditoriaSaneador.userAgent("x".repeat(600)).length());
        assertEquals(255, AuditoriaSaneador.ruta("/" + "a".repeat(600)).length());
        assertEquals("ab", AuditoriaSaneador.limpiar("a\r\nb"));
        String largo = AuditoriaSaneador.truncarDetalle("y".repeat(5000));
        assertEquals(4000, largo.length());
        assertTrue(largo.endsWith("…(truncado)"));
    }

    @Test
    void sesionRefEsHashCortoYNoElId() {
        String ref = AuditoriaSaneador.sesionRef("ABCDEF0123456789SESSION");
        assertEquals(16, ref.length());
        assertTrue(ref.matches("[0-9a-f]{16}"));
        assertFalse("ABCDEF0123456789SESSION".toLowerCase().contains(ref));
        assertEquals(ref, AuditoriaSaneador.sesionRef("ABCDEF0123456789SESSION"));
        assertNull(AuditoriaSaneador.sesionRef(null));
    }

    @Test
    void listaNegraDeCamposOcultaElValor() {
        for (String campo : new String[]{"password", "userPassword", "Contrasena", "secret", "activationToken",
                "totpKey", "codigo2fa", "claveApi", "apiKey", "credentials"}) {
            assertTrue(AuditoriaSaneador.esCampoSensible(campo), campo);
        }
        assertFalse(AuditoriaSaneador.esCampoSensible("estado"));

        Map<String, CambioCampo> cambios = new LinkedHashMap<>();
        cambios.put("password", CambioCampo.de("$2a$10$hashviejo", "$2a$10$hashnuevo"));
        cambios.put("estado", CambioCampo.de("PENDIENTE", "TERMINADO"));
        cambios.put("telefono", CambioCampo.modificado());
        String json = AuditoriaSaneador.detalleCambios(cambios);
        assertEquals("{\"password\":{\"cambio\":\"valor oculto\"},"
                + "\"estado\":{\"antes\":\"PENDIENTE\",\"despues\":\"TERMINADO\"},"
                + "\"telefono\":{\"cambio\":\"modificado\"}}", json);
        assertFalse(json.contains("hash"));
    }

    @Test
    void descripcionDelNavegador() {
        assertEquals("Chrome · Windows", DescripcionNavegador.de(
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0 Safari/537.36"));
        assertEquals("Safari · iPhone", DescripcionNavegador.de(
                "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Version/17.0 Mobile/15E148 Safari/604.1"));
        assertEquals("Edge · Windows", DescripcionNavegador.de(
                "Mozilla/5.0 (Windows NT 10.0) AppleWebKit/537.36 Chrome/120.0 Safari/537.36 Edg/120.0"));
        assertEquals("Desconocido", DescripcionNavegador.de(null));
    }
}
