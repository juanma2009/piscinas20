package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.UserService;
import com.bolsadeideas.springboot.app.models.service.tiendaonline.TiendaJoyaFotoService;
import com.bolsadeideas.springboot.app.models.service.tiendaonline.TiendaJoyaNoEncontradaException;
import com.bolsadeideas.springboot.app.models.service.tiendaonline.TiendaJoyaService;
import com.bolsadeideas.springboot.app.models.service.tiendaonline.TiendaOnlineAcceso;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Acceso a /tienda-online/joyas: solo ADMIN de empresa, con la SecurityConfig real (P-118 F1). */
@WebMvcTest(controllers = {TiendaOnlineController.class, TiendaOnlineFotoController.class})
@Import({SecurityConfig.class, TwoFactorVerificationService.class, TiendaOnlineAcceso.class})
class TiendaOnlineSeguridadTest {

    private static final String BASE = "/tienda-online/joyas";

    @Autowired MockMvc mvc;
    @MockBean TiendaJoyaService joyaService;
    @MockBean TiendaJoyaFotoService fotoService;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean UserRepository userRepository;
    @MockBean UserService userService;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

    @Test
    void anonimoVaAlLogin() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("**/login"));
    }

    private void todasLasRutasDan403() throws Exception {
        mvc.perform(get(BASE)).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/nueva")).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/1/editar")).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "/1/eliminar")).andExpect(status().isForbidden());
        mvc.perform(post(BASE).with(csrf()).param("nombre", "x")).andExpect(status().isForbidden());
        mvc.perform(post(BASE + "/1/eliminar").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(multipart(BASE + "/1/fotos").file("fotos[]", new byte[]{1}).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(delete(BASE + "/1/fotos/2").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(put(BASE + "/1/fotos/2/principal").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(put(BASE + "/1/fotos/orden").with(csrf()).contentType("application/json").content("[1]"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(joyaService, fotoService);
    }

    @Test
    void anonimoEnFotosVaAlLogin() throws Exception {
        mvc.perform(delete(BASE + "/1/fotos/2").with(csrf())).andExpect(status().is3xxRedirection());
    }

    @Test
    @WithMockUser(roles = "USER")
    void usuarioSinAdminRecibe403() throws Exception { todasLasRutasDan403(); }

    @Test
    @WithMockUser(roles = "TIENDA")
    void rolTiendaRecibe403() throws Exception { todasLasRutasDan403(); }

    @Test
    @WithMockUser(roles = {"ADMIN", "SUPER_ADMIN"})
    void superAdminRecibe403() throws Exception { todasLasRutasDan403(); }

    @Test
    @WithMockUser(roles = "ADMIN")
    void postSinCsrfRecibe403() throws Exception {
        mvc.perform(post(BASE + "/1/eliminar")).andExpect(status().isForbidden());
        verifyNoInteractions(joyaService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminEliminaYRedirige() throws Exception {
        mvc.perform(post(BASE + "/1/eliminar").with(csrf()))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl(BASE));
        verify(joyaService).eliminar(1L);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void joyaDeOtraEmpresaDa404() throws Exception {
        doThrow(new TiendaJoyaNoEncontradaException(9L)).when(joyaService).eliminar(9L);
        mvc.perform(post(BASE + "/9/eliminar").with(csrf())).andExpect(status().isNotFound());
    }
}
