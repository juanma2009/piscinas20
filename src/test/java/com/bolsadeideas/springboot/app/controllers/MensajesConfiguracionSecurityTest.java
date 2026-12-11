package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorMessageService;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.PlantillaMensaje;
import com.bolsadeideas.springboot.app.models.entity.TipoMensaje;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.PlantillaMensajeService;
import com.bolsadeideas.springboot.app.models.service.UserService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Criterio 2 de P-126: /api/configuracion/mensajes/** solo para ADMIN, con la SecurityConfig real. */
@WebMvcTest(controllers = MensajesConfiguracionRestController.class)
@Import({SecurityConfig.class, TwoFactorVerificationService.class})
class MensajesConfiguracionSecurityTest {

    private static final String URL = "/api/configuracion/mensajes/SMS_PEDIDO_TERMINADO";

    @Autowired MockMvc mvc;
    @MockBean PlantillaMensajeService plantillaMensajeService;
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
        mvc.perform(get(URL)).andExpect(status().isForbidden());
        mvc.perform(put(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"activa\":false}"))
                .andExpect(status().isForbidden());
        mvc.perform(put(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"texto\":\"Hola\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post(URL + "/restaurar").with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(plantillaMensajeService);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminRecibe200() throws Exception {
        PlantillaMensaje porDefecto = PlantillaMensaje.porDefecto(TipoMensaje.SMS_PEDIDO_TERMINADO);
        when(plantillaMensajeService.obtener(7L, TipoMensaje.SMS_PEDIDO_TERMINADO)).thenReturn(porDefecto);
        PlantillaMensaje desactivada = PlantillaMensaje.porDefecto(TipoMensaje.SMS_PEDIDO_TERMINADO);
        desactivada.setActiva(false);
        when(plantillaMensajeService.cambiarActiva(eq(7L), eq(TipoMensaje.SMS_PEDIDO_TERMINADO), anyBoolean()))
                .thenReturn(desactivada);

        TenantContext.setCurrentTenant(7L);
        mvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("SMS_PEDIDO_TERMINADO"))
                .andExpect(jsonPath("$.activa").value(true));

        TenantContext.setCurrentTenant(7L);
        mvc.perform(put(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"activa\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activa").value(false));
        verify(plantillaMensajeService).cambiarActiva(7L, TipoMensaje.SMS_PEDIDO_TERMINADO, false);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminPuedeGuardarTextoYRestaurar() throws Exception {
        PlantillaMensaje personalizada = PlantillaMensaje.porDefecto(TipoMensaje.SMS_PEDIDO_TERMINADO);
        personalizada.setTexto("Hola");
        when(plantillaMensajeService.guardar(7L, TipoMensaje.SMS_PEDIDO_TERMINADO, null, "Hola")).thenReturn(personalizada);
        when(plantillaMensajeService.restaurarTexto(7L, TipoMensaje.SMS_PEDIDO_TERMINADO))
                .thenReturn(PlantillaMensaje.porDefecto(TipoMensaje.SMS_PEDIDO_TERMINADO));

        TenantContext.setCurrentTenant(7L);
        mvc.perform(put(URL).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"texto\":\"Hola\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("SMS_PEDIDO_TERMINADO"))
                .andExpect(jsonPath("$.marcadores[0]").value("cliente"))
                .andExpect(jsonPath("$.ejemplo.pedido").value("125"));

        TenantContext.setCurrentTenant(7L);
        mvc.perform(post(URL + "/restaurar").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipo").value("SMS_PEDIDO_TERMINADO"));
        verify(plantillaMensajeService).restaurarTexto(7L, TipoMensaje.SMS_PEDIDO_TERMINADO);
    }
}
