package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.CustomUserDetails;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** P-145 1b: la vista /correo/envios solo para el ADMIN de la empresa. */
@WebMvcTest(controllers = CorreoEnvioViewController.class)
@Import({SecurityConfig.class, TwoFactorVerificationService.class})
class CorreoEnvioViewControllerTest {

    @Autowired MockMvc mvc;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean UserRepository userRepository;
    @MockBean UserService userService;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

    @Test
    void adminVeLaPantalla() throws Exception {
        CustomUserDetails admin = new CustomUserDetails("admin", "x",
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")), 7L, "Joyería Prueba");
        Empresa empresa = new Empresa();
        empresa.setId(7L);
        User usuario = new User();
        usuario.setUsername("admin");
        usuario.setActive(true);
        usuario.setEmpresa(empresa);
        when(userRepository.findByUsername("admin")).thenReturn(usuario);
        when(empresaRepository.permiteAcceso(eq(7L), any())).thenReturn(true);
        mvc.perform(get("/correo/envios").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(view().name("correo/envios"))
                .andExpect(model().attribute("titulo", "Envíos de correo"))
                .andExpect(content().string(containsString("id=\"correoEnviosTabla\"")));
    }

    @Test
    @WithMockUser(roles = "USER")
    void usuarioSinAdminRecibe403() throws Exception {
        mvc.perform(get("/correo/envios")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = {"ADMIN", "SUPER_ADMIN"})
    void superadminRecibe403() throws Exception {
        mvc.perform(get("/correo/envios")).andExpect(status().isForbidden());
    }

    @Test
    void sinSesionVaAlLogin() throws Exception {
        mvc.perform(get("/correo/envios")).andExpect(status().is3xxRedirection());
    }
}
