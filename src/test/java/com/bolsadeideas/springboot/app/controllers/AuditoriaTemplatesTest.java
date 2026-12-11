package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.AuditoriaEvento;
import com.bolsadeideas.springboot.app.models.entity.CategoriaAuditoria;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.TipoEventoAuditoria;
import com.bolsadeideas.springboot.app.models.service.auditoria.AuditoriaEventoVista;
import com.bolsadeideas.springboot.app.models.service.auditoria.FiltroAuditoria;
import com.bolsadeideas.springboot.app.models.service.auditoria.OpcionUsuario;
import com.bolsadeideas.springboot.app.util.paginator.PageRender;
import nz.net.ultraq.thymeleaf.LayoutDialect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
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

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-120 (frontend): las pantallas de auditoría del taller y del superadministrador se pintan con el layout,
 * muestran la hora de Madrid, escapan el detalle de los cambios y no tienen acciones de editar ni borrar.
 * Sin contexto de Spring: motor Thymeleaf con los mismos dialectos que la aplicación.
 */
class AuditoriaTemplatesTest {

    private static final Locale ES = new Locale("es", "ES");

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

    private String render(String plantilla, Map<String, Object> modelo) {
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext, "GET", "/");
        WebContext ctx = new WebContext(request, new MockHttpServletResponse(), servletContext, ES);
        ctx.setVariable("_csrf", new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "token"));
        ctx.setVariables(modelo);
        return motor.process(plantilla, ctx).replaceAll("\\s+", " ");
    }

    // ------------------------------------------------------------------ datos

    /** Login correcto el 1 de julio de 2026 a las 08:00 UTC (10:00 en Madrid, horario de verano). */
    private static AuditoriaEventoVista loginOk() {
        return AuditoriaEventoVista.de(AuditoriaEvento.builder()
                .fecha(Instant.parse("2026-07-01T08:00:00Z"))
                .empresaId(1L).usuarioId(10L).username("ana").usuarioNombre("Ana López")
                .categoria(CategoriaAuditoria.ACCESO).tipo(TipoEventoAuditoria.LOGIN_OK)
                .ip("203.0.113.7")
                .userAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36")
                .build());
    }

    /** Modificación con un valor malicioso en el detalle: debe salir como texto. */
    private static AuditoriaEventoVista modificacionConScript() {
        return AuditoriaEventoVista.de(AuditoriaEvento.builder()
                .fecha(Instant.parse("2026-01-15T12:30:05Z"))
                .categoria(CategoriaAuditoria.ACCION).tipo(TipoEventoAuditoria.MODIFICACION)
                .detalle("{\"estado\":{\"antes\":\"Pendiente\",\"despues\":\"<script>alert(1)</script>\"}}")
                .build());
    }

    private static Empresa empresa(long id, String nombre) {
        Empresa e = new Empresa();
        e.setId(id);
        e.setNombre(nombre);
        return e;
    }

    private static Map<String, Object> modelo(String url, boolean superadmin, long total) {
        FiltroAuditoria filtro = new FiltroAuditoria();
        filtro.setDesde(LocalDate.of(2026, 1, 1));
        filtro.setHasta(LocalDate.of(2026, 7, 1));
        List<AuditoriaEventoVista> filas = new ArrayList<>(Arrays.asList(loginOk(), modificacionConScript()));
        Page<AuditoriaEventoVista> eventos = new PageImpl<>(filas, PageRequest.of(0, 50), total);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("titulo", superadmin ? "Auditoría de todos los talleres" : "Auditoría");
        m.put("filtro", filtro);
        m.put("eventos", eventos);
        m.put("page", new PageRender<>(url + "?desde=2026-01-01&hasta=2026-07-01", eventos));
        m.put("usuarios", Collections.singletonList(new OpcionUsuario(10L, "Ana López (ana)")));
        m.put("categorias", CategoriaAuditoria.values());
        m.put("tipos", TipoEventoAuditoria.values());
        m.put("rangoRecortado", false);
        m.put("maxDias", 366);
        m.put("superadmin", superadmin);
        if (superadmin) {
            m.put("empresas", Arrays.asList(empresa(1L, "Taller Uno"), empresa(2L, "Taller Dos")));
        }
        return m;
    }

    private static void assertSinAccionesDeEdicion(String html) {
        int inicio = html.indexOf("id=\"tablaAuditoria\"");
        assertTrue(inicio >= 0, "Tabla de eventos");
        String tabla = html.substring(inicio, html.indexOf("</table>", inicio));
        assertFalse(tabla.contains("fa-trash"), "Sin botones de borrar");
        assertFalse(tabla.contains("fa-edit") || tabla.contains("fa-pen"), "Sin botones de editar");
        assertFalse(tabla.contains("<form"), "Sin formularios de acción en la tabla");
        assertFalse(tabla.toLowerCase(ES).contains("eliminar") || tabla.toLowerCase(ES).contains("borrar"));
    }

    // ------------------------------------------------------------------ pantallas

    @Test
    void pantallaDelTallerMuestraHoraDeMadridDispositivoYSinAcciones() {
        String html = render("auditoria/listar", modelo("/auditoria", false, 2));

        assertTrue(html.contains("01/07/2026 10:00:00"), "Fecha y hora en Europe/Madrid (UTC+2 en verano)");
        assertTrue(html.contains("15/01/2026 13:30:05"), "Fecha y hora en Europe/Madrid (UTC+1 en invierno)");
        assertTrue(html.contains("Ana López (ana)"));
        assertTrue(html.contains("Desconocido"), "Usuario nulo");
        assertTrue(html.contains("Entrada correcta"));
        assertTrue(html.contains("203.0.113.7"));
        assertTrue(html.contains("Chrome · Windows"), "Dispositivo legible");
        assertTrue(html.contains("action=\"/auditoria\""), "Filtros por GET a /auditoria");
        assertTrue(html.contains("name=\"usuarioId\""));
        assertTrue(html.contains("value=\"2026-01-01\""), "Desde en formato ISO");
        assertFalse(html.contains("name=\"empresaId\""), "El taller no filtra por empresa");
        assertFalse(html.contains("name=\"sinEmpresa\""));
        assertTrue(html.contains("href=\"/users\""), "Acceso rápido a Usuarios");
        assertSinAccionesDeEdicion(html);
        assertFalse(html.contains("class=\"pagination\""), "Con una página no hay paginador");
    }

    @Test
    void detalleDeCambiosSeEscapa() {
        String html = render("auditoria/listar", modelo("/auditoria", false, 2));

        assertTrue(html.contains("Ver cambios"));
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"), "El valor sale como texto");
        assertFalse(html.contains("<script>alert(1)</script>"), "Nunca sin escapar");
        assertTrue(html.contains("Pendiente"));
        assertEquals(1, html.split("<details", -1).length - 1, "Ver cambios solo en la fila con detalle");
    }

    @Test
    void pantallaDeSuperadministradorFiltraPorTallerYMuestraSinEmpresa() {
        String html = render("superadmin/auditoria", modelo("/superadmin/auditoria", true, 2));

        assertTrue(html.contains("Auditoría de todos los talleres"));
        assertTrue(html.contains("action=\"/superadmin/auditoria\""));
        assertTrue(html.contains("name=\"empresaId\""));
        assertTrue(html.contains("name=\"sinEmpresa\""));
        assertTrue(html.contains(">Taller Uno<"), "Nombre del taller en la fila y en el filtro");
        assertTrue(html.contains(">Sin empresa<"), "Evento sin empresa");
        assertTrue(html.contains("01/07/2026 10:00:00"));
        assertTrue(html.contains("href=\"/superadmin/empresas\""), "Acceso rápido a Empresas");
        assertSinAccionesDeEdicion(html);
    }

    @Test
    void variasPaginasPintanUnSoloPaginadorConLosFiltros() {
        String html = render("auditoria/listar", modelo("/auditoria", false, 120));

        assertEquals(1, html.split("class=\"pagination\"", -1).length - 1, "Una sola paginación");
        assertTrue(html.contains("auditoria-paginador d-flex justify-content-end"), "Alineada a la derecha");
        assertTrue(html.contains("href=\"/auditoria?desde=2026-01-01&amp;hasta=2026-07-01&amp;page=1\""),
                "La página 2 conserva los filtros");
        int id = html.indexOf("id=\"tablaAuditoria\"");
        String etiqueta = html.substring(html.lastIndexOf("<table", id), html.indexOf(">", id));
        assertFalse(etiqueta.contains("data-dt="), "Sin DataTables: pagina el servidor");
    }

    @Test
    void sinEventosMuestraAvisoYRangoRecortadoAvisa() {
        Map<String, Object> m = modelo("/auditoria", false, 0);
        Page<AuditoriaEventoVista> vacia = new PageImpl<>(Collections.emptyList(), PageRequest.of(0, 50), 0);
        m.put("eventos", vacia);
        m.put("page", new PageRender<>("/auditoria", vacia));
        m.put("rangoRecortado", true);
        String html = render("auditoria/listar", m);

        assertTrue(html.contains("No hay eventos con estos filtros."));
        assertFalse(html.contains("id=\"tablaAuditoria\""));
        assertTrue(html.contains("como máximo 366 días"));
        assertTrue(html.contains("collapse show"), "Con el rango recortado los filtros se muestran abiertos");
    }

    @Test
    void loginMuestraElAvisoDeRgpd() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("accessMode", "company");
        String html = render("login", m);

        assertTrue(html.contains("Por seguridad, se registran los accesos y la actividad en la aplicación "
                + "(fecha, hora, dirección IP y navegador). Más información: el administrador de tu taller."));
    }
}
