package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.CorreoEnvioRepository;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.CorreoEnvio;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.ResultadoCorreo;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.TipoCorreo;
import com.bolsadeideas.springboot.app.models.service.UserService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** P-145 1b: GET /api/correo/envios solo para el ADMIN de la empresa y solo con sus envíos. */
@WebMvcTest(controllers = CorreoEnvioRestController.class)
@Import({SecurityConfig.class, TwoFactorVerificationService.class})
class CorreoEnvioRestControllerTest {

    @Autowired MockMvc mvc;
    @MockBean CorreoEnvioRepository envios;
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
    @WithMockUser(roles = "ADMIN")
    void adminVeLosEnviosDeSuEmpresaPaginados() throws Exception {
        Empresa e = new Empresa();
        e.setId(7L);
        CorreoEnvio c = CorreoEnvio.registrar(e, TipoCorreo.CITA, "luis@cliente.es", ResultadoCorreo.ERROR,
                "MailSendException token=abc https://app.test/activar-cuenta?token=abc");
        c.setId(11L);
        when(envios.findByEmpresaId(eq(7L), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(c), i.getArgument(1), 21));

        TenantContext.setCurrentTenant(7L);
        mvc.perform(get("/api/correo/envios").param("page", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(1))
                .andExpect(jsonPath("$.tamano").value(20))
                .andExpect(jsonPath("$.totalElementos").value(21))
                .andExpect(jsonPath("$.totalPaginas").value(2))
                .andExpect(jsonPath("$.contenido[0].id").value(11))
                .andExpect(jsonPath("$.contenido[0].tipo").value("CITA"))
                .andExpect(jsonPath("$.contenido[0].tipoTexto").value("Confirmación de cita"))
                .andExpect(jsonPath("$.contenido[0].destinatario").value("l***@cliente.es"))
                .andExpect(jsonPath("$.contenido[0].resultado").value("ERROR"))
                .andExpect(jsonPath("$.contenido[0].fecha").isString())
                .andExpect(content().string(not(containsString("abc"))))
                .andExpect(content().string(not(containsString("luis@"))))
                .andExpect(content().string(not(containsString("empresa\""))));
        verify(envios).findByEmpresaId(7L, PageRequest.of(1, 20));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void laEmpresaSaleDelTenantNuncaDeLaPeticion() throws Exception {
        when(envios.findByEmpresaId(any(), any(Pageable.class))).thenAnswer(i -> new PageImpl<>(List.of(), i.getArgument(1), 0));
        TenantContext.setCurrentTenant(7L);
        mvc.perform(get("/api/correo/envios").param("page", "-3").param("empresaId", "8"))
                .andExpect(status().isOk());
        verify(envios).findByEmpresaId(7L, PageRequest.of(0, 20));
        verify(envios, never()).findByEmpresaId(eq(8L), any());
    }

    @Test
    @WithMockUser(roles = "USER")
    void usuarioSinAdminRecibe403() throws Exception {
        TenantContext.setCurrentTenant(7L);
        mvc.perform(get("/api/correo/envios")).andExpect(status().isForbidden());
        verifyNoInteractions(envios);
    }

    @Test
    @WithMockUser(roles = {"ADMIN", "SUPER_ADMIN"})
    void superadminRecibe403() throws Exception {
        mvc.perform(get("/api/correo/envios")).andExpect(status().isForbidden());
        verifyNoInteractions(envios);
    }
}
