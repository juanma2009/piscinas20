package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.service.IPermisoRolService;
import com.bolsadeideas.springboot.app.models.service.IRoleService;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.View;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * P-134 criterios 2 y 3: /superadmin/roles solo para SUPER_ADMIN, con la SecurityConfig real en la instancia
 * superadmin. La vista "roles/roles" se sustituye por una vista vacía (BeanNameViewResolver) para no depender
 * de la plantilla; su renderizado lo prueba el frontend. Fase 2b: también /superadmin/roles/{id}/permisos
 * (vista "roles/permisos" igual de vacía).
 */
@WebMvcTest(controllers = {RoleController.class, PermisoRolController.class})
@Import({SecurityConfig.class, TwoFactorVerificationService.class, RoleSecurityTest.VistaVacia.class})
@TestPropertySource(properties = "app.access-mode=superadmin")
class RoleSecurityTest {

    private static final String URL = "/superadmin/roles";

    @Autowired MockMvc mvc;
    @MockBean IRoleService roleService;
    @MockBean IPermisoRolService permisoRolService;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean UserRepository userRepository;
    @MockBean UserService userService;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

    @TestConfiguration
    static class VistaVacia {
        @Bean(name = "roles/roles")
        View rolesView() {
            return vacia();
        }

        @Bean(name = "roles/permisos")
        View permisosView() {
            return vacia();
        }

        private static View vacia() {
            return new View() {
                @Override
                public String getContentType() {
                    return "text/html";
                }

                @Override
                public void render(java.util.Map<String, ?> model, javax.servlet.http.HttpServletRequest request,
                                   javax.servlet.http.HttpServletResponse response) throws java.io.IOException {
                    response.getWriter().write("roles");
                }
            };
        }
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superAdminRecibe200() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isOk());
        verify(roleService).listarGestionables();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminRecibe403() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isForbidden());
        mvc.perform(post(URL).with(csrf()).param("etiqueta", "Contable")).andExpect(status().isForbidden());
        mvc.perform(post(URL + "/delete").with(csrf()).param("id", "1")).andExpect(status().isForbidden());
        verifyNoInteractions(roleService);
    }

    @Test
    @WithMockUser(roles = "USER")
    void usuarioRecibe403() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isForbidden());
        mvc.perform(post(URL + "/toggle").with(csrf()).param("id", "1")).andExpect(status().isForbidden());
        verifyNoInteractions(roleService);
    }

    @Test
    void anonimoVaAlLogin() throws Exception {
        mvc.perform(get(URL))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
        verifyNoInteractions(roleService);
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void rutaAntiguaDa404() throws Exception {
        mvc.perform(get("/admin/roles")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void postSinCsrfSeRechaza() throws Exception {
        mvc.perform(post(URL + "/delete").param("id", "1")).andExpect(status().isForbidden());
        verifyNoInteractions(roleService);
    }


    // ------------------------------------------------------------------ fase 2b: pantalla de casillas

    private static final String URL_PERMISOS = "/superadmin/roles/4/permisos";

    private void rolTaller() {
        Role taller = new Role();
        taller.setId(4L);
        taller.setNombre(Role.TALLER);
        taller.setEtiqueta("Taller");
        when(roleService.buscarGestionable(4L)).thenReturn(taller);
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void permisosSuperAdminRecibe200Y302() throws Exception {
        rolTaller();
        mvc.perform(get(URL_PERMISOS)).andExpect(status().isOk());
        mvc.perform(post(URL_PERMISOS).with(csrf()).param("filas[0].seccion", "CLIENTES").param("filas[0].ver", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(URL_PERMISOS));
        verify(permisoRolService).permisosDe(4L);
        verify(permisoRolService).guardar(eq(4L), anyMap());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void permisosAdminRecibe403() throws Exception {
        mvc.perform(get(URL_PERMISOS)).andExpect(status().isForbidden());
        mvc.perform(post(URL_PERMISOS).with(csrf()).param("filas[0].seccion", "CLIENTES")).andExpect(status().isForbidden());
        verifyNoInteractions(permisoRolService, roleService);
    }

    @Test
    @WithMockUser(roles = "TIENDA")
    void permisosUsuarioDeEmpresaRecibe403() throws Exception {
        mvc.perform(get(URL_PERMISOS)).andExpect(status().isForbidden());
        mvc.perform(post(URL_PERMISOS).with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(permisoRolService, roleService);
    }

    @Test
    @WithMockUser(username = "contable", authorities = {"ROLE_CONTABLE", "SECCION_USUARIOS_MODIFICAR",
            "SECCION_CONFIGURACION_MODIFICAR"})
    void permisosNingunaSeccionAbreLaPantalla() throws Exception {
        mvc.perform(get(URL_PERMISOS)).andExpect(status().isForbidden());
        mvc.perform(post(URL_PERMISOS).with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(permisoRolService, roleService);
    }

    @Test
    void permisosAnonimoVaAlLogin() throws Exception {
        mvc.perform(get(URL_PERMISOS))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
        verifyNoInteractions(permisoRolService);
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void permisosPostSinCsrfSeRechaza() throws Exception {
        mvc.perform(post(URL_PERMISOS).param("filas[0].seccion", "CLIENTES")).andExpect(status().isForbidden());
        verifyNoInteractions(permisoRolService);
    }
}
