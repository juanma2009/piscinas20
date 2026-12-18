package com.bolsadeideas.springboot.app.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import javax.servlet.FilterChain;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class AccessModeFilterRaizTest {

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void raizSinSesionVaAlLogin() throws Exception {
        MockHttpServletResponse resp = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        new AccessModeFilter("combined").doFilter(new MockHttpServletRequest("GET", "/"), resp, chain);
        assertEquals("/login", resp.getRedirectedUrl());
        verifyNoInteractions(chain);
    }

    @Test
    void raizConSesionSigueSuCamino() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("u", "p", java.util.List.of()));
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletResponse resp = new MockHttpServletResponse();
        MockHttpServletRequest rq = new MockHttpServletRequest("GET", "/");
        new AccessModeFilter("combined").doFilter(rq, resp, chain);
        verify(chain).doFilter(rq, resp);
    }
}
