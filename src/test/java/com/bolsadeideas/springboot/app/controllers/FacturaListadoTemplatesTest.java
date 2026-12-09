package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import com.bolsadeideas.springboot.app.models.entity.ItemFactura;
import com.bolsadeideas.springboot.app.util.paginator.PageRender;
import nz.net.ultraq.thymeleaf.LayoutDialect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.extras.java8time.dialect.Java8TimeDialect;
import org.thymeleaf.spring5.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.templateresolver.StringTemplateResolver;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-133 (frontend): los listados de facturas pintan la celda Total (total a pagar) y las acciones
 * en todas las filas, también con una factura antigua de total guardado null; y la pantalla de la
 * factura en modo vista muestra base imponible, retención redondeada y total a pagar.
 * Sin contexto de Spring: motor Thymeleaf con los mismos dialectos que la aplicación.
 */
class FacturaListadoTemplatesTest {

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

    private static Cliente cliente() {
        Cliente c = new Cliente();
        c.setId(1L);
        c.setNombre("Ana");
        c.setApellido("López");
        return c;
    }

    /** Factura antigua: total guardado null; base 100 (línea con snapshot), IVA 21 €, IRPF 15 % → 106,00. */
    private static Factura facturaSinTotalGuardado() {
        Factura f = new Factura();
        f.setId(7L);
        f.setNfactura("F-2026-0007");
        f.setCliente(cliente());
        f.setDfechaAlbaran("01/12/2026");
        f.setTipoPedido("Reparación");
        ItemFactura linea = new ItemFactura();
        linea.setCantidad(1);
        linea.setPrecioEmitido(100.0);
        f.addItemFactura(linea);
        f.setIva(21.0);
        f.setIvaTotal(21.0);
        f.setRetencionIrpf(15.0);
        f.setTotal(null);
        return f;
    }

    /** Factura sin líneas cargadas pero con total guardado 121,0. */
    private static Factura facturaConTotalGuardado() {
        Factura f = new Factura();
        f.setId(8L);
        f.setNfactura("F-2026-0008");
        f.setCliente(cliente());
        f.setDfechaAlbaran("02/12/2026");
        f.setTipoPedido("Venta");
        f.setTotal(121.0);
        return f;
    }

    private static Map<String, Object> modeloListado(String titulo, String url) {
        return modeloListado(titulo, url, 2);
    }

    /** {@code totalFacturas} es el total en BD: con más de 10 hay varias páginas del servidor. */
    private static Map<String, Object> modeloListado(String titulo, String url, long totalFacturas) {
        List<Factura> facturas = Arrays.asList(facturaSinTotalGuardado(), facturaConTotalGuardado());
        Page<Factura> page = new PageImpl<>(facturas, PageRequest.of(0, 10), totalFacturas);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("titulo", titulo);
        m.put("facturas", page);
        m.put("page", new PageRender<>(url, page));
        m.put("clientes", Collections.singletonList(cliente()));
        m.put("tipos", Arrays.asList("Reparación", "Venta"));
        return m;
    }

    // ------------------------------------------------------------------ listados

    @Test
    void listadoSinContabilizarPintaTotalYAccionesEnTodasLasFilas() {
        String html = render("factura/listarFactura",
                modeloListado("Listado de Facturas Sin Contabilizar", "/facturas/listarFacturasSinContabilizar"));

        assertTrue(html.contains("F-2026-0007"));
        assertTrue(html.contains("F-2026-0008"));
        assertTrue(html.contains("106,00 €"), "Total a pagar calculado de la factura con total null");
        assertTrue(html.contains("121,00 €"), "Total guardado de la factura sin líneas");
        for (long id : new long[]{7L, 8L}) {
            assertTrue(html.contains("href=\"/facturas/ver/" + id + "\""), "Acción Ver de la factura " + id);
            assertTrue(html.contains("formaction=\"/facturas/contabilizar/" + id + "\""), "Acción Enviar al gestor de la factura " + id);
        }
    }

    @Test
    void listadoContabilizadasPintaTotalYAccionesEnTodasLasFilas() {
        String html = render("factura/listarFacturaCon",
                modeloListado("Listado de Facturas Contabilizadas", "/facturas/listarFacturasContabilizadas"));

        assertTrue(html.contains("106,00 €"));
        assertTrue(html.contains("121,00 €"));
        for (long id : new long[]{7L, 8L}) {
            assertTrue(html.contains("href=\"/facturas/ver/" + id + "\""), "Acción Ver de la factura " + id);
            assertTrue(html.contains("action=\"/facturas/reenviar-gestor/" + id + "\""), "Acción Reenviar de la factura " + id);
        }
    }

    // ------------------------------------------------------------------ paginación, casillas y acciones (P-20261209-1)

    private static final String SIN_CONTABILIZAR = "/facturas/listarFacturasSinContabilizar";
    private static final String CONTABILIZADAS = "/facturas/listarFacturasContabilizadas";

