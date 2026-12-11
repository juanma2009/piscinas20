package com.bolsadeideas.springboot.app.apisms.d2fa;

import com.bolsadeideas.springboot.app.models.service.UserService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import javax.servlet.FilterChain;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class TwoFactorAuthenticationFilterTest {

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void peticionAnonimaPasaSinConsultarUsuarios() throws Exception {
        TwoFactorAuthenticationFilter filtro = new TwoFactorAuthenticationFilter();
        UserService usuarios = mock(UserService.class);
        TwoFactorVerificationService verificacion = mock(TwoFactorVerificationService.class);
        ReflectionTestUtils.setField(filtro, "userRepository", usuarios);
        ReflectionTestUtils.setField(filtro, "verificationService", verificacion);
        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "k", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));

        FilterChain chain = mock(FilterChain.class);
        filtro.doFilter(new MockHttpServletRequest("GET", "/listar"), new MockHttpServletResponse(), chain);

        verify(chain).doFilter(any(), any());
        verifyNoInteractions(usuarios, verificacion);
    }
}
