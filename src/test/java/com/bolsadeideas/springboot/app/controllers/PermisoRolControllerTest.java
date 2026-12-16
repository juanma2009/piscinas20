package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dto.FilaPermiso;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import com.bolsadeideas.springboot.app.models.service.IPermisoRolService;
import com.bolsadeideas.springboot.app.models.service.IRoleService;
import com.bolsadeideas.springboot.app.models.service.RoleValidacionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * P-134 fase 2b (F2b.8.3): /superadmin/roles/{id}/permisos con PermisosRolForm y mensajes flash
 * (MockMvc standalone, sin plantillas ni seguridad: la seguridad la prueban RoleSecurityTest y
 * RoleSecurityEmpresasTest).
 */
class PermisoRolControllerTest {

    private static final String URL = "/superadmin/roles/4/permisos";

    IPermisoRolService permisos;
    IRoleService roles;
    MockMvc mvc;
    Role taller;
    Role admin;

    @BeforeEach
    void preparar() {
        permisos = mock(IPermisoRolService.class);
        roles = mock(IRoleService.class);
        mvc = MockMvcBuilders.standaloneSetup(new PermisoRolController(permisos, roles)).build();
        taller = rol(4L, Role.TALLER, "Taller");
        admin = rol(1L, Role.ADMIN, "Administrador");
        when(roles.buscarGestionable(4L)).thenReturn(taller);
        when(roles.buscarGestionable(1L)).thenReturn(admin);
        when(roles.buscarGestionable(99L)).thenThrow(new RoleValidacionException("El rol no existe."));
    }

    private static Role rol(Long id, String nombre, String etiqueta) {
        Role r = new Role();
        r.setId(id);
        r.setNombre(nombre);
        r.setEtiqueta(etiqueta);
        r.setEstado(true);
        return r;
    }

    @SuppressWarnings("unchecked")
    private Map<SeccionApp, boolean[]> enviado() {
        ArgumentCaptor<Map<SeccionApp, boolean[]>> captor = ArgumentCaptor.forClass(Map.class);
        verify(permisos).guardar(eq(4L), captor.capture());
        return captor.getValue();
    }

    @Test
    void getPasaFilasRolYEsAdministrador() throws Exception {
        List<FilaPermiso> filas = List.of(new FilaPermiso(SeccionApp.TRABAJOS, true, false, true));
        when(permisos.permisosDe(4L)).thenReturn(filas);

        mvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(view().name("roles/permisos"))
                .andExpect(model().attribute("filas", filas))
                .andExpect(model().attribute("role", taller))
                .andExpect(model().attribute("esAdministrador", false))
                .andExpect(model().attribute("titulo", "Permisos de Taller"));
    }

    @Test
    void getAdministradorMarcaEsAdministrador() throws Exception {
        when(permisos.permisosDe(1L)).thenReturn(List.of());

        mvc.perform(get("/superadmin/roles/1/permisos"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("esAdministrador", true));
    }

    @Test
    void getRolInexistenteOSuperadministradorVuelveAlListadoConError() throws Exception {
        mvc.perform(get("/superadmin/roles/99/permisos"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/roles"))
                .andExpect(flash().attribute("errorMessage", "El rol no existe."));
        // Un id que no es número tampoco da 500.
        mvc.perform(get("/superadmin/roles/abc/permisos")).andExpect(status().is4xxClientError());
        verifyNoInteractions(permisos);
    }

    @Test
    void postConvierteLasFilasYRedirigeConMensaje() throws Exception {
        mvc.perform(post(URL)
                        .param("filas[0].seccion", "CLIENTES").param("filas[0].modificar", "true")
                        .param("filas[1].seccion", "TRABAJOS").param("filas[1].ver", "true")
                        .param("filas[1].crear", "true")
                        .param("filas[2].seccion", "PANEL").param("filas[2].ver", "on")
                        .param("_filas[2].crear", "on"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(URL))
                .andExpect(flash().attribute("successMessage",
                        "Permisos de Taller guardados. Se aplican cuando cada usuario vuelva a iniciar sesión."));

        Map<SeccionApp, boolean[]> m = enviado();
        assertEquals(3, m.size());
        // El controlador pasa lo enviado (sin enviar = false); la normalización es del servicio.
        assertArrayEquals(new boolean[]{false, false, true}, m.get(SeccionApp.CLIENTES));
        assertArrayEquals(new boolean[]{true, true, false}, m.get(SeccionApp.TRABAJOS));
        assertArrayEquals(new boolean[]{true, false, false}, m.get(SeccionApp.PANEL));
    }

    @Test
    void postSinCasillasEnviaMapaVacioYGuardaTodoAFalse() throws Exception {
        mvc.perform(post(URL))
                .andExpect(redirectedUrl(URL))
                .andExpect(flash().attributeExists("successMessage"));
        assertTrue(enviado().isEmpty());
    }

    @Test
    void seccionDesconocidaOFilaVaciaSeIgnoran() throws Exception {
        mvc.perform(post(URL)
                        .param("filas[0].seccion", "SECCION_BORRADA").param("filas[0].ver", "true")
                        .param("filas[3].seccion", "CITAS").param("filas[3].ver", "true")
                        .param("filas[4].seccion", " ").param("filas[4].ver", "true"))
                .andExpect(redirectedUrl(URL));

        Map<SeccionApp, boolean[]> m = enviado();
        assertEquals(Map.of(SeccionApp.CITAS, true).keySet(), m.keySet());
        assertArrayEquals(new boolean[]{true, false, false}, m.get(SeccionApp.CITAS));
    }

    @Test
    void indiceDeFilaDesmesuradoNoDa500() throws Exception {
        mvc.perform(post(URL).param("filas[100000].seccion", "CLIENTES").param("filas[100000].ver", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/roles"))
                .andExpect(flash().attribute("errorMessage", "Datos de permisos no válidos."));
        verify(permisos, never()).guardar(any(), any());
    }

    @Test
    void camposAjenosAlFormularioNoSeEnlazan() throws Exception {
        // PermisosRolForm solo tiene "filas": un parámetro "role.nombre" o "id" no cambia nada ni da error.
        mvc.perform(post(URL).param("role.nombre", "ROLE_ADMIN").param("id", "1")
                        .param("filas[0].seccion", "CITAS").param("filas[0].ver", "true"))
                .andExpect(redirectedUrl(URL));
        assertEquals(1, enviado().size());
        verify(roles).buscarGestionable(4L);
        verify(roles, never()).buscarGestionable(1L);
    }

    @Test
    void postSobreAdministradorVuelveConErrorSin500() throws Exception {
        doThrow(new RoleValidacionException("El Administrador tiene siempre todos los permisos."))
                .when(permisos).guardar(eq(1L), anyMap());

        mvc.perform(post("/superadmin/roles/1/permisos").param("filas[0].seccion", "CLIENTES")
                        .param("filas[0].ver", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/roles/1/permisos"))
                .andExpect(flash().attribute("errorMessage", "El Administrador tiene siempre todos los permisos."))
                .andExpect(flash().attributeCount(1));
    }

    @Test
    void postRolInexistenteOSuperadministradorVuelveAlListado() throws Exception {
        mvc.perform(post("/superadmin/roles/99/permisos").param("filas[0].seccion", "CLIENTES"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/superadmin/roles"))
                .andExpect(flash().attribute("errorMessage", "El rol no existe."));
        verifyNoInteractions(permisos);
    }
}