    private static String etiquetaTabla(String html, String id) {
        Matcher m = Pattern.compile("<table [^>]*id=\"" + id + "\"[^>]*>").matcher(html);
        assertTrue(m.find(), "Tabla #" + id);
        return m.group();
    }

    /** El paginador del servidor va dentro del contenedor alineado a la derecha y es el único. */
    private static void assertPaginadorDerecha(String html, String url) {
        assertTrue(Pattern.compile("<div class=\"factura-paginador d-flex justify-content-end[^\"]*\">\\s*<nav[^>]*>\\s*<ul class=\"pagination\">")
                .matcher(html).find(), "Paginador del servidor dentro del contenedor alineado a la derecha");
        assertEquals(1, html.split("class=\"pagination\"", -1).length - 1, "Una sola paginación");
        assertTrue(html.contains("href=\"" + url + "?page=1\""),
                "Enlace a la página 2 del servidor");
    }

    @Test
    void listadoSinContabilizarTieneCasillasEnCadaFilaDentroDelFormulario() {
        String html = render("factura/listarFactura", modeloListado("Sin contabilizar", SIN_CONTABILIZAR));

        assertTrue(html.contains("id=\"seleccionarTodas\""), "Casilla Seleccionar todas");
        int inicioForm = html.indexOf("<form id=\"formEnviarGestor\"");
        int finForm = html.indexOf("</form>", inicioForm);
        assertTrue(inicioForm >= 0 && finForm > inicioForm, "Formulario formEnviarGestor");
        String form = html.substring(inicioForm, finForm);
        for (long id : new long[]{7L, 8L}) {
            assertTrue(form.contains("<input type=\"checkbox\" name=\"facturaIds\" value=\"" + id + "\""),
                    "Casilla facturaIds de la factura " + id + " dentro del formulario");
        }
        assertEquals(2, form.split("name=\"facturaIds\"", -1).length - 1, "Una casilla por fila");
        // La columna de casillas y la de acciones no se ocultan nunca con Responsive.
        assertTrue(html.contains("<th class=\"all text-center\" data-priority=\"1\"><input type=\"checkbox\" id=\"seleccionarTodas\""));
        assertTrue(html.contains("<th class=\"all text-center\" data-priority=\"1\">Acciones</th>"));
    }

    @Test
    void listadoSinContabilizarUsaSoloLaPaginacionDelServidorALaDerecha() {
        String tabla = etiquetaTabla(render("factura/listarFactura", modeloListado("Sin contabilizar", SIN_CONTABILIZAR)), "tablaFacturas");
        assertFalse(tabla.contains("data-dt-control"), "La columna de casillas no debe ser la de control de Responsive");
        assertTrue(tabla.contains("data-dt-paging=\"false\""), "Sin paginación de DataTables");

        assertPaginadorDerecha(render("factura/listarFactura", modeloListado("Sin contabilizar", SIN_CONTABILIZAR, 25)), SIN_CONTABILIZAR);
        // Con una sola página no se pinta ningún paginador.
        assertFalse(render("factura/listarFactura", modeloListado("Sin contabilizar", SIN_CONTABILIZAR)).contains("class=\"pagination\""));
    }

    @Test
    void listadoContabilizadasUsaSoloLaPaginacionDelServidorALaDerecha() {
        String tabla = etiquetaTabla(render("factura/listarFacturaCon", modeloListado("Contabilizadas", CONTABILIZADAS)), "tablaFacturasContabilizadas");
        assertTrue(tabla.contains("data-dt-paging=\"false\""), "Sin paginación de DataTables");

        assertPaginadorDerecha(render("factura/listarFacturaCon", modeloListado("Contabilizadas", CONTABILIZADAS, 25)), CONTABILIZADAS);
        assertFalse(render("factura/listarFacturaCon", modeloListado("Contabilizadas", CONTABILIZADAS)).contains("class=\"pagination\""));
    }

    @Test
    void accionesConElMismoEstiloEnLosDosListados() {
        String sin = render("factura/listarFactura", modeloListado("Sin contabilizar", SIN_CONTABILIZAR));
        String con = render("factura/listarFacturaCon", modeloListado("Contabilizadas", CONTABILIZADAS));
        assertFalse(sin.contains("btn-link"), "Sin contabilizar ya no usa btn-link");
        for (String html : new String[]{sin, con}) {
            assertEquals(2, html.split("class=\"btn btn-outline-primary btn-sm factura-accion\"", -1).length - 1, "Ver en cada fila");
            assertEquals(2, html.split("class=\"btn btn-outline-success btn-sm factura-accion\"", -1).length - 1, "Enviar/Reenviar en cada fila");
            assertEquals(2, html.split("aria-label=\"Ver factura\"", -1).length - 1, "aria-label de Ver");
        }
    }

    // ------------------------------------------------------------------ DataTables en castellano (sin CDN de traducciones)

