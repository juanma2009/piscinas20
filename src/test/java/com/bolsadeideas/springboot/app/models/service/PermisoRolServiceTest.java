package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.PermisoRolRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.dto.FilaPermiso;
import com.bolsadeideas.springboot.app.models.entity.PermisoRol;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.core.GrantedAuthority;

import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

/**
 * P-134 fase 2a (F2.9.1): autoridades SECCION_* que dan los roles al iniciar sesión.
 * Fase 2b (F2b.8.1): permisosDe, guardar y seccionesConVer.
 */
class PermisoRolServiceTest {

    private PermisoRolRepository repo;
    private RoleRepository roles;
    private PermisoRolService servicio;

    @BeforeEach
    void preparar() {
        repo = mock(PermisoRolRepository.class);
        roles = mock(RoleRepository.class);
        servicio = new PermisoRolService(repo, roles);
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

    // ------------------------------------------------------------------ fase 2b

    @Test
    void todasLasAutoridadesSonLasDelAdministrador() {
        List<String> todas = SeccionApp.todasLasAutoridades();
        assertEquals(SeccionApp.values().length * 3 - 2, todas.size());
        assertEquals("SECCION_PANEL_VER", todas.get(0));
        assertEquals(Set.copyOf(todas), nombres(servicio.autoridadesDe(List.of(rol(1L, Role.ADMIN, true)))));
        assertThrows(UnsupportedOperationException.class, () -> todas.add("X"));
    }

    @Test
    void permisosDeDaNueveFilasEnOrdenConLasFaltantesAFalse() {
        Role taller = rol(4L, Role.TALLER, true);
        when(roles.findById(4L)).thenReturn(Optional.of(taller));
        when(repo.findByRole_Id(4L)).thenReturn(Arrays.asList(
                fila(taller, SeccionApp.TRABAJOS, true, false, true),
                fila(taller, null, true, true, true), // sección desconocida: se ignora
                fila(taller, SeccionApp.PRESUPUESTOS, false, true, false))); // se normaliza

        List<FilaPermiso> filas = servicio.permisosDe(4L);

        assertEquals(SeccionApp.values().length, filas.size());
        for (int i = 0; i < filas.size(); i++) {
            assertEquals(SeccionApp.values()[i], filas.get(i).getSeccion());
        }
        assertEquals(new FilaPermiso(SeccionApp.TRABAJOS, true, false, true), filas.get(SeccionApp.TRABAJOS.ordinal()));
        assertEquals(new FilaPermiso(SeccionApp.PRESUPUESTOS, true, true, true),
                filas.get(SeccionApp.PRESUPUESTOS.ordinal()));
        assertEquals(new FilaPermiso(SeccionApp.CLIENTES, false, false, false), filas.get(SeccionApp.CLIENTES.ordinal()));
        assertEquals("TRABAJOS", filas.get(SeccionApp.TRABAJOS.ordinal()).getCodigo());
    }

    @Test
    void permisosDeAdministradorTodoMarcadoSinConsultar() {
        when(roles.findById(1L)).thenReturn(Optional.of(rol(1L, Role.ADMIN, true)));

        List<FilaPermiso> filas = servicio.permisosDe(1L);

        assertTrue(filas.stream().allMatch(FilaPermiso::isVer));
        assertEquals(new FilaPermiso(SeccionApp.PANEL, true, false, false), filas.get(0));
        assertTrue(filas.stream().filter(f -> f.getSeccion() != SeccionApp.PANEL)
                .allMatch(f -> f.isCrear() && f.isModificar()));
        verifyNoInteractions(repo);
    }

    @Test
    void permisosDeRolInexistenteLanzaError() {
        when(roles.findById(99L)).thenReturn(Optional.empty());
        RoleValidacionException e = assertThrows(RoleValidacionException.class, () -> servicio.permisosDe(99L));
        assertEquals("El rol no existe.", e.getMessage());
        assertThrows(RoleValidacionException.class, () -> servicio.permisosDe(null));
        verifyNoInteractions(repo);
    }

    @SuppressWarnings("unchecked")
    private List<PermisoRol> guardadas() {
        ArgumentCaptor<List<PermisoRol>> captor = ArgumentCaptor.forClass(List.class);
        verify(repo).saveAll(captor.capture());
        return captor.getValue();
    }

    private static PermisoRol de(List<PermisoRol> filas, SeccionApp s) {
        return filas.stream().filter(p -> p.getSeccion() == s).findFirst().orElseThrow(AssertionError::new);
    }

    private static String casillas(PermisoRol p) {
        return p.isVer() + ":" + p.isCrear() + ":" + p.isModificar();
    }

    @Test
    void guardarNormalizaCreaLasFaltantesActualizaLasExistentesYNuncaBorra() {
        Role taller = rol(4L, Role.TALLER, true);
        PermisoRol trabajos = fila(taller, SeccionApp.TRABAJOS, true, false, true);
        trabajos.setId(50L);
        when(roles.findById(4L)).thenReturn(Optional.of(taller));
        when(repo.findByRole_Id(4L)).thenReturn(List.of(trabajos));
        Map<SeccionApp, boolean[]> enviadas = new EnumMap<>(SeccionApp.class);
        enviadas.put(SeccionApp.CLIENTES, new boolean[]{false, false, true});   // modificar sin ver ⇒ ver, crear
        enviadas.put(SeccionApp.TRABAJOS, new boolean[]{false, true, false});   // crear ⇒ ver, sin modificar
        enviadas.put(SeccionApp.PANEL, new boolean[]{false, true, true});       // Panel: solo ver

        servicio.guardar(4L, enviadas);

        List<PermisoRol> filas = guardadas();
        assertEquals(SeccionApp.values().length, filas.size());
        assertEquals("true:true:true", casillas(de(filas, SeccionApp.CLIENTES)));
        assertEquals("true:true:false", casillas(de(filas, SeccionApp.TRABAJOS)));
        assertEquals("true:false:false", casillas(de(filas, SeccionApp.PANEL)));
        assertEquals("false:false:false", casillas(de(filas, SeccionApp.CITAS)));
        // La existente se actualiza (misma instancia, mismo id); las demás se crean para este rol.
        assertSame(trabajos, de(filas, SeccionApp.TRABAJOS));
        assertEquals(50L, de(filas, SeccionApp.TRABAJOS).getId());
        assertTrue(filas.stream().allMatch(p -> p.getRole() == taller));
        verify(repo, never()).delete(any());
        verify(repo, never()).deleteAll(any());
        verify(repo, never()).deleteAll();
        verify(repo, never()).deleteById(any());
        verify(repo, never()).deleteByRole_Id(any());
        verify(repo, never()).deleteAllInBatch();
    }

    @Test
    void guardarTodoDesmarcadoDejaUnaFilaPorSeccionAFalse() {
        Role taller = rol(4L, Role.TALLER, false); // un rol desactivado también se edita
        when(roles.findById(4L)).thenReturn(Optional.of(taller));
        when(repo.findByRole_Id(4L)).thenReturn(List.of(fila(taller, SeccionApp.TRABAJOS, true, false, true)));

        servicio.guardar(4L, Map.of());

        List<PermisoRol> filas = guardadas();
        assertEquals(SeccionApp.values().length, filas.size());
        assertTrue(filas.stream().noneMatch(p -> p.isVer() || p.isCrear() || p.isModificar()));
    }

    @Test
    void guardarRechazaAdministradorSuperadministradorEInexistente() {
        when(roles.findById(1L)).thenReturn(Optional.of(rol(1L, Role.ADMIN, true)));
        when(roles.findById(7L)).thenReturn(Optional.of(rol(7L, Role.SUPER_ADMIN, true)));
        when(roles.findById(99L)).thenReturn(Optional.empty());
        Map<SeccionApp, boolean[]> todo = Map.of(SeccionApp.CLIENTES, new boolean[]{true, true, true});

        assertEquals("El Administrador tiene siempre todos los permisos.",
                assertThrows(RoleValidacionException.class, () -> servicio.guardar(1L, todo)).getMessage());
        assertThrows(RoleValidacionException.class, () -> servicio.guardar(7L, todo));
        assertEquals("El rol no existe.",
                assertThrows(RoleValidacionException.class, () -> servicio.guardar(99L, todo)).getMessage());
        verifyNoInteractions(repo);
    }

    @Test
    void seccionesConVerHaceUnaSolaConsultaYDaTodasAlAdministrador() {
        Role admin = rol(1L, Role.ADMIN, true);
        Role tienda = rol(3L, Role.TIENDA, true);
        Role contable = rol(9L, "ROLE_CONTABLE", false);
        Role vacio = rol(10L, "ROLE_VACIO", true);
        when(repo.findByRole_IdIn(anyCollection())).thenReturn(Arrays.asList(
                fila(tienda, SeccionApp.CITAS, true, true, true),
                fila(tienda, SeccionApp.CLIENTES, true, true, true),
                fila(contable, SeccionApp.FACTURAS, false, false, true), // normalizado: ver
                fila(contable, SeccionApp.PANEL, false, false, false),
                fila(contable, null, true, false, false)));

        Map<Long, List<SeccionApp>> r = servicio.seccionesConVer(List.of(admin, tienda, contable, vacio));

        assertEquals(List.of(SeccionApp.values()), r.get(1L));
        assertEquals(List.of(SeccionApp.CLIENTES, SeccionApp.CITAS), r.get(3L)); // orden del enum
        assertEquals(List.of(SeccionApp.FACTURAS), r.get(9L));
        assertEquals(List.of(), r.get(10L));
        verify(repo, times(1)).findByRole_IdIn(argThat(ids -> ids.size() == 3 && !ids.contains(1L)));
        verifyNoMoreInteractions(repo);
    }

    @Test
    void seccionesConVerSoloAdministradorOVacioNoConsulta() {
        assertEquals(List.of(SeccionApp.values()),
                servicio.seccionesConVer(List.of(rol(1L, Role.ADMIN, true))).get(1L));
        assertTrue(servicio.seccionesConVer(List.of()).isEmpty());
        assertTrue(servicio.seccionesConVer(null).isEmpty());
        verifyNoInteractions(repo);
    }
}
