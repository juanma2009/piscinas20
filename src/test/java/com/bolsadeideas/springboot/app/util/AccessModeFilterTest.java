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

    /** P-120 criterio 11: la auditoría del superadministrador no existe en la instancia company. */
    @Test
    void auditoriaDelSuperadminSoloEnSuInstancia() throws Exception {
        MockHttpServletResponse company = new MockHttpServletResponse();
        FilterChain chainCompany = mock(FilterChain.class);
        new AccessModeFilter("company").doFilter(new MockHttpServletRequest("GET", "/superadmin/auditoria"),
                company, chainCompany);
        assertEquals(404, company.getStatus());
        verifyNoInteractions(chainCompany);

        FilterChain chainSuper = mock(FilterChain.class);
        new AccessModeFilter("superadmin").doFilter(new MockHttpServletRequest("GET", "/superadmin/auditoria"),
                new MockHttpServletResponse(), chainSuper);
        verify(chainSuper).doFilter(any(), any());

        MockHttpServletResponse tallerEnSuper = new MockHttpServletResponse();
        FilterChain chainTaller = mock(FilterChain.class);
        new AccessModeFilter("superadmin").doFilter(new MockHttpServletRequest("GET", "/auditoria"),
                tallerEnSuper, chainTaller);
        assertEquals(404, tallerEnSuper.getStatus());
        verifyNoInteractions(chainTaller);
    }
}