    private static String leer(Resource r) throws Exception {
        return new String(r.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    @Test
    void fileScriptDefineLosTextosDeDataTablesEnCastellanoSinCdn() throws Exception {
        String js = leer(new ClassPathResource("templates/admin/shared/file_script.html"));
        assertFalse(js.contains("cdn.datatables.net/plug-ins"), "La CSP bloquea el JSON de traducciones del CDN");
        assertTrue(js.contains("window.DATATABLES_ES"), "Objeto global de traducciones");
        assertTrue(js.contains("language: window.DATATABLES_ES"), "Los defaults usan el objeto global");
        for (String texto : new String[]{"\"Buscar:\"", "\"Siguiente\"", "\"Anterior\"",
                "\"Mostrar _MENU_ registros\"", "\"Mostrando _START_ a _END_ de _TOTAL_ registros\"",
                "\"No se encontraron resultados\"", "\"No hay datos disponibles\""}) {
            assertTrue(js.contains(texto), "file_script define " + texto);
        }
        // Se define antes que los defaults (y antes de cualquier página cargada por AJAX).
        assertTrue(js.indexOf("window.DATATABLES_ES =") < js.indexOf("$.fn.dataTable.defaults"));
    }

    @Test
    void ningunaPlantillaNiScriptPropioCargaTraduccionesDeDataTablesDelCdn() throws Exception {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        int revisados = 0;
        for (String patron : new String[]{"classpath*:templates/**/*.html", "classpath*:static/js/**/*.js"}) {
            for (Resource r : resolver.getResources(patron)) {
                String texto = leer(r);
                assertFalse(texto.contains("cdn.datatables.net/plug-ins"), "Traducción por CDN en " + r.getFilename());
                assertFalse(Pattern.compile("language\\s*:\\s*\\{\\s*\"?url\"?\\s*:").matcher(texto).find(),
                        "language.url en " + r.getFilename());
                revisados++;
            }
        }
        assertTrue(revisados > 10, "Se han revisado las plantillas");
    }

    @Test
    void paginadorDelServidorEnCastellano() throws Exception {
        String nav = leer(new ClassPathResource("templates/paginator-nav.html"));
        assertTrue(nav.contains(">Primera<"));
        assertTrue(nav.contains(">&Uacute;ltima<"));
        assertTrue(nav.contains("&laquo;") && nav.contains("&raquo;"));
        for (String ingles : new String[]{"First", "Last", "Previous", "Next"}) {
            assertFalse(nav.contains(">" + ingles + "<"), "Sin " + ingles);
        }
    }

    // ------------------------------------------------------------------ form (modo vista)

    private static String lineaCon(String plantilla, String marcador) throws Exception {
        String texto = new String(new ClassPathResource(plantilla).getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        return Arrays.stream(texto.split("\n")).filter(l -> l.contains(marcador)).findFirst().orElseThrow();
    }

    @Test
    void formEnModoVistaUsaBaseImponibleRetencionRedondeadaYTotalAPagar() throws Exception {
        TemplateEngine simple = new SpringTemplateEngine();
        simple.setTemplateResolver(new StringTemplateResolver());
        Context ctx = new Context(ES);
        ctx.setVariable("modoVista", true);
        ctx.setVariable("clienteEmpresa", true);

        // Total guardado null: se calcula base + IVA − retención (no debe fallar con null).
        ctx.setVariable("factura", facturaSinTotalGuardado());
        assertTrue(simple.process(lineaCon("templates/factura/form.html", "id=\"subtotal_calc\""), ctx).contains(">100,00<"));
        assertTrue(simple.process(lineaCon("templates/factura/form.html", "id=\"irpf_calc\""), ctx).contains(">15,00<"));
        assertTrue(simple.process(lineaCon("templates/factura/form.html", "id=\"gran_total\""), ctx).contains(">106,00<"));

        // Retención redondeada HALF_UP a 2 decimales como FacturaFiscalService: 10,30 × 15 % = 1,545 → 1,55 (HALF_EVEN daría 1,54).
        Factura f = facturaSinTotalGuardado();
        f.getItems().get(0).setPrecioEmitido(10.30);
        ctx.setVariable("factura", f);
        assertTrue(simple.process(lineaCon("templates/factura/form.html", "id=\"irpf_calc\""), ctx).contains(">1,55<"));

        // Sin líneas: se muestra el total guardado tal cual.
        ctx.setVariable("factura", facturaConTotalGuardado());
        assertTrue(simple.process(lineaCon("templates/factura/form.html", "id=\"gran_total\""), ctx).contains(">121,00<"));

        // Factura 68 de producción: total guardado sin IVA (56); se calcula 56 + 11,76 = 67,76.
        Factura f68 = facturaSinTotalGuardado();
        f68.getItems().get(0).setPrecioEmitido(56.0);
        f68.setIvaTotal(11.76);
        f68.setRetencionIrpf(null);
        f68.setTotal(56.0);
        ctx.setVariable("factura", f68);
        assertTrue(simple.process(lineaCon("templates/factura/form.html", "id=\"gran_total\""), ctx).contains(">67,76<"));
    }
}
