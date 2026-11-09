package com.bolsadeideas.springboot.app.util;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.CustomUserDetails;
import com.bolsadeideas.springboot.app.models.service.VigenciaEmpresaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class TenantFilterVigenciaTest {
    @AfterEach void limpiar() { SecurityContextHolder.clearContext(); TenantContext.clear(); }

    private void autenticar() {
        CustomUserDetails user = new CustomUserDetails("admin", "clave", List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), 7L, "Taller");
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    private UserRepository usuariosActivos() {
        UserRepository repo = mock(UserRepository.class);
        User usuario = new User(); usuario.setActive(true);
        Empresa empresa = new Empresa(); empresa.setId(7L); usuario.setEmpresa(empresa);
        when(repo.findByUsername("admin")).thenReturn(usuario);
        return repo;
    }

    @Test
    void contratoVencidoBloqueaSesionExistenteYPermiteVolverTrasRenovar() throws Exception {
        autenticar();
        EmpresaRepository repo = mock(EmpresaRepository.class);
        when(repo.permiteAcceso(eq(7L), any(LocalDate.class))).thenReturn(false, true);
        TenantFilter filtro = new TenantFilter(repo, usuariosActivos());
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/listar");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filtro.doFilter(request, response, chain);
        assertEquals("/suscripcion/vencida", response.getRedirectedUrl());
        assertNull(chain.getRequest());

        MockFilterChain renovada = new MockFilterChain();
        filtro.doFilter(new MockHttpServletRequest("GET", "/listar"), new MockHttpServletResponse(), renovada);
        assertNotNull(renovada.getRequest());
    }

    @Test
    void apiVencidaDevuelve403() throws Exception {
        autenticar();
        EmpresaRepository repo = mock(EmpresaRepository.class);
        when(repo.permiteAcceso(eq(7L), any(LocalDate.class))).thenReturn(false);
        MockHttpServletResponse response = new MockHttpServletResponse();
        new TenantFilter(repo, usuariosActivos()).doFilter(
                new MockHttpServletRequest("POST", "/api/pedidos"), response, new MockFilterChain());
        assertEquals(403, response.getStatus());
    }

    @Test
    void administradorDesactivadoPierdeLaSesion() throws Exception {
        autenticar();
        UserRepository usuarios = mock(UserRepository.class);
        User usuario = new User(); usuario.setActive(false);
        when(usuarios.findByUsername("admin")).thenReturn(usuario);
        MockHttpServletResponse response = new MockHttpServletResponse();
        new TenantFilter(mock(EmpresaRepository.class), usuarios).doFilter(
                new MockHttpServletRequest("GET", "/listar"), response, new MockFilterChain());
        assertEquals("/login?disabled", response.getRedirectedUrl());
    }

    @Test
    void usuarioSinEmpresaNoPuedeAccederARegistros() throws Exception {
        autenticar();
        UserRepository usuarios = mock(UserRepository.class);
        User usuario = new User(); usuario.setActive(true);
        when(usuarios.findByUsername("admin")).thenReturn(usuario);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        new TenantFilter(mock(EmpresaRepository.class), usuarios).doFilter(
                new MockHttpServletRequest("GET", "/proveedor/listarProveedor"), response, chain);
        assertEquals(403, response.getStatus());
        assertNull(chain.getRequest());
    }
}
