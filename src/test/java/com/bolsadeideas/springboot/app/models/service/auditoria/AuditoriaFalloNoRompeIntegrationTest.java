package com.bolsadeideas.springboot.app.models.service.auditoria;

import com.bolsadeideas.springboot.app.config.TestConfig;
import com.bolsadeideas.springboot.app.models.dao.AuditoriaEventoRepository;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/** P-120 criterio 8: si guardar el evento falla, el login y el logout terminan igual. */
@SpringBootTest(properties = {"spring.mail.username=pruebas@example.invalid", "app.scheduling.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestConfig.class)
class AuditoriaFalloNoRompeIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired UserRepository usuarios;
    @Autowired EmpresaRepository empresas;
    @Autowired RoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @MockBean AuditoriaEventoRepository repo;
    @MockBean IUploadFileService uploadFileService;

    @BeforeEach
    void preparar() {
        when(repo.save(any())).thenThrow(new IllegalStateException("BD de auditoría caída"));
        if (usuarios.findByUsername("fallo_admin") != null) {
            return;
        }
        Empresa e = new Empresa();
        e.setNombre("Taller fallo");
        e = empresas.save(e);
        Role r = roles.findByNombre("ROLE_ADMIN");
        if (r == null) {
            r = new Role();
            r.setNombre("ROLE_ADMIN");
            r.setEstado(true);
            r = roles.save(r);
        }
        User u = new User();
        u.setUsername("fallo_admin");
        u.setPassword(encoder.encode("Otra-Clave-1"));
        u.setEmpresa(e);
        u.addRole(r);
        usuarios.save(u);
    }

    @Test
    void loginYLogoutSiguenIgualSiLaAuditoriaFalla() throws Exception {
        mvc.perform(post("/login").param("username", "fallo_admin").param("password", "mal").with(csrf()))
                .andExpect(redirectedUrl("/login?error=true"));

        MvcResult ok = mvc.perform(post("/login").param("username", "fallo_admin").param("password", "Otra-Clave-1")
                        .with(csrf()))
                .andExpect(redirectedUrl("/listar")).andReturn();
        MockHttpSession sesion = (MockHttpSession) ok.getRequest().getSession(false);
        assertNotNull(sesion);

        mvc.perform(post("/logout").with(csrf()).session(sesion)).andExpect(redirectedUrl("/login?logout"));
        verify(repo, atLeast(3)).save(any());
    }
}
