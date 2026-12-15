package com.bolsadeideas.springboot.app.apisms.d2fa;

import com.bolsadeideas.springboot.app.SecurityConfig;
import com.bolsadeideas.springboot.app.TwoFactorFilterRegistrationConfig;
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
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.Collections;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Flujo HTTP de la verificación en dos pasos con la SecurityConfig real. */
@WebMvcTest(controllers = TwoFactorController.class)
@Import({SecurityConfig.class, TwoFactorVerificationService.class, TwoFactorFilterRegistrationConfig.class,
        TwoFactorWebFlowTest.PaginaInicio.class})
class TwoFactorWebFlowTest {

    @RestController
    static class PaginaInicio {
        @GetMapping("/listar")
        String listar() {
            return "inicio";
        }
    }

    @Autowired MockMvc mvc;
    @Autowired FilterRegistrationBean<TwoFactorAuthenticationFilter> registroFiltro;
    @MockBean UserService userService;
    @MockBean UserRepository userRepository;
    @MockBean EmpresaRepository empresaRepository;
    @MockBean TwoFactorMessageService twoFactorMessageService;
    @MockBean IUploadFileService uploadFileService;

    @BeforeEach
    void preparar() {
        when(userService.findByUsername("ana")).thenReturn(usuario("ana", "ana@x.es", true, null));
        when(userService.findByUsername("beto")).thenReturn(usuario("beto", "beto@x.es", true, "222222"));
        when(userService.findByUsername("carla")).thenReturn(usuario("carla", "carla@x.es", false, null));
        when(userService.findByUsername("dani")).thenReturn(usuario("dani", null, true, null));
        when(twoFactorMessageService.generateVerificationCode())
                .thenReturn("111111", "222222", "333333", "444444", "555555", "666666");
    }

