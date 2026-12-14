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
}
