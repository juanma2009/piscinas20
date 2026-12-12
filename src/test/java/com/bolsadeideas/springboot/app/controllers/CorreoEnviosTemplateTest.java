package com.bolsadeideas.springboot.app.controllers;

import nz.net.ultraq.thymeleaf.LayoutDialect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.extras.java8time.dialect.Java8TimeDialect;
import org.thymeleaf.spring5.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-145 1b (frontend): avisos flash comunes en el listado de citas (el backend deja un "warning" si el correo de
 * la cita falla) y pantalla "Envíos de correo" que pinta GET /api/correo/envios. Sin contexto de Spring.
 */
class CorreoEnviosTemplateTest {

    private SpringTemplateEngine motor;
    private MockServletContext servletContext;

    @BeforeEach
    void preparar() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setTemplateMode(TemplateMode.HTML);
        resolver.setCharacterEncoding("UTF-8");
        resolver.setCacheable(false);
        motor = new SpringTemplateEngine();
        motor.setTemplateResolver(resolver);
        motor.addDialect(new LayoutDialect());
        motor.addDialect(new Java8TimeDialect());
        servletContext = new MockServletContext();
    }

    private String render(String plantilla, String ruta, Map<String, Object> modelo) {
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext, "GET", ruta);
        WebContext ctx = new WebContext(request, new MockHttpServletResponse(), servletContext, new Locale("es", "ES"));
        ctx.setVariable("_csrf", new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "token"));
        ctx.setVariables(modelo);
        return motor.process(plantilla, ctx).replaceAll("\\s+", " ");
    }

    private static Map<String, Object> modeloCitas() {
        Map<String, Object> m = new HashMap<>();
        m.put("titulo", "Listado de citas");
        m.put("citas", Collections.emptyList());
        m.put("clientes", Collections.emptyList());
        m.put("tipos", Collections.emptyList());
        m.put("estados", Collections.emptyList());
        return m;
    }

    @Test
    void listadoDeCitasMuestraWarningYSuccessEscapados() {
        Map<String, Object> m = modeloCitas();
        m.put("success", "Cita programada con éxito!");
        m.put("warning", "La cita se ha guardado, pero el email de confirmación no se pudo enviar. <b>x</b>");
        String html = render("citas/listar", "/citas/listar", m);

        assertTrue(html.contains("class=\"alert alert-warning alert-dismissible fade show\" role=\"alert\""));
        assertTrue(html.contains("el email de confirmación no se pudo enviar. &lt;b&gt;x&lt;/b&gt;"), "texto escapado");
        assertFalse(html.contains("<b>x</b>"));
        assertTrue(html.contains("class=\"alert alert-success alert-dismissible fade show\" role=\"status\""));
        assertTrue(html.contains("Cita programada con éxito!"));
        assertTrue(html.indexOf("alert-warning") < html.indexOf("alert-success"), "el aviso va antes que el éxito");
    }

    @Test
    void listadoDeCitasMuestraErrorYNadaSiNoHayAvisos() {
        Map<String, Object> m = modeloCitas();
        m.put("error", "La cita no existe en la base de datos");
        String html = render("citas/listar", "/citas/listar", m);
        assertTrue(html.contains("alert alert-danger alert-dismissible"));
        assertTrue(html.contains("La cita no existe en la base de datos"));

        String limpio = render("citas/listar", "/citas/listar", modeloCitas());
        assertFalse(limpio.contains("avisos-flash"));
        assertFalse(limpio.contains("alert-warning"));
    }

    @Test
    void pantallaDeEnviosConAspectoComunYTablaVacia() {
        String html = render("correo/envios", "/correo/envios", Collections.singletonMap("titulo", "Envíos de correo"));
        assertTrue(html.contains("Envíos de correo"));
        assertTrue(html.contains("id=\"correoEnviosTabla\" class=\"table table-striped table-bordered datatable correo-envios-tabla w-100\""));
        assertFalse(html.contains("data-dt=\"auto\""), "la tabla la pinta el JS, sin DataTables automático");
        assertTrue(html.contains("<thead class=\"table-dark\">"));
        assertTrue(html.contains("<th scope=\"col\">Resultado</th>"));
        assertTrue(html.contains("class=\"toolbar d-none d-md-flex\""));
        assertTrue(html.contains("id=\"correoEnviosActualizar\""));
        assertTrue(html.contains("href=\"/configuracion\""));
        assertTrue(html.contains("correo-envios-paginador d-flex justify-content-end"));
        assertEquals(1, html.split("class=\"pagination\"", -1).length - 1, "una sola paginación");
    }

    @Test
    void scriptDeEnviosLlamaALaApiConBadgesYSinInyectarHtml() throws Exception {
        String js = fuente("templates/correo/envios.html");
        assertTrue(js.contains("'/api/correo/envios?page='"));
        assertTrue(js.contains("ENVIADO: { clase: 'badge-success'"));
        assertTrue(js.contains("ERROR: { clase: 'badge-danger'"));
        assertTrue(js.contains("SIN_CONFIGURAR: { clase: 'badge-warning'"));
        assertTrue(js.contains("Sesión caducada, vuelve a iniciar sesión."));
        assertTrue(js.contains("r.datos.message"), "muestra el message del 403");
        assertTrue(js.contains("$(document).on('click', '.js-correo-envios-pagina'"), "delegación (navegación AJAX)");
        assertTrue(js.contains("window.__correoEnviosInit"));
        assertFalse(js.contains("alert("));
        assertFalse(js.contains("confirm("));
        assertFalse(js.contains("console."));
        // Los datos del servidor se escriben con textContent, nunca concatenados en innerHTML.
        assertFalse(js.matches("(?s).*innerHTML\\s*=(?!\\s*'';).*"), "innerHTML solo para vaciar");
    }

    private static String fuente(String ruta) throws Exception {
        return new String(new ClassPathResource(ruta).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }
}
