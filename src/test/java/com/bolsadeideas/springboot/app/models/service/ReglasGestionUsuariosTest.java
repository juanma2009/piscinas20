package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** P-134 fase 2c: reglas de gestión de usuarios para no administradores (sin Spring, permisos de rol simulados). */
class ReglasGestionUsuariosTest {

    private ReglasGestionUsuarios reglas;
    private final Role admin = rol(1L, Role.ADMIN);
    private final Role superAdmin = rol(2L, Role.SUPER_ADMIN);
    private final Role basico = rol(10L, "ROLE_BASICO");     // Trabajos·Ver
    private final Role contable = rol(11L, "ROLE_CONTABLE"); // Facturas Ver/Crear/Modificar
    private final Role vacio = rol(12L, "ROLE_VACIO");       // sin permisos

    private static Role rol(Long id, String nombre) {
        Role r = new Role();
        r.setId(id);
        r.setNombre(nombre);
        r.setEstado(true);
        return r;
    }

    private static User usuario(Role... roles) {
        User u = new User();
        for (Role r : roles) u.addRole(r);
        return u;
    }

    private static void como(String... autoridades) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u", "p", autoridades));
    }

    @BeforeEach
    void preparar() {
        IPermisoRolService permisos = mock(IPermisoRolService.class);
        when(permisos.autoridadesDe(any())).thenAnswer(i -> {
            Collection<Role> roles = i.getArgument(0);
            Set<GrantedAuthority> a = new java.util.HashSet<>();
            for (Role r : roles) {
                if (r.getId() == 10L) a.add(new SimpleGrantedAuthority("SECCION_TRABAJOS_VER"));
                if (r.getId() == 11L) {
                    a.add(new SimpleGrantedAuthority("SECCION_FACTURAS_VER"));
                    a.add(new SimpleGrantedAuthority("SECCION_FACTURAS_CREAR"));
                    a.add(new SimpleGrantedAuthority("SECCION_FACTURAS_MODIFICAR"));
                }
            }
            return a;
        });
        reglas = new ReglasGestionUsuarios(permisos);
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void administradorGestionaATodosMenosAlSuperadministrador() {
        assertTrue(reglas.puedeGestionar(usuario(admin), true));
        assertTrue(reglas.puedeGestionar(usuario(contable), true));
        assertFalse(reglas.puedeGestionar(usuario(superAdmin), true));
        assertFalse(reglas.puedeGestionar(null, true));
    }

    @Test
    void noAdministradorConModificarGestionaSoloAQuienEstaPorDebajo() {
        como("ROLE_TIENDA", "SECCION_TRABAJOS_VER", "SECCION_USUARIOS_VER", "SECCION_USUARIOS_MODIFICAR");
        assertTrue(reglas.puedeGestionar(usuario(basico), false));
        assertTrue(reglas.puedeGestionar(usuario(vacio), false));
        assertFalse(reglas.puedeGestionar(usuario(contable), false));
        assertFalse(reglas.puedeGestionar(usuario(basico, contable), false));
        assertFalse(reglas.puedeGestionar(usuario(admin), false));
        assertFalse(reglas.puedeGestionar(usuario(basico, admin), false));
        assertFalse(reglas.puedeGestionar(usuario(superAdmin), false));
        User conAdmin = usuario(admin);
        assertThrows(AccessDeniedException.class, () -> reglas.exigirGestionar(conAdmin, false));
    }

    @Test
    void sinModificarNoGestionaANadie() {
        como("ROLE_TIENDA", "SECCION_TRABAJOS_VER", "SECCION_USUARIOS_VER", "SECCION_USUARIOS_CREAR");
        assertFalse(reglas.puedeGestionar(usuario(vacio), false));
        User conBasico = usuario(basico);
        assertThrows(AccessDeniedException.class, () -> reglas.exigirGestionar(conBasico, false));
    }

    @Test
    void superadministradorNoGestionaUsuariosDeEmpresaPorEstaVia() {
        como("ROLE_SUPER_ADMIN", "SECCION_USUARIOS_MODIFICAR");
        assertFalse(reglas.puedeGestionar(usuario(vacio), false));
    }

    @Test
    void sinSesionNoGestionaANadie() {
        assertFalse(reglas.puedeGestionar(usuario(vacio), false));
    }

    @Test
    void noAdministradorSoloAsignaRolesIncluidosEnLosSuyos() {
        como("ROLE_TIENDA", "SECCION_TRABAJOS_VER", "SECCION_USUARIOS_MODIFICAR");
        reglas.comprobarRolesAsignables(List.of(basico, vacio), false);
        List<Role> conContable = List.of(basico, contable);
        RoleValidacionException e = assertThrows(RoleValidacionException.class,
                () -> reglas.comprobarRolesAsignables(conContable, false));
        assertEquals("No puedes asignar el rol CONTABLE: tiene permisos que tú no tienes.", e.getMessage());
        List<Role> soloAdmin = List.of(admin);
        List<Role> soloSuper = List.of(superAdmin);
        assertThrows(RoleValidacionException.class, () -> reglas.comprobarRolesAsignables(soloAdmin, false));
        assertThrows(RoleValidacionException.class, () -> reglas.comprobarRolesAsignables(soloSuper, false));
        assertEquals(List.of(basico, vacio),
                reglas.filtrarAsignables(List.of(admin, basico, contable, vacio), false));
    }

    @Test
    void conSoloCrearAsignaEnElAltaRolesIncluidosEnLosSuyos() {
        como("ROLE_TIENDA", "SECCION_USUARIOS_VER", "SECCION_USUARIOS_CREAR");
        reglas.comprobarRolesAsignables(List.of(vacio), false);
        List<Role> soloBasico = List.of(basico);
        assertThrows(RoleValidacionException.class, () -> reglas.comprobarRolesAsignables(soloBasico, false));
        assertEquals(List.of(vacio), reglas.filtrarAsignables(List.of(vacio, basico), false));
    }

    @Test
    void superadministradorNoAsignaPorEstaVia() {
        como("ROLE_SUPER_ADMIN");
        List<Role> soloVacio = List.of(vacio);
        assertThrows(RoleValidacionException.class, () -> reglas.comprobarRolesAsignables(soloVacio, false));
    }

    @Test
    void administradorAsignaCualquiera() {
        reglas.comprobarRolesAsignables(List.of(admin, contable), true);
        assertEquals(List.of(admin, contable), reglas.filtrarAsignables(List.of(admin, contable), true));
        assertTrue(reglas.filtrarAsignables(null, true).isEmpty());
        Set<String> n = reglas.filtrarAsignables(List.of(admin), true).stream().map(Role::getNombre).collect(Collectors.toSet());
        assertEquals(Set.of(Role.ADMIN), n);
    }
}
