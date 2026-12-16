package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.PermisoRolRepository;
import com.bolsadeideas.springboot.app.models.entity.PermisoRol;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

/** P-134 fase 2a (F2.9.1): autoridades SECCION_* que dan los roles al iniciar sesión. */
class PermisoRolServiceTest {

    private PermisoRolRepository repo;
    private PermisoRolService servicio;

    @BeforeEach
    void preparar() {
        repo = mock(PermisoRolRepository.class);
        servicio = new PermisoRolService(repo);
    }

    private static Role rol(Long id, String nombre, boolean activo) {
        Role r = new Role();
        r.setId(id);
        r.setNombre(nombre);
        r.setEstado(activo);
        return r;
    }

    private static PermisoRol fila(Role role, SeccionApp s, boolean ver, boolean crear, boolean modificar) {
        return new PermisoRol(role, s, ver, crear, modificar);
    }

    private static Set<String> nombres(Collection<GrantedAuthority> autoridades) {
        return autoridades.stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
    }

    @Test
    void unionDeLosPermisosDeDosRoles() {
        Role tienda = rol(3L, Role.TIENDA, true);
        Role contable = rol(9L, "ROLE_CONTABLE", true);
        when(repo.findByRole_IdIn(anyCollection())).thenReturn(List.of(
                fila(tienda, SeccionApp.CLIENTES, true, true, true),
                fila(contable, SeccionApp.FACTURAS, true, false, false),
                fila(contable, SeccionApp.CLIENTES, true, false, false)));

        Set<String> r = nombres(servicio.autoridadesDe(List.of(tienda, contable)));

        assertEquals(Set.of("SECCION_CLIENTES_VER", "SECCION_CLIENTES_CREAR", "SECCION_CLIENTES_MODIFICAR",
                "SECCION_FACTURAS_VER"), r);
        verify(repo).findByRole_IdIn(argThat(ids -> ids.containsAll(List.of(3L, 9L)) && ids.size() == 2));
    }

    @Test
    void unRolInactivoNoAporta() {
        Role tienda = rol(3L, Role.TIENDA, false);
        Role taller = rol(4L, Role.TALLER, true);
        when(repo.findByRole_IdIn(anyCollection())).thenReturn(List.of(
                fila(taller, SeccionApp.TRABAJOS, true, false, true)));

        Set<String> r = nombres(servicio.autoridadesDe(List.of(tienda, taller)));

        assertEquals(Set.of("SECCION_TRABAJOS_VER", "SECCION_TRABAJOS_MODIFICAR"), r);
        verify(repo).findByRole_IdIn(List.of(4L));
    }

    @Test
    void soloRolesInactivosNoConsultan() {
        assertTrue(servicio.autoridadesDe(List.of(rol(3L, Role.TIENDA, false))).isEmpty());
        assertTrue(servicio.autoridadesDe(List.of()).isEmpty());
        assertTrue(servicio.autoridadesDe(null).isEmpty());
        verify(repo, never()).findByRole_IdIn(any());
    }

    @Test
    void administradorRecibeTodasSinConsultarLaTabla() {
        Set<String> r = nombres(servicio.autoridadesDe(List.of(rol(1L, Role.ADMIN, true))));

        for (SeccionApp s : SeccionApp.values()) {
            assertTrue(r.contains(s.authorityVer()), s.name());
            if (s.getCasillas() != SeccionApp.Casillas.SOLO_VER) {
                assertTrue(r.contains(s.authorityCrear()), s.name());
                assertTrue(r.contains(s.authorityModificar()), s.name());
            }
        }
        assertFalse(r.contains("SECCION_PANEL_CREAR"));
        assertFalse(r.contains("SECCION_PANEL_MODIFICAR"));
        assertEquals(SeccionApp.values().length * 3 - 2, r.size());
        verifyNoInteractions(repo);
    }

    @Test
    void administradorDesactivadoNoRecibeNada() {
        // ROLE_ADMIN no se puede desactivar desde la pantalla, pero si lo estuviera no daría nada.
        assertTrue(servicio.autoridadesDe(List.of(rol(1L, Role.ADMIN, false))).isEmpty());
    }

