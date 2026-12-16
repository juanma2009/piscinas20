package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-134 fase 2b (F2b.8.5): atributos {@code urlInicio} y {@code permisosSeccion} del advice, sin Spring,
 * con el {@code SecurityContextHolder}.
 */
class VistaPermisosAdviceTest {

    private final VistaPermisosAdvice advice = new VistaPermisosAdvice();

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private static void sesion(String... autoridades) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "u", "n/a", AuthorityUtils.createAuthorityList(autoridades)));
    }

    @Test
    void administradorSinSeccionesRecibeTodasYVaAClientes() {
        sesion("ROLE_ADMIN");

        assertEquals("/listar", advice.urlInicio());
        List<String> permisos = advice.permisosSeccion();
        assertEquals(SeccionApp.todasLasAutoridades(), permisos);
        assertTrue(permisos.contains("SECCION_TRABAJOS_CREAR"));
        assertTrue(permisos.contains("SECCION_CONFIGURACION_VER"));
        assertFalse(permisos.contains("SECCION_PANEL_CREAR"));
    }

    @Test
    void tallerSoloSusSeccionesYVaAPedidos() {
        sesion("ROLE_TALLER", "SECCION_TRABAJOS_VER", "SECCION_TRABAJOS_MODIFICAR");

        assertEquals("/pedidos/listarPedidos", advice.urlInicio());
        assertEquals(List.of("SECCION_TRABAJOS_MODIFICAR", "SECCION_TRABAJOS_VER"), advice.permisosSeccion());
    }

    @Test
    void tiendaVaAClientesYNoIncluyeRoles() {
        sesion("ROLE_TIENDA", "SECCION_CLIENTES_VER", "SECCION_CITAS_VER", "SECCION_CITAS_CREAR");

        assertEquals("/listar", advice.urlInicio());
        assertEquals(List.of("SECCION_CITAS_CREAR", "SECCION_CITAS_VER", "SECCION_CLIENTES_VER"),
                advice.permisosSeccion());
    }

    @Test
    void sinSeccionesVaAlPerfilConListaVacia() {
        sesion("ROLE_CONTABLE");

        assertEquals("/user/profile", advice.urlInicio());
        assertEquals(List.of(), advice.permisosSeccion());
    }

    @Test
    void superadministradorVaASuPanelSinPermisos() {
        sesion("ROLE_SUPER_ADMIN", "ROLE_ADMIN", "SECCION_CLIENTES_VER");

        assertEquals("/superadmin/dashboard", advice.urlInicio());
        assertEquals(List.of(), advice.permisosSeccion());
    }

    @Test
    void anonimoOSinSesionDaNullYListaVacia() {
        assertNull(advice.urlInicio());
        assertEquals(List.of(), advice.permisosSeccion());

        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken(
                "clave", "anonymousUser", AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS")));
        assertNull(advice.urlInicio());
        assertEquals(List.of(), advice.permisosSeccion());
    }

    @Test
    void sesionNoAutenticadaSeTrataComoAnonima() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("u", "n/a"));
        assertNull(advice.urlInicio());
        assertEquals(List.of(), advice.permisosSeccion());
    }
}
