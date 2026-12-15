package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.PermisoRolRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** P-134 fase 1: código técnico, alta, edición, borrado y asignación de roles (criterios 4-8 y 11). */
class RoleServiceTest {

    private RoleRepository roles;
    private UserRepository usuarios;
    private PermisoRolRepository permisos;
    private RoleService servicio;

    @BeforeEach
    void preparar() {
        roles = mock(RoleRepository.class);
        usuarios = mock(UserRepository.class);
        permisos = mock(PermisoRolRepository.class);
        servicio = new RoleService(roles, usuarios, permisos);
        when(roles.saveAndFlush(any(Role.class))).thenAnswer(i -> i.getArgument(0));
        when(roles.save(any(Role.class))).thenAnswer(i -> i.getArgument(0));
    }

    static Role rol(Long id, String nombre, boolean estado, boolean sistema) {
        Role r = new Role();
        r.setId(id);
        r.setNombre(nombre);
        r.setEstado(estado);
        r.setSistema(sistema);
        return r;
    }

    @Test
    void generarCodigoNormaliza() {
        assertEquals("ROLE_TIENDA", RoleService.generarCodigo("Tienda"));
        assertEquals("ROLE_PERSONAL_DE_TALLER", RoleService.generarCodigo("Personal de taller"));
        assertEquals("ROLE_JOYERIA", RoleService.generarCodigo("Joyería"));
        assertEquals("ROLE_DISENO", RoleService.generarCodigo("Diseño"));
        assertEquals("ROLE_CONTABLE", RoleService.generarCodigo("Contable"));
        assertEquals("ROLE_TIENDA", RoleService.generarCodigo("ROLE_tienda"));
        assertEquals("ROLE_PINGUINO_2_NUEVO", RoleService.generarCodigo("  Pingüino -- 2 (¡nuevo!) "));
        assertEquals("ROLE_A_B", RoleService.generarCodigo("a - b"));
    }

    @Test
    void generarCodigoVacioOLargoLanza() {
        assertThrows(RoleValidacionException.class, () -> RoleService.generarCodigo("  --  "));
        assertThrows(RoleValidacionException.class, () -> RoleService.generarCodigo("¿?"));
        assertThrows(RoleValidacionException.class, () -> RoleService.generarCodigo("ROLE_"));
        assertThrows(RoleValidacionException.class, () -> RoleService.generarCodigo(null));
        assertThrows(RoleValidacionException.class, () -> RoleService.generarCodigo("x".repeat(60)));
    }

    @Test
    void crearGuardaCodigoEtiquetaYNoSistema() {
        when(roles.findByNombreIgnoreCase("ROLE_CONTABLE")).thenReturn(Optional.empty());

        Role creado = servicio.crear(" Contable ", "Lleva las cuentas", true);

        assertEquals("ROLE_CONTABLE", creado.getNombre());
        assertEquals("Contable", creado.getEtiqueta());
        assertEquals("Lleva las cuentas", creado.getDescripcion());
        assertTrue(creado.isEstado());
        assertFalse(creado.isSistema());
        verify(roles).saveAndFlush(creado);
    }

    @Test
    void crearDuplicadoNoGuarda() {
        when(roles.findByNombreIgnoreCase("ROLE_TIENDA")).thenReturn(Optional.of(rol(3L, "ROLE_TIENDA", true, true)));

        RoleValidacionException ex = assertThrows(RoleValidacionException.class, () -> servicio.crear("tienda", null, true));
        assertTrue(ex.getMessage().contains("ROLE_TIENDA"));
        verify(roles, never()).saveAndFlush(any());
        verify(roles, never()).save(any());
    }

    @Test
    void crearConCarreraDeUniqueDaErrorDeNegocio() {
        when(roles.findByNombreIgnoreCase("ROLE_CONTABLE")).thenReturn(Optional.empty());
        when(roles.saveAndFlush(any(Role.class))).thenThrow(new DataIntegrityViolationException("uk_roles_nombre"));

        assertThrows(RoleValidacionException.class, () -> servicio.crear("Contable", null, true));
    }

    @Test
    void crearConEtiquetaVaciaLanza() {
        assertThrows(RoleValidacionException.class, () -> servicio.crear("   ", null, true));
        verify(roles, never()).saveAndFlush(any());
    }

    @Test
    void actualizarNoCambiaElCodigoYAplicaEstado() {
        Role contable = rol(9L, "ROLE_CONTABLE", true, false);
        when(roles.findById(9L)).thenReturn(Optional.of(contable));

        Role r = servicio.actualizar(9L, "Contabilidad", "Nueva", false);

        assertEquals("ROLE_CONTABLE", r.getNombre());
        assertEquals("Contabilidad", r.getEtiqueta());
        assertEquals("Nueva", r.getDescripcion());
        assertFalse(r.isEstado());
    }

    @Test
    void actualizarRolDelSistemaCambiaEtiquetaPeroNoSeDesactiva() {
        Role admin = rol(1L, Role.ADMIN, true, true);
        when(roles.findById(1L)).thenReturn(Optional.of(admin));

        assertThrows(RoleValidacionException.class, () -> servicio.actualizar(1L, "Jefe", null, false));
        assertTrue(admin.isEstado());
        verify(roles, never()).save(any());

        Role r = servicio.actualizar(1L, "Jefe", "Todo", null);
        assertEquals("Jefe", r.getEtiqueta());
        assertEquals(Role.ADMIN, r.getNombre());
        assertTrue(r.isEstado());
    }

