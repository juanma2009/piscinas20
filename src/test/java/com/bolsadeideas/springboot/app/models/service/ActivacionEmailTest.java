package com.bolsadeideas.springboot.app.models.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

class ActivacionEmailTest {

    @AfterEach
    void limpiar() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void conBaseConfiguradaLaUsa() {
        assertEquals("https://app.test/activar-cuenta?token=t", ActivacionEmail.enlace("https://app.test/", "t"));
    }

    @Test
    void sinBaseUsaElDominioDeLaPeticion() {
        MockHttpServletRequest rq = new MockHttpServletRequest();
        rq.setScheme("https");
        rq.setServerName("taller.example.test");
        rq.setServerPort(443);
        rq.addHeader("Host", "taller.example.test");
        rq.addHeader("X-Forwarded-Proto", "https");
        rq.setScheme("http");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(rq));
        assertEquals("https://taller.example.test/activar-cuenta?token=t", ActivacionEmail.enlace("", "t"));
    }

    @Test
    void sinBaseNiPeticionUsaLocalhost() {
        assertEquals("http://localhost:8080/activar-cuenta?token=t", ActivacionEmail.enlace(null, "t"));
    }
}
