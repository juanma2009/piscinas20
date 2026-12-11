package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.UserService;
import com.bolsadeideas.springboot.app.models.service.auditoria.AuditoriaService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P-120 criterio 11 con la SecurityConfig real (instancia combined): 403 a quien no le corresponde. */
@WebMvcTest(controllers = {AuditoriaController.class, SuperAdminAuditoriaController.class})
@Import({SecurityConfig.class, TwoFactorVerificationService.class})
class AuditoriaSeguridadTest {

    @Autowired MockMvc mvc;
    @MockBean AuditoriaService auditoria;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean UserRepository userRepository;
    @MockBean UserService userService;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    @Test
    @WithMockUser(roles = "USER")
    void usuarioSinAdminRecibe403() throws Exception {
        TenantContext.setCurrentTenant(7L);
        mvc.perform(get("/auditoria").param("empresaId", "8")).andExpect(status().isForbidden());
        verifyNoInteractions(auditoria);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminRecibe403EnLaVistaGlobal() throws Exception {
        mvc.perform(get("/superadmin/auditoria")).andExpect(status().isForbidden());
        verifyNoInteractions(auditoria);
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void superadminRecibe403EnLaVistaDelTaller() throws Exception {
        mvc.perform(get("/auditoria")).andExpect(status().isForbidden());
        verifyNoInteractions(auditoria);
    }

    @Test
    void anonimoVaAlLogin() throws Exception {
        mvc.perform(get("/auditoria")).andExpect(status().is3xxRedirection());
    }
}
