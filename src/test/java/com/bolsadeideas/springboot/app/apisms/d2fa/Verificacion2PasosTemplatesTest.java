package com.bolsadeideas.springboot.app.apisms.d2fa;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.TwoFactorFilterRegistrationConfig;
import com.bolsadeideas.springboot.app.controllers.LoginController;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.models.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Plantillas de la verificación en dos pasos y avisos de la pantalla de acceso. */
@WebMvcTest(controllers = {TwoFactorController.class, LoginController.class})
@Import({SecurityConfig.class, TwoFactorVerificationService.class, TwoFactorFilterRegistrationConfig.class,
        Verificacion2PasosTemplatesTest.PaginaInicio.class})
class Verificacion2PasosTemplatesTest {

    @RestController
    static class PaginaInicio {
        @GetMapping("/listar")
        String listar() {
            return "inicio";
        }
    }

    @Autowired MockMvc mvc;
    @MockBean UserService userService;
    @MockBean UserRepository userRepository;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

    @BeforeEach
    void preparar() {
        User ana = new User();
        ana.setUsername("ana");
        ana.setEmail("ana@x.es");
        ana.setTwoFactorEnabled(true);
        when(userService.findByUsername("ana")).thenReturn(ana);
        when(userService.findByUsernameisActive(any())).thenReturn(true);
        when(twoFactorMessageService.generateVerificationCode())
                .thenReturn("111111", "222222", "333333", "444444", "555555");
    }

    private MockHttpSession sesionPendiente() throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        mvc.perform(get("/listar").session(sesion).with(user("ana")))
                .andExpect(redirectedUrl("/verify_2fa"));
        return sesion;
    }

    /** Etiqueta de apertura del elemento con ese id, o {@code null}. */
    private static String etiqueta(String html, String id) {
        Matcher m = Pattern.compile("<[a-zA-Z]+[^>]*\\sid=\"" + Pattern.quote(id) + "\"[^>]*>").matcher(html);
        return m.find() ? m.group() : null;
    }

    /** Texto (sin etiquetas, espacios normalizados) del elemento con ese id, o {@code null}. */
    private static String texto(String html, String id) {
        Matcher m = Pattern.compile("\\sid=\"" + Pattern.quote(id) + "\"[^>]*>(.*?)</(div|strong|span)>",
                Pattern.DOTALL).matcher(html);
        return m.find() ? m.group(1).replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim() : null;
    }

    private static String atributo(String etiqueta, String nombre) {
        Matcher m = Pattern.compile("\\s" + Pattern.quote(nombre) + "=\"([^\"]*)\"").matcher(etiqueta);
        return m.find() ? m.group(1) : null;
    }

    private static String formulario(String html, String id) {
        int inicio = html.indexOf("id=\"" + id + "\"");
        assertTrue(inicio >= 0, "falta el formulario " + id);
        return html.substring(inicio, html.indexOf("</form>", inicio));
    }

    private static int veces(String html, String trozo) {
        int n = 0;
        for (int i = html.indexOf(trozo); i >= 0; i = html.indexOf(trozo, i + 1)) {
            n++;
        }
        return n;
    }

    private String pantallaVerificacion(MockHttpSession sesion) throws Exception {
        return mvc.perform(get("/verify_2fa").session(sesion).with(user("ana")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void pantallaDeVerificacionMuestraCampoYDatos() throws Exception {
        String html = pantallaVerificacion(sesionPendiente());

        assertFalse(html.contains("name=\"username\""));
        String verificar = formulario(html, "form-verificar-codigo");
        assertTrue(verificar.contains("name=\"_csrf\""));
        String codigo = etiqueta(html, "code");
        assertNotNull(codigo);
        assertEquals("code", atributo(codigo, "name"));
        assertEquals("one-time-code", atributo(codigo, "autocomplete"));
        assertEquals("numeric", atributo(codigo, "inputmode"));
        assertEquals("6", atributo(codigo, "maxlength"));
        assertEquals("\\d{6}", atributo(codigo, "pattern"));

        assertEquals("5", texto(html, "intentos-restantes"));
        assertEquals("3", texto(html, "reenvios-restantes"));
        assertFalse(texto(html, "caducidad-minutos").isEmpty());
        assertEquals(1, veces(html, "id=\"code\""));
    }

    @Test
    void formularioDeReenvioLlevaTokenYSeDesactivaSinReenvios() throws Exception {
        MockHttpSession sesion = sesionPendiente();
        String html = pantallaVerificacion(sesion);
        String form = etiqueta(html, "form-reenviar-codigo");
        assertNotNull(form);
        assertEquals("post", atributo(form, "method"));
        assertTrue(atributo(form, "action").endsWith("/verify_2fa/reenviar"));
        assertTrue(formulario(html, "form-reenviar-codigo").contains("name=\"_csrf\""));
        assertNull(atributo(etiqueta(html, "btn-reenviar-codigo"), "disabled"));

        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/verify_2fa/reenviar").session(sesion).with(user("ana")).with(csrf()))
                    .andExpect(redirectedUrl("/verify_2fa"));
        }
        html = pantallaVerificacion(sesion);
        assertEquals("0", texto(html, "reenvios-restantes"));
        assertNotNull(atributo(etiqueta(html, "btn-reenviar-codigo"), "disabled"));
    }

    @Test
    void avisosFlashSeMuestran() throws Exception {
        MockHttpSession sesion = sesionPendiente();
        String html = mvc.perform(get("/verify_2fa").session(sesion).with(user("ana"))
                        .flashAttr("error", "Mensaje de error").flashAttr("info", "Mensaje informativo"))
                .andReturn().getResponse().getContentAsString();
        assertEquals("Mensaje de error", texto(html, "verificacion-error"));
        assertEquals("Mensaje informativo", texto(html, "verificacion-info"));

        String sinAvisos = pantallaVerificacion(sesion);
        assertNull(etiqueta(sinAvisos, "verificacion-error"));
        assertNull(etiqueta(sinAvisos, "verificacion-info"));
    }

    private String login(String query) throws Exception {
        return mvc.perform(get("/login" + query))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void pantallaDeAccesoMuestraElAvisoDeCadaMotivo() throws Exception {
        assertEquals("El código ha caducado. Vuelve a iniciar sesión.",
                texto(login("?2fa=caducado"), "aviso-2fa-caducado"));
        assertEquals("Demasiados intentos. Vuelve a iniciar sesión.",
                texto(login("?2fa=bloqueado"), "aviso-2fa-bloqueado"));
        assertEquals("Tu usuario no tiene email para recibir el código. Avisa al administrador.",
                texto(login("?2fa=sin-email"), "aviso-2fa-sin-email"));
        assertEquals("No se pudo enviar el código. Inténtalo de nuevo.",
                texto(login("?2fa=error-envio"), "aviso-2fa-error-envio"));
        assertEquals(1, veces(login("?2fa=caducado"), "id=\"aviso-2fa"));
    }

    @Test
    void pantallaDeAccesoConservaSusMensajes() throws Exception {
        assertEquals(0, veces(login(""), "id=\"aviso-2fa"));
        assertEquals(0, veces(login("?2fa=otro"), "id=\"aviso-2fa"));
        assertNotNull(etiqueta(login("?error=true"), "error-message"));
        assertTrue(login("?pending").contains("Empresa registrada"));
        assertTrue(login("?disabled").contains("Tu usuario ha sido desactivado"));
    }
}