    @Test
    void codigoDelSistemaSinMarcaSistemaTambienSeProtege() {
        Role tienda = rol(3L, Role.TIENDA, true, false);
        when(roles.findById(3L)).thenReturn(Optional.of(tienda));

        assertThrows(RoleValidacionException.class, () -> servicio.cambiarEstado(3L));
        assertThrows(RoleValidacionException.class, () -> servicio.eliminar(3L));
        verify(roles, never()).delete(any());
    }

    @Test
    void superAdminNoSeGestionaDesdeLaPagina() {
        when(roles.findById(7L)).thenReturn(Optional.of(rol(7L, Role.SUPER_ADMIN, true, true)));

        assertThrows(RoleValidacionException.class, () -> servicio.actualizar(7L, "Otro", null, null));
        assertThrows(RoleValidacionException.class, () -> servicio.eliminar(7L));
        assertThrows(RoleValidacionException.class, () -> servicio.actualizar(99L, "X", null, null));
    }

    @Test
    void cambiarEstadoDeUnRolPersonalizado() {
        Role contable = rol(9L, "ROLE_CONTABLE", true, false);
        when(roles.findById(9L)).thenReturn(Optional.of(contable));

        assertFalse(servicio.cambiarEstado(9L).isEstado());
        assertTrue(servicio.cambiarEstado(9L).isEstado());
    }

    @Test
    void eliminarRechazaSistemaYEnUsoYBorraLibre() {
        when(roles.findById(1L)).thenReturn(Optional.of(rol(1L, Role.ADMIN, true, true)));
        RoleValidacionException sistema = assertThrows(RoleValidacionException.class, () -> servicio.eliminar(1L));
        assertTrue(sistema.getMessage().contains("sistema"));

        Role enUso = rol(9L, "ROLE_CONTABLE", true, false);
        when(roles.findById(9L)).thenReturn(Optional.of(enUso));
        when(usuarios.countByRoles_Id(9L)).thenReturn(2L);
        RoleValidacionException ex = assertThrows(RoleValidacionException.class, () -> servicio.eliminar(9L));
        assertEquals("No se puede eliminar: lo tienen 2 usuarios.", ex.getMessage());
        verify(roles, never()).delete(any());
        verify(permisos, never()).deleteByRole_Id(any());

        Role libre = rol(10L, "ROLE_LIBRE", true, false);
        when(roles.findById(10L)).thenReturn(Optional.of(libre));
        when(usuarios.countByRoles_Id(10L)).thenReturn(0L);
        servicio.eliminar(10L);
        // P-134 fase 2a: primero sus permisos por sección, después el rol.
        org.mockito.InOrder orden = inOrder(permisos, roles);
        orden.verify(permisos).deleteByRole_Id(10L);
        orden.verify(roles).delete(libre);
    }

    @Test
    void validarAsignablesRechazaSuperAdminInactivosEInexistentes() {
        Role tienda = rol(3L, Role.TIENDA, true, true);
        Role contable = rol(9L, "ROLE_CONTABLE", true, false);
        Role inactivo = rol(10L, "ROLE_VIEJO", false, false);
        Role superAdmin = rol(7L, Role.SUPER_ADMIN, true, true);

        when(roles.findAllById(any())).thenReturn(List.of(tienda, contable));
        assertEquals(Set.of(tienda, contable), servicio.validarAsignables(List.of(3L, 9L)));

        when(roles.findAllById(any())).thenReturn(List.of(superAdmin));
        assertThrows(RoleValidacionException.class, () -> servicio.validarAsignables(List.of(7L)));

        when(roles.findAllById(any())).thenReturn(List.of(inactivo));
        assertThrows(RoleValidacionException.class, () -> servicio.validarAsignables(List.of(10L)));
        // Conservar un rol inactivo que ya tenía sí se permite
        assertEquals(Set.of(inactivo), servicio.validarAsignables(List.of(10L), Set.of(inactivo)));

        when(roles.findAllById(any())).thenReturn(List.of(tienda));
        assertThrows(RoleValidacionException.class, () -> servicio.validarAsignables(List.of(3L, 404L)));

        assertTrue(servicio.validarAsignables(null).isEmpty());
        assertTrue(servicio.validarAsignables(List.of()).isEmpty());
    }

    @Test
    void soloUnAdministradorDaOQuitaAdministrador() {
        Role admin = rol(1L, Role.ADMIN, true, true);
        Role tienda = rol(3L, Role.TIENDA, true, true);

        assertThrows(RoleValidacionException.class,
                () -> servicio.comprobarCambioAdministrador(Set.of(tienda), Set.of(tienda, admin), false));
        assertThrows(RoleValidacionException.class,
                () -> servicio.comprobarCambioAdministrador(Set.of(admin), Set.of(tienda), false));
        assertDoesNotThrow(() -> servicio.comprobarCambioAdministrador(Set.of(admin), Set.of(admin, tienda), false));
        assertDoesNotThrow(() -> servicio.comprobarCambioAdministrador(Set.of(tienda), Set.of(admin), true));
    }

    @Test
    void listasUsanLasConsultasSinSuperAdmin() {
        Role tienda = rol(3L, Role.TIENDA, true, true);
        when(roles.findByEstadoTrueAndNombreNotOrderByEtiquetaAsc(Role.SUPER_ADMIN)).thenReturn(List.of(tienda));
        when(roles.findByNombreNotOrderBySistemaDescEtiquetaAsc(Role.SUPER_ADMIN)).thenReturn(List.of(tienda));
        when(usuarios.countByRoles_Id(3L)).thenReturn(4L);

        assertEquals(List.of(tienda), servicio.asignables());
        assertEquals(List.of(tienda), servicio.listarGestionables());
        assertEquals(4L, servicio.usuariosPorRol(List.of(tienda)).get(3L));
    }
}
