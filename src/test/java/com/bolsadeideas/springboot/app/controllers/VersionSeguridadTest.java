package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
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

import javax.servlet.RequestDispatcher;

import static org.hamcrest.Matchers.endsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** P-180: /version pública y mínima, /error accesible sin sesión; el resto sigue protegido. */
@WebMvcTest(controllers = VersionController.class)
@Import({SecurityConfig.class, TwoFactorVerificationService.class})
@TestPropertySource(properties = "HEROKU_SLUG_COMMIT=ABCDEF1234567890abcdef1234567890abcdef12")
class VersionSeguridadTest {

    @Autowired MockMvc mvc;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean UserRepository userRepository;
    @MockBean UserService userService;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

    @Test
    void versionEsPublicaYSoloDaElCommit() throws Exception {
        mvc.perform(get("/version"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("{\"commit\":\"abcdef1234567890abcdef1234567890abcdef12\"}", true));
    }

    @Test
    @WithMockUser(roles = "SUPER_ADMIN")
    void versionTambienParaSuperadmin() throws Exception {
        mvc.perform(get("/version")).andExpect(status().isOk());
    }

    @Test
    void errorSinSesionNoRedirigeAlLogin() throws Exception {
        // Un 404 (p. ej. /superadmin en modo company) se reenvía a /error: sin
        // permitirlo, el visitante anónimo acababa en el login en vez de ver el 404.
        mvc.perform(get("/error")
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/superadmin"))
                .andExpect(status().isNotFound());
    }

    @Test
    void rutaProtegidaSigueRedirigiendoAlLogin() throws Exception {
        mvc.perform(get("/listar"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", endsWith("/login")));
    }

    @Test
    void valorSinFormaDeHashEsDesconocido() {
        assertEquals(VersionController.DESCONOCIDO, commitDe("<script>"));
        assertEquals(VersionController.DESCONOCIDO, commitDe(""));
        assertEquals(VersionController.DESCONOCIDO, commitDe(null));
        assertEquals("abc1234", commitDe(" ABC1234 "));
    }

    private static String commitDe(String valor) {
        return new VersionController(valor).version().getBody().get("commit");
    }
}
