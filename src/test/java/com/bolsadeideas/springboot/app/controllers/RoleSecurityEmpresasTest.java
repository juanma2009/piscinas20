package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.service.IPermisoRolService;
import com.bolsadeideas.springboot.app.models.service.IRoleService;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P-134 criterios 2 y 3 en la instancia de empresas: /superadmin/roles da 404 y /admin/roles ya no existe.
 * Fase 2b (criterio 9): /superadmin/roles/{id}/permisos también da 404.
 */
@WebMvcTest(controllers = {RoleController.class, PermisoRolController.class})
@Import({SecurityConfig.class, TwoFactorVerificationService.class})
@TestPropertySource(properties = "app.access-mode=company")
class RoleSecurityEmpresasTest {

    @Autowired MockMvc mvc;
    @MockBean IRoleService roleService;
    @MockBean IPermisoRolService permisoRolService;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean UserRepository userRepository;
    @MockBean UserService userService;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminDeEmpresaRecibe404() throws Exception {
        mvc.perform(get("/superadmin/roles")).andExpect(status().isNotFound());
        mvc.perform(post("/superadmin/roles/delete").with(csrf()).param("id", "1")).andExpect(status().isNotFound());
        mvc.perform(get("/admin/roles")).andExpect(status().isNotFound());
        verifyNoInteractions(roleService);
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void inclusoElSuperadminRecibe404() throws Exception {
        mvc.perform(get("/superadmin/roles")).andExpect(status().isNotFound());
        verifyNoInteractions(roleService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void permisosDeRolDan404AlAdminDeEmpresa() throws Exception {
        mvc.perform(get("/superadmin/roles/4/permisos")).andExpect(status().isNotFound());
        mvc.perform(post("/superadmin/roles/4/permisos").with(csrf()).param("filas[0].seccion", "CLIENTES"))
                .andExpect(status().isNotFound());
        verifyNoInteractions(roleService, permisoRolService);
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void permisosDeRolDan404InclusoAlSuperadmin() throws Exception {
        mvc.perform(get("/superadmin/roles/4/permisos")).andExpect(status().isNotFound());
        mvc.perform(post("/superadmin/roles/4/permisos").with(csrf())).andExpect(status().isNotFound());
        verifyNoInteractions(roleService, permisoRolService);
    }
}
