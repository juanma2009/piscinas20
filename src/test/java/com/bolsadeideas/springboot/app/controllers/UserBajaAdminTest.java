package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.UserService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** P-134 fase 2a (criterio 11, respuesta 3): solo un Administrador da de baja a otro Administrador. */
class UserBajaAdminTest {

    private UserRepository usuarios;
    private UserService servicio;
    private UserController controller;

    @BeforeEach
    void preparar() {
        TenantContext.setCurrentTenant(1L);
        usuarios = mock(UserRepository.class);
        servicio = mock(UserService.class);
        controller = new UserController();
        ReflectionTestUtils.setField(controller, "userRepository", usuarios);
        ReflectionTestUtils.setField(controller, "userService", servicio);
        when(usuarios.findByIdAndEmpresaId(5L, 1L)).thenReturn(Optional.of(usuario(Role.ADMIN)));
        when(usuarios.findByIdAndEmpresaId(6L, 1L)).thenReturn(Optional.of(usuario(Role.TIENDA)));
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    private static User usuario(String rol) {
        Role r = new Role();
        r.setNombre(rol);
        User u = new User();
        u.addRole(r);
        return u;
    }

    private static void como(String... autoridades) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p", autoridades));
    }

    @Test
    void noAdministradorConUsuariosNoDaDeBajaAUnAdministrador() {
        como("ROLE_GERENTE", "SECCION_USUARIOS_VER", "SECCION_USUARIOS_CREAR", "SECCION_USUARIOS_MODIFICAR");
        assertThrows(AccessDeniedException.class, () -> controller.deactivateUser(5L));
        verifyNoInteractions(servicio);
    }

    @Test
    void noAdministradorConUsuariosDaDeBajaAOtroUsuario() {
        como("ROLE_GERENTE", "SECCION_USUARIOS_VER", "SECCION_USUARIOS_MODIFICAR");
        assertEquals("redirect:/users", controller.deactivateUser(6L));
        verify(servicio).deactivateUser(6L);
    }

    @Test
    void administradorDaDeBajaAOtroAdministrador() {
        como("ROLE_ADMIN");
        assertEquals("redirect:/users", controller.deactivateUser(5L));
        verify(servicio).deactivateUser(5L);
    }
}
