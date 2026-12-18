package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.entity.UserStatus;
import com.bolsadeideas.springboot.app.util.paginator.PageRender;
import nz.net.ultraq.thymeleaf.LayoutDialect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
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
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-145 (frontend): la lista de usuarios pinta el estado (Activo / Pendiente de activación) y, solo en las
 * filas PENDIENTE y solo para el administrador, los botones "Reenviar enlace de activación" y
 * "Copiar enlace de activación". El alta muestra el mensaje real del servidor.
 * Sin contexto de Spring: motor Thymeleaf con los mismos dialectos que la aplicación.
 */
class UserListTemplateTest {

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

    private String render(Map<String, Object> modelo) {
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext, "GET", "/users");
        WebContext ctx = new WebContext(request, new MockHttpServletResponse(), servletContext, new Locale("es", "ES"));
        ctx.setVariable("_csrf", new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "token"));
        ctx.setVariables(modelo);
        return motor.process("user/list_users", ctx).replaceAll("\\s+", " ");
    }

    private static User usuario(long id, String username, UserStatus status, boolean active) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setEmail(username + "@taller.test");
        u.setNombre("Nombre" + id);
        u.setApellido("Apellido" + id);
        u.setStatus(status);
        u.setActive(active);
        Role r = new Role();
        r.setId(2L);
        r.setNombre("ROLE_USER");
        u.getRoles().add(r);
        return u;
    }

    private static Map<String, Object> modelo(boolean isAdmin, int totalUsuarios) {
        List<User> lista = Arrays.asList(
                usuario(10L, "activo", UserStatus.ACTIVO, true),
                usuario(11L, "pendiente", UserStatus.PENDIENTE_ACTIVACION, false));
        Map<String, Object> m = new HashMap<>();
        m.put("users", lista);
        m.put("titulo", "Lista de Usuarios");
        m.put("isAdmin", isAdmin);
        m.put("isSuperAdmin", false);
        // P-134 fase 2c: el controlador marca las filas editables (todas para el Administrador)
        m.put("editables", isAdmin ? new java.util.HashSet<>(Arrays.asList(10L, 11L)) : new java.util.HashSet<Long>());
        m.put("page", new PageRender<>("/users",
                new PageImpl<>(lista, PageRequest.of(0, 6), totalUsuarios)));
        return m;
    }

    /** Devuelve el HTML de la fila cuyo primer td es el id indicado. */
    private static String fila(String html, long id) {
        Matcher m = Pattern.compile("<tr> <td>" + id + "</td>(.*?)</tr>").matcher(html);
        assertTrue(m.find(), "No se encuentra la fila del usuario " + id);
        return m.group(1);
    }

    @Test
    void pintaEstadoYBotonesDeActivacionSoloEnLaFilaPendienteParaElAdmin() {
        String html = render(modelo(true, 2));

        assertTrue(html.contains("<th scope=\"col\">Estado</th>"));
        String activo = fila(html, 10L);
        String pendiente = fila(html, 11L);

        assertTrue(activo.contains("badge badge-success usuario-estado\">Activo<"));
        assertFalse(activo.contains("Pendiente de activación"));
        assertFalse(activo.contains("js-reenviar-activacion"));
        assertFalse(activo.contains("js-copiar-activacion"));

        assertTrue(pendiente.contains("badge badge-warning usuario-estado\">Pendiente de activación<"));
        assertTrue(pendiente.contains("js-reenviar-activacion"));
        assertTrue(pendiente.contains("js-copiar-activacion"));
        assertTrue(pendiente.contains("data-user-id=\"11\""));
        assertTrue(pendiente.contains("title=\"Reenviar enlace de activación\" aria-label=\"Reenviar enlace de activación\""));
        assertTrue(pendiente.contains("title=\"Copiar enlace de activación\" aria-label=\"Copiar enlace de activación\""));
        assertTrue(pendiente.contains("fa-paper-plane"));
        assertTrue(pendiente.contains("fa-link"));
    }

    /** P-134: el badge de rol pinta el nombre visible (sin etiqueta, el código sin ROLE_) y el código en el title. */
    @Test
    void badgeDeRolConNombreVisible() {
        String activo = fila(render(modelo(true, 2)), 10L);
        assertTrue(activo.contains("class=\"badge badge-info mr-1\" title=\"ROLE_USER\">USER</span>"), activo);
    }

    @Test
    void sinAdminNoHayBotonesDeActivacion() {
        String html = render(modelo(false, 2));
        assertTrue(fila(html, 11L).contains("Pendiente de activación"));
        assertFalse(html.contains("data-user-id=\"11\""));
        assertFalse(html.contains("class=\"btn btn-outline-success btn-sm usuario-accion js-reenviar-activacion\""));
    }

    /** P-134 fase 2c: «Editar usuario» y las acciones de activación salen solo en las filas editables. */
    @Test
    void editarUsuarioSoloEnLasFilasEditables() {
        Map<String, Object> m = modelo(false, 2);
        m.put("editables", new java.util.HashSet<>(Arrays.asList(11L)));
        String html = render(m);
        assertFalse(fila(html, 10L).contains("title=\"Editar usuario\""));
        assertTrue(fila(html, 11L).contains("title=\"Editar usuario\""));
        assertTrue(fila(html, 11L).contains("/user/profile?userId=11"));
        assertTrue(fila(html, 11L).contains("js-reenviar-activacion"));
    }

    @Test
    void sinFilasEditablesNoHayBotonEditar() {
        String html = render(modelo(false, 2));
        assertFalse(html.contains("title=\"Editar usuario\""));
    }

    @Test
    void aspectoComunUnaSolaPaginacionYAccionesQueNoSeOcultan() {
        String html = render(modelo(true, 2));
        assertTrue(html.contains("data-dt-paging=\"false\""));
        assertFalse(html.contains("id=\"tablaUsuarios\"") && html.matches(".*id=\"tablaUsuarios\"[^>]*data-dt-control.*"));
        assertTrue(html.contains("<th scope=\"col\" class=\"all\" data-priority=\"1\">Acciones</th>"));
        assertFalse(html.contains("ul class=\"pagination\""), "con una sola página no hay paginador");
        assertFalse(html.contains("confirm('"), "nada de confirm(): se usa mostrarConfirmacion");
        assertTrue(html.contains("btn btn-outline-danger btn-sm usuario-accion"));

        String conPaginas = render(modelo(true, 14));
        Matcher m = Pattern.compile("<ul class=\"pagination\">").matcher(conPaginas);
        int n = 0;
        while (m.find()) n++;
        assertEquals(1, n, "una sola paginación");
        assertTrue(conPaginas.contains("usuarios-paginador d-flex justify-content-end"));
    }

    @Test
    void scriptsDeListaYAltaSinAlertNiConfirmYConMensajesDelServidor() throws Exception {
        String lista = fuente("templates/user/list_users.html");
        assertTrue(lista.contains("/reenviar-activacion"));
        assertTrue(lista.contains("/enlace-activacion"));
        assertTrue(lista.contains("navigator.clipboard"));
        assertTrue(lista.contains("campoEnlaceActivacion"));
        assertTrue(lista.contains("$(document).on('click', '.js-copiar-activacion'"));
        assertFalse(lista.contains("localStorage"));
        assertFalse(lista.contains("console."));
        assertFalse(lista.contains("alert("));
        assertFalse(lista.contains("confirm("));

        String alta = fuente("templates/user/create_user_with_role.html");
        assertTrue(alta.contains("datos.emailEnviado === false"));
        assertTrue(alta.contains("datos.motivo"));
        assertTrue(alta.contains("Sesión caducada, vuelve a iniciar sesión."));
        assertTrue(alta.contains("$(document).on('submit', '#formCrearUsuario'"));
        assertFalse(alta.contains("Usuario guardado en estado PENDIENTE"), "texto fijo eliminado");
        assertFalse(alta.contains("window.addEventListener('load'"), "no depende de load (navegación AJAX)");
        assertFalse(alta.contains("alert("));
        // "Fallo de conexión" solo en el rechazo de fetch (sin respuesta)
        assertEquals(1, alta.split("Fallo de conexión", -1).length - 1);
    }

    private static String fuente(String ruta) throws Exception {
        return new String(new ClassPathResource(ruta).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }
}