    private static User usuario(String username, String email, boolean dosPasos, String secret) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(email);
        u.setTwoFactorEnabled(dosPasos);
        u.setSecret(secret);
        return u;
    }

    /**
     * P-134 fase 2a: usuario (antiguo) con la sección Clientes, que es lo que le da el login real
     * (ROLE_USER + sus SECCION_*). Sin SECCION_CLIENTES_VER, /listar daría 403.
     */
    private static RequestPostProcessor conSesion(String username, String... autoridades) {
        String[] lista = autoridades.length > 0 ? autoridades : new String[]{"ROLE_USER", "SECCION_CLIENTES_VER"};
        return user(username).authorities(Arrays.stream(lista).map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList()));
    }

    private void exigeVerificacion(MockHttpSession sesion, String username) throws Exception {
        mvc.perform(get("/listar").session(sesion).with(conSesion(username)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/verify_2fa"));
    }

    private MvcResult enviarCodigo(MockHttpSession sesion, String username, String code) throws Exception {
        return mvc.perform(post("/verify_2fa").session(sesion).with(conSesion(username)).with(csrf()).param("code", code))
                .andReturn();
    }

    @Test
    void elCodigoSeValidaParaElUsuarioQueIniciaSesion() throws Exception {
        MockHttpSession sesionAna = new MockHttpSession();
        MockHttpSession sesionBeto = new MockHttpSession();
        exigeVerificacion(sesionAna, "ana");   // código 111111 para ana
        exigeVerificacion(sesionBeto, "beto"); // código 222222 para beto

        mvc.perform(post("/verify_2fa").session(sesionAna).with(conSesion("ana")).with(csrf())
                        .param("code", "222222").param("username", "beto"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/verify_2fa"));

        exigeVerificacion(sesionAna, "ana");
    }

    @Test
    void postSinSesionIniciadaNoDejaEstadoDeVerificacion() throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        mvc.perform(post("/verify_2fa").session(sesion).with(csrf())
                        .param("code", "222222").param("username", "beto"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        for (String nombre : Collections.list(sesion.getAttributeNames())) {
            assertFalse(nombre.startsWith("2FA"), nombre);
        }
        exigeVerificacion(sesion, "ana");
    }

    @Test
    void codigoCorrectoDaAccesoCambiaLaSesionYNoSeReutiliza() throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        exigeVerificacion(sesion, "ana");
        String idAntes = sesion.getId();

        MvcResult resultado = enviarCodigo(sesion, "ana", "111111");
        assertEquals("/listar", resultado.getResponse().getRedirectedUrl());
        assertNull(resultado.getResponse().getCookie("2FA_STATUS"));
        assertNotEquals(idAntes, sesion.getId());
        mvc.perform(get("/listar").session(sesion).with(conSesion("ana"))).andExpect(status().isOk());

        // Nuevo inicio de sesión: el código anterior ya no vale.
        MockHttpSession otra = new MockHttpSession();
        exigeVerificacion(otra, "ana");
        assertEquals("/verify_2fa", enviarCodigo(otra, "ana", "111111").getResponse().getRedirectedUrl());
        exigeVerificacion(otra, "ana");

        verify(userService, never()).save(any());
    }

    @Test
    void trasAgotarLosIntentosHayQueVolverAIniciarSesion() throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        exigeVerificacion(sesion, "ana");
        for (int i = 0; i < 4; i++) {
            assertEquals("/verify_2fa", enviarCodigo(sesion, "ana", "000000").getResponse().getRedirectedUrl());
        }
        assertEquals("/login?2fa=bloqueado", enviarCodigo(sesion, "ana", "000000").getResponse().getRedirectedUrl());
        assertTrue(sesion.isInvalid());
    }

    @Test
    void postSinCodigoNoProduceError() throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        exigeVerificacion(sesion, "ana");
        mvc.perform(post("/verify_2fa").session(sesion).with(conSesion("ana")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/verify_2fa"));
    }

    @Test
    void usuarioSinDosPasosEntraComoHastaAhora() throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        mvc.perform(get("/listar").session(sesion).with(conSesion("carla"))).andExpect(status().isOk());
        mvc.perform(post("/verify_2fa").session(sesion).with(conSesion("carla")).with(csrf()).param("code", "1"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/listar"));
        mvc.perform(post("/verify_2fa").session(sesion).with(conSesion("carla")).with(csrf()))
                .andExpect(status().is3xxRedirection());
        verify(twoFactorMessageService, never()).sendVerificationCode(any(), any(), any());
    }

    @Test
    void trasLaVerificacionCadaUnoVaASuPaginaDeEntrada() throws Exception {
        // P-134 fase 2a, criterio 10 (tras el 2FA): Taller a Trabajos, sin secciones a Mi perfil.
        MockHttpSession taller = new MockHttpSession();
        mvc.perform(post("/verify_2fa").session(taller).with(csrf())
                        .with(conSesion("carla", "ROLE_TALLER", "SECCION_TRABAJOS_VER", "SECCION_TRABAJOS_MODIFICAR")))
                .andExpect(redirectedUrl("/pedidos/listarPedidos"));
        MockHttpSession sinSecciones = new MockHttpSession();
        mvc.perform(post("/verify_2fa").session(sinSecciones).with(csrf()).with(conSesion("carla", "ROLE_CONTABLE")))
                .andExpect(redirectedUrl("/user/profile"));
        MockHttpSession admin = new MockHttpSession();
        mvc.perform(post("/verify_2fa").session(admin).with(csrf()).with(conSesion("carla", "ROLE_ADMIN")))
                .andExpect(redirectedUrl("/listar"));
    }

    @Test
    void soloLasRutasExactasDeVerificacionQuedanExentas() throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        exigeVerificacion(sesion, "ana");
        mvc.perform(get("/listar/verify_2fa").session(sesion).with(conSesion("ana")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/verify_2fa"));
        mvc.perform(get("/verify_2fa").session(sesion).with(conSesion("ana")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("intentosRestantes", 5))
                .andExpect(model().attribute("reenviosRestantes", 3));
    }

    @Test
    void usuarioSinCorreoVuelveAlLoginSinBucle() throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        mvc.perform(get("/listar").session(sesion).with(conSesion("dani")))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?2fa=sin-email"));
        assertTrue(sesion.isInvalid());
    }

    @Test
    void reenviarSustituyeElCodigoHastaElLimite() throws Exception {
        MockHttpSession sesion = new MockHttpSession();
        exigeVerificacion(sesion, "ana"); // 111111
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/verify_2fa/reenviar").session(sesion).with(conSesion("ana")).with(csrf()))
                    .andExpect(redirectedUrl("/verify_2fa"))
                    .andExpect(flash().attributeExists("info"));
        }
        mvc.perform(post("/verify_2fa/reenviar").session(sesion).with(conSesion("ana")).with(csrf()))
                .andExpect(redirectedUrl("/verify_2fa"))
                .andExpect(flash().attributeExists("error"));
        assertEquals("/verify_2fa", enviarCodigo(sesion, "ana", "111111").getResponse().getRedirectedUrl());
        assertEquals("/listar", enviarCodigo(sesion, "ana", "444444").getResponse().getRedirectedUrl());
    }

    @Test
    void elRegistroComoFiltroDeServletEstaDesactivado() {
        assertFalse(registroFiltro.isEnabled());
    }
}
