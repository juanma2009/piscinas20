package com.bolsadeideas.springboot.app.util;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.servlet.FilterChain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class AccessModeFilterTest {
    @Test
    void companyPortRejectsSuperadminRoutes() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/superadmin/empresas");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        new AccessModeFilter("company").doFilter(request, response, chain);
        assertEquals(404, response.getStatus());
        verifyNoInteractions(chain);
    }

    @Test
    void superadminPortRejectsCompanyRoutesButAllowsItsLogin() throws Exception {
        AccessModeFilter filter = new AccessModeFilter("superadmin");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(new MockHttpServletRequest("GET", "/pedidos/listarPedidos"), response, chain);
        assertEquals(404, response.getStatus());
        verifyNoInteractions(chain);

        filter.doFilter(new MockHttpServletRequest("GET", "/login"), new MockHttpServletResponse(), chain);
        verify(chain).doFilter(any(), any());
    }

    @Test
    void superadminPortAllowsVerificationRoutes() throws Exception {
        AccessModeFilter filter = new AccessModeFilter("superadmin");
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(new MockHttpServletRequest("POST", "/verify_2fa"), new MockHttpServletResponse(), chain);
        filter.doFilter(new MockHttpServletRequest("POST", "/verify_2fa/reenviar"), new MockHttpServletResponse(), chain);
        verify(chain, times(2)).doFilter(any(), any());
    }

    @Test
    void superadminPortAllowsVersion() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        new AccessModeFilter("superadmin").doFilter(new MockHttpServletRequest("GET", "/version"), new MockHttpServletResponse(), chain);
        verify(chain).doFilter(any(), any());
    }

    // P-134: la página de roles vive en /superadmin/roles; /admin/roles deja de existir
    @Test
    void rolesSoloEnLaInstanciaSuperadmin() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        new AccessModeFilter("superadmin").doFilter(new MockHttpServletRequest("GET", "/superadmin/roles"),
                new MockHttpServletResponse(), chain);
        new AccessModeFilter("superadmin").doFilter(new MockHttpServletRequest("POST", "/superadmin/roles/delete"),
                new MockHttpServletResponse(), chain);
        verify(chain, times(2)).doFilter(any(), any());

        FilterChain otra = mock(FilterChain.class);
        MockHttpServletResponse company = new MockHttpServletResponse();
        new AccessModeFilter("company").doFilter(new MockHttpServletRequest("GET", "/superadmin/roles"), company, otra);
        assertEquals(404, company.getStatus());
        // En company, /admin/roles ya no tiene controlador (404 de Spring MVC; ver RoleSecurityTest)
        MockHttpServletResponse superadmin = new MockHttpServletResponse();
        new AccessModeFilter("superadmin").doFilter(new MockHttpServletRequest("GET", "/admin/roles"), superadmin, otra);
        assertEquals(404, superadmin.getStatus());
        verifyNoInteractions(otra);
    }

    // La raíz de la instancia superadmin lleva a /superadmin (y de ahí al login si no hay sesión)
    @Test
    void superadminRaizRedirigeAlPanel() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletResponse response = new MockHttpServletResponse();
        new AccessModeFilter("superadmin").doFilter(new MockHttpServletRequest("GET", "/"), response, chain);
        assertEquals(302, response.getStatus());
        assertEquals("/superadmin", response.getRedirectedUrl());
        verifyNoInteractions(chain);
    }

    // En la instancia de los talleres la raíz con sesión no cambia: sigue su camino normal
    // (sin sesión va al login, ver AccessModeFilterRaizTest)
    @Test
    void companyRaizConSesionNoSeRedirige() throws Exception {
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.UsernamePasswordAuthenticationToken("u", "p",
                        java.util.List.of()));
        try {
            FilterChain chain = mock(FilterChain.class);
            MockHttpServletResponse response = new MockHttpServletResponse();
            new AccessModeFilter("company").doFilter(new MockHttpServletRequest("GET", "/"), response, chain);
            verify(chain).doFilter(any(), any());
            assertEquals(200, response.getStatus());
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.clearContext();
        }
    }
}
