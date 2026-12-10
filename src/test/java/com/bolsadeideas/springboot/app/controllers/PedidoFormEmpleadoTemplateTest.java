package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dto.OpcionEmpleado;
import nz.net.ultraq.thymeleaf.LayoutDialect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.extras.java8time.dialect.Java8TimeDialect;
import org.thymeleaf.spring5.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-115 (frontend): el campo "Joyero asignado" de templates/pedido/pedidoform.html se pinta como un
 * único select {@code empleadoUsuarioId} a partir de {@code ${empleados}}: la opción vacía y el
 * histórico sin usuario llevan {@code value=""}, el histórico añade " (histórico)" y la opción
 * marcada sale con {@code selected}. Se renderiza solo el fragmento {@code campoEmpleado} (montar el
 * modelo completo del formulario es muy costoso); el resto se comprueba sobre el fuente.
 */
class PedidoFormEmpleadoTemplateTest {

    private static final String PLANTILLA = "pedido/pedidoform";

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

    private String renderCampo(List<OpcionEmpleado> empleados) {
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext, "GET", "/");
        WebContext ctx = new WebContext(request, new MockHttpServletResponse(), servletContext, new Locale("es", "ES"));
        ctx.setVariable("empleados", empleados);
        return motor.process(PLANTILLA, Set.of("campoEmpleado"), ctx).replaceAll("\\s+", " ");
    }

    private static String fuente() throws Exception {
        return new String(new ClassPathResource("templates/pedido/pedidoform.html").getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
    }

    private static List<String> opciones(String html) {
        Matcher m = Pattern.compile("<option[^>]*>[^<]*</option>").matcher(html);
        java.util.ArrayList<String> r = new java.util.ArrayList<>();
        while (m.find()) r.add(m.group());
        return r;
    }

    @Test
    void edicionConHistoricoSinUsuarioSeleccionado() {
        String html = renderCampo(List.of(
                new OpcionEmpleado(null, "Anselmo", true, true),
                new OpcionEmpleado(3L, "Ana López", false, false),
                new OpcionEmpleado(5L, "Luis Pérez", false, false)));

        assertTrue(html.contains("<label for=\"empleadoUsuarioId\">Joyero asignado</label>"), html);
        assertTrue(html.contains("id=\"empleadoUsuarioId\""), html);
        assertTrue(html.contains("name=\"empleadoUsuarioId\""), html);
        assertTrue(html.contains("Por defecto, el usuario en sesión"), html);

        List<String> ops = opciones(html);
        assertEquals(3, ops.size(), html);
        assertTrue(ops.get(0).contains("value=\"\""), ops.get(0));
        assertTrue(ops.get(0).contains("selected"), ops.get(0));
        assertTrue(ops.get(0).contains(">Anselmo (histórico)<"), ops.get(0));
        assertTrue(ops.get(1).contains("value=\"3\""), ops.get(1));
        assertFalse(ops.get(1).contains("selected"), ops.get(1));
        assertTrue(ops.get(1).contains(">Ana López<"), ops.get(1));
        assertFalse(ops.get(2).contains("selected"), ops.get(2));
        assertEquals(1, html.split("<option[^>]*\\sselected", -1).length - 1, "una sola opción seleccionada: " + html);
    }

    @Test
    void historicoConUsuarioBloqueadoConservaSuId() {
        String html = renderCampo(List.of(
                new OpcionEmpleado(9L, "Marta Ruiz", true, true),
                new OpcionEmpleado(3L, "Ana López", false, false)));
        List<String> ops = opciones(html);
        assertTrue(ops.get(0).contains("value=\"9\""), ops.get(0));
        assertTrue(ops.get(0).contains("selected"), ops.get(0));
        assertTrue(ops.get(0).contains(">Marta Ruiz (histórico)<"), ops.get(0));
    }

    @Test
    void altaConOpcionVaciaYUsuarioSeleccionado() {
        String html = renderCampo(List.of(
                new OpcionEmpleado(null, "— Selecciona joyero —", false, false),
                new OpcionEmpleado(3L, "Ana López", false, true),
                new OpcionEmpleado(5L, "Ana López (ana2)", false, false)));
        List<String> ops = opciones(html);
        assertEquals(3, ops.size(), html);
        assertTrue(ops.get(0).contains("value=\"\""), ops.get(0));
        assertFalse(ops.get(0).contains("selected"), ops.get(0));
        assertFalse(ops.get(0).contains("histórico"), ops.get(0));
        assertTrue(ops.get(1).contains("value=\"3\""), ops.get(1));
        assertTrue(ops.get(1).contains("selected"), ops.get(1));
        assertTrue(ops.get(2).contains(">Ana López (ana2)<"), ops.get(2));
    }

    @Test
    void elFuenteNoUsaAtributosRetiradosNiCampoEmpleadoDeTexto() throws Exception {
        String src = fuente();
        assertFalse(src.contains("empleadoLogueado"), "queda una referencia a empleadoLogueado");
        assertFalse(src.contains("name=\"empleado\""), "el formulario ya no envía el campo de texto 'empleado'");
        assertFalse(src.contains("${empleado}"), "el atributo de modelo 'empleado' ya no existe");
        assertEquals(1, src.split("id=\"empleadoUsuarioId\"", -1).length - 1, "id empleadoUsuarioId duplicado");
    }

    @Test
    void elGuardadoMuestraElErrorDelServidorConMostrarMensaje() throws Exception {
        String src = fuente();
        assertTrue(src.contains("resp400.error"), "el 400 debe leer 'error' de la respuesta JSON");
        assertTrue(src.contains("window.mostrarMensaje(titulo, cuerpo"), "el error de guardado debe mostrarse");
        assertFalse(Pattern.compile("(?m)^\\s*alert\\(").matcher(src).find(), "no se usa alert()");
    }
}