    @Test
    void normalizaLasCasillas() {
        Role r1 = rol(5L, "ROLE_A", true);
        when(repo.findByRole_IdIn(anyCollection())).thenReturn(List.of(
                // modificar sin ver ⇒ ver
                fila(r1, SeccionApp.TRABAJOS, false, false, true),
                // VER_Y_EDITAR: crear ⇒ modificar (y ver)
                fila(r1, SeccionApp.PRESUPUESTOS, false, true, false),
                // SOLO_VER: crear/modificar se ignoran
                fila(r1, SeccionApp.PANEL, false, true, true),
                // ninguna casilla marcada: nada
                fila(r1, SeccionApp.CITAS, false, false, false)));

        Set<String> r = nombres(servicio.autoridadesDe(List.of(r1)));

        assertEquals(Set.of("SECCION_TRABAJOS_VER", "SECCION_TRABAJOS_MODIFICAR",
                "SECCION_PRESUPUESTOS_VER", "SECCION_PRESUPUESTOS_CREAR", "SECCION_PRESUPUESTOS_MODIFICAR",
                "SECCION_PANEL_VER"), r);
    }

    @Test
    void normalizarDirecto() {
        assertArrayEquals(new boolean[]{true, true, false},
                PermisoRolService.normalizar(SeccionApp.TRABAJOS, false, true, false));
        assertArrayEquals(new boolean[]{true, true, true},
                PermisoRolService.normalizar(SeccionApp.FACTURAS, false, false, true));
        assertArrayEquals(new boolean[]{true, false, false},
                PermisoRolService.normalizar(SeccionApp.PANEL, true, true, true));
        assertArrayEquals(new boolean[]{false, false, false},
                PermisoRolService.normalizar(SeccionApp.CLIENTES, false, false, false));
    }

    @Test
    void superadministradorSinSecciones() {
        Set<GrantedAuthority> r = servicio.autoridadesDe(List.of(rol(7L, Role.SUPER_ADMIN, true)));
        assertTrue(r.isEmpty());
        // Aunque tuviera también ROLE_ADMIN: el superadministrador no trabaja en ningún taller.
        assertTrue(servicio.autoridadesDe(List.of(rol(7L, Role.SUPER_ADMIN, true), rol(1L, Role.ADMIN, true))).isEmpty());
        verifyNoInteractions(repo);
    }

    @Test
    void seccionDesconocidaSeIgnoraSinRomper() {
        Role r1 = rol(5L, "ROLE_A", true);
        PermisoRol rara = fila(r1, null, true, true, true);
        when(repo.findByRole_IdIn(anyCollection())).thenReturn(Arrays.asList(
                rara, fila(r1, SeccionApp.CITAS, true, false, false)));

        Set<String> r = nombres(servicio.autoridadesDe(List.of(r1)));

        assertEquals(Set.of("SECCION_CITAS_VER"), r);
    }

    @Test
    void usuarioAntiguoReproduceSusPermisosSembrados() {
        Role user = rol(2L, Role.USER, true);
        when(repo.findByRole_IdIn(anyCollection())).thenReturn(Arrays.asList(
                fila(user, SeccionApp.PANEL, true, false, false),
                fila(user, SeccionApp.CLIENTES, true, true, true),
                fila(user, SeccionApp.TRABAJOS, true, true, true),
                fila(user, SeccionApp.PRESUPUESTOS, true, true, true),
                fila(user, SeccionApp.FACTURAS, true, true, true)));

        Set<String> r = nombres(servicio.autoridadesDe(List.of(user)));

        assertEquals(13, r.size());
        assertTrue(r.contains("SECCION_PANEL_VER"));
        assertFalse(r.stream().anyMatch(a -> a.startsWith("SECCION_CITAS") || a.startsWith("SECCION_INVENTARIO")
                || a.startsWith("SECCION_USUARIOS") || a.startsWith("SECCION_CONFIGURACION")));
    }
}
