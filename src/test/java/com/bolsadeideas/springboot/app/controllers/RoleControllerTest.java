package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import com.bolsadeideas.springboot.app.models.service.IPermisoRolService;
import com.bolsadeideas.springboot.app.models.service.IRoleService;
import com.bolsadeideas.springboot.app.models.service.RoleValidacionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * P-134 fase 1: /superadmin/roles con RoleForm y mensajes flash (MockMvc standalone, sin plantillas).
 * Fase 2b: resumen de permisos en el listado y, tras crear, a la pantalla de casillas del rol nuevo.
 */
class RoleControllerTest {

    IRoleService servicio;
    IPermisoRolService permisos;
    MockMvc mvc;

    @BeforeEach
    void preparar() {
        servicio = mock(IRoleService.class);
        permisos = mock(IPermisoRolService.class);
        mvc = MockMvcBuilders.standaloneSetup(new RoleController(servicio, permisos)).build();
    }

    private static Role rol(Long id, String nombre, String etiqueta, boolean estado) {
        Role r = new Role();
        r.setId(id);
        r.setNombre(nombre);
        r.setEtiqueta(etiqueta);
        r.setEstado(estado);
        return r;
    }

    @Test
    void listadoPasaRolesRecuentoYFormulario() throws Exception {
        Role tienda = rol(3L, Role.TIENDA, "Tienda", true);
        when(servicio.listarGestionables()).thenReturn(List.of(tienda));
        when(servicio.usuariosPorRol(List.of(tienda))).thenReturn(Map.of(3L, 2L));
        when(permisos.seccionesConVer(List.of(tienda))).thenReturn(Map.of(3L, List.of(SeccionApp.CLIENTES)));

        mvc.perform(get("/superadmin/roles"))
                .andExpect(status().isOk())
                .andExpect(view().name("roles/roles"))
                .andExpect(model().attribute("roles", List.of(tienda)))
                .andExpect(model().attribute("usuariosPorRol", Map.of(3L, 2L)))
                .andExpect(model().attribute("resumenPermisos", Map.of(3L, List.of(SeccionApp.CLIENTES))))
                .andExpect(model().attributeExists("roleForm"));
        verify(permisos, times(1)).seccionesConVer(List.of(tienda));
    }

    @Test
    void altaContableRedirigeConMensaje() throws Exception {
        when(servicio.crear("Contable", "Cuentas", true)).thenReturn(rol(9L, "ROLE_CONTABLE", "Contable", true));

        mvc.perform(post("/superadmin/roles").param("etiqueta", "Contable").param("descripcion", "Cuentas")
                        .param("nombre", "ROLE_HACK").param("sistema", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/roles/9/permisos"))
                .andExpect(flash().attribute("successMessage", "Rol Contable creado. Ahora marca sus permisos."));
        verify(servicio).crear("Contable", "Cuentas", true);
    }

    @Test
    void altaConCasillaDesmarcadaCreaInactivo() throws Exception {
        when(servicio.crear("Contable", null, false)).thenReturn(rol(9L, "ROLE_CONTABLE", "Contable", false));

        mvc.perform(post("/superadmin/roles").param("etiqueta", "Contable").param("_estado", "on"))
                .andExpect(redirectedUrl("/superadmin/roles/9/permisos"))
                .andExpect(flash().attributeExists("successMessage"));
        verify(servicio).crear("Contable", null, false);
    }

    @Test
    void duplicadoDevuelveErrorSin500() throws Exception {
        when(servicio.crear(eq("Tienda"), any(), anyBoolean()))
                .thenThrow(new RoleValidacionException("Ya existe un rol con el código ROLE_TIENDA."));

        mvc.perform(post("/superadmin/roles").param("etiqueta", "Tienda"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/roles"))
                .andExpect(flash().attribute("errorMessage", "Ya existe un rol con el código ROLE_TIENDA."));
    }

    @Test
    void etiquetaVaciaOLargaNoLlegaAlServicio() throws Exception {
        mvc.perform(post("/superadmin/roles").param("etiqueta", "  "))
                .andExpect(redirectedUrl("/superadmin/roles"))
                .andExpect(flash().attribute("errorMessage", "Indica el nombre del rol."));
        mvc.perform(post("/superadmin/roles").param("etiqueta", "x".repeat(61)))
                .andExpect(flash().attribute("errorMessage", "El nombre del rol no puede tener más de 60 caracteres."));
        mvc.perform(post("/superadmin/roles/update").param("id", "abc").param("etiqueta", "X"))
                .andExpect(flash().attribute("errorMessage", "Datos del rol no válidos."));
        verifyNoInteractions(servicio);
    }

    @Test
    void updateIgnoraElParametroNombre() throws Exception {
        when(servicio.actualizar(9L, "Contabilidad", "d", true)).thenReturn(rol(9L, "ROLE_CONTABLE", "Contabilidad", true));

        mvc.perform(post("/superadmin/roles/update").param("id", "9").param("etiqueta", "Contabilidad")
                        .param("descripcion", "d").param("estado", "true").param("nombre", "ROLE_HACK"))
                .andExpect(redirectedUrl("/superadmin/roles"))
                .andExpect(flash().attribute("successMessage", "Rol Contabilidad actualizado."));
        verify(servicio).actualizar(9L, "Contabilidad", "d", true);
        verifyNoMoreInteractions(servicio);
    }

    @Test
    void updateSinEstadoNoLoCambia() throws Exception {
        when(servicio.actualizar(1L, "Jefe", null, null)).thenReturn(rol(1L, Role.ADMIN, "Jefe", true));

        mvc.perform(post("/superadmin/roles/update").param("id", "1").param("etiqueta", "Jefe"))
                .andExpect(flash().attributeExists("successMessage"));
        verify(servicio).actualizar(1L, "Jefe", null, null);
    }

    @Test
    void desactivarRolDelSistemaDaError() throws Exception {
        when(servicio.cambiarEstado(1L)).thenThrow(new RoleValidacionException("Los roles del sistema no se pueden desactivar."));

        mvc.perform(post("/superadmin/roles/toggle").param("id", "1"))
                .andExpect(redirectedUrl("/superadmin/roles"))
                .andExpect(flash().attribute("errorMessage", "Los roles del sistema no se pueden desactivar."));
    }

    @Test
    void toggleAvisaDelSiguienteLogin() throws Exception {
        when(servicio.cambiarEstado(9L)).thenReturn(rol(9L, "ROLE_CONTABLE", "Contable", false));

        mvc.perform(post("/superadmin/roles/toggle").param("id", "9"))
                .andExpect(flash().attribute("successMessage",
                        "Rol Contable desactivado. Sus usuarios perderán sus permisos en el siguiente inicio de sesión."));
    }

    @Test
    void borrarEnUsoDaErrorYBorrarLibreDaExito() throws Exception {
        doThrow(new RoleValidacionException("No se puede eliminar: lo tienen 2 usuarios.")).when(servicio).eliminar(9L);

        mvc.perform(post("/superadmin/roles/delete").param("id", "9"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("errorMessage", "No se puede eliminar: lo tienen 2 usuarios."));

        mvc.perform(post("/superadmin/roles/delete").param("id", "10"))
                .andExpect(redirectedUrl("/superadmin/roles"))
                .andExpect(flash().attribute("successMessage", "Rol eliminado."));
        verify(servicio).eliminar(10L);
    }
}
