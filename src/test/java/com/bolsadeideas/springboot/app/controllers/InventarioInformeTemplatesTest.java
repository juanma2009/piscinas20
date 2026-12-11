package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.bolsadeideas.springboot.app.models.entity.Proveedor;
import nz.net.ultraq.thymeleaf.LayoutDialect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.support.StaticWebApplicationContext;
import org.springframework.web.servlet.support.RequestContext;
import org.springframework.web.servlet.view.AbstractTemplateView;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.spring5.context.webmvc.SpringWebMvcThymeleafRequestContext;
import org.thymeleaf.spring5.expression.ThymeleafEvaluationContext;
import org.thymeleaf.spring5.naming.SpringContextVariableNames;
import org.thymeleaf.extras.java8time.dialect.Java8TimeDialect;
import org.thymeleaf.spring5.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-130 (frontend): el dashboard de inventario pinta el botón "Generar informe", el diálogo
 * #modalInformeInventario y el KPI "Valor del inventario"; la ficha del material lleva los cuatro
 * campos de joyería con su valor actual (para que una edición no los pierda).
 * Sin contexto de Spring: motor Thymeleaf con los mismos dialectos que la aplicación.
 */
class InventarioInformeTemplatesTest {

    private SpringTemplateEngine motor;
    private MockServletContext servletContext;
    private StaticWebApplicationContext contextoWeb;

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
        // Contexto web mínimo para que th:field pueda enlazar el objeto del formulario.
        contextoWeb = new StaticWebApplicationContext();
        contextoWeb.setServletContext(servletContext);
        contextoWeb.refresh();
        servletContext.setAttribute(WebApplicationContext.ROOT_WEB_APPLICATION_CONTEXT_ATTRIBUTE, contextoWeb);
    }

    private String render(String plantilla, Map<String, Object> modelo) {
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext, "GET", "/");
        MockHttpServletResponse response = new MockHttpServletResponse();
        WebContext ctx = new WebContext(request, response, servletContext, new Locale("es", "ES"));
        RequestContext rc = new RequestContext(request, response, servletContext, modelo);
        ctx.setVariable(AbstractTemplateView.SPRING_MACRO_REQUEST_CONTEXT_ATTRIBUTE, rc);
        ctx.setVariable(SpringContextVariableNames.THYMELEAF_REQUEST_CONTEXT, new SpringWebMvcThymeleafRequestContext(rc, request));
        ctx.setVariable(ThymeleafEvaluationContext.THYMELEAF_EVALUATION_CONTEXT_CONTEXT_VARIABLE_NAME,
                new ThymeleafEvaluationContext(contextoWeb, null));
        ctx.setVariable("_csrf", new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "token"));
        ctx.setVariables(modelo);
        return motor.process(plantilla, ctx).replaceAll("\\s+", " ");
    }

    private static Map<String, Object> modeloDashboard(Double valorInventario) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("comprasMes", 0.0);
        m.put("consumoMes", 0.0);
        m.put("stockBajo", Collections.emptyList());
        m.put("lotesActivos", Collections.emptyList());
        m.put("ultimasCompras", Collections.emptyList());
        m.put("ultimosMovimientos", Collections.emptyList());
        m.put("topConsumo", Collections.emptyList());
        m.put("productos", Collections.emptyList());
        m.put("proveedores", Collections.emptyList());
        m.put("pedidos", Collections.emptyList());
        m.put("totalProductos", 0L);
        m.put("valorInventario", valorInventario);
        return m;
    }

    @Test
    void dashboardPintaBotonDialogoYKpi() {
        String html = render("inventario/dashboard", modeloDashboard(1234.5));

        // Botón en la barra de acciones rápidas que abre el diálogo
        assertTrue(html.contains("id=\"btnGenerarInformeInventario\""));
        assertTrue(html.contains("data-target=\"#modalInformeInventario\""));
        assertTrue(html.contains("fa-file-pdf"));
        assertTrue(html.contains("Generar informe"));

        // Diálogo con las tres casillas (valorado y stock bajo marcadas, por gramo sin marcar)
        assertTrue(html.contains("id=\"modalInformeInventario\""));
        assertTrue(html.contains("id=\"informeInvValorado\" name=\"valorado\" checked"));
        assertTrue(html.contains("id=\"informeInvStockBajo\" name=\"stockBajo\" checked"));
        assertTrue(html.contains("id=\"informeInvPorGramo\" name=\"porGramo\">"));
        assertTrue(html.contains("Inventario valorado"));
        assertTrue(html.contains("Stock bajo"));
        assertTrue(html.contains("Añadir valor a precio por gramo"));
        String hoy = LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        assertTrue(html.contains("Fecha de valoración: hoy (<span id=\"informeInvFecha\">" + hoy + "</span>)"));
        assertTrue(html.contains("De momento el informe se valora a la fecha de hoy"));

        // Descarga fuera de la navegación AJAX (sin ajax-link) y con la URL por defecto
        assertTrue(html.contains("href=\"/inventario/informe/pdf?valorado=true&amp;stockBajo=true&amp;porGramo=false\""));
        assertTrue(html.contains("target=\"_blank\""));
        assertFalse(html.matches(".*id=\"btnDescargarInformeInventario\" class=\"[^\"]*ajax-link.*"));
        assertTrue(html.contains("Descargar PDF"));

        // KPI en euros con formato es-ES
        assertTrue(html.contains("Valor del inventario (precio de compra)"));
        assertTrue(html.contains("1.234,50 €"));

        // Un único diálogo e IDs únicos
        assertEquals(1, html.split("id=\"modalInformeInventario\"", -1).length - 1);
        assertEquals(1, html.split("id=\"btnDescargarInformeInventario\"", -1).length - 1);
    }

    @Test
    void dashboardSinValorMuestraCero() {
        String html = render("inventario/dashboard", modeloDashboard(null));
        assertTrue(html.contains("id=\"kpiValorInventarioValor\">0,00 €"));
    }

    private static Map<String, Object> modeloMaterial(Producto p) {
        Proveedor pv = new Proveedor();
        pv.setNproveedor(3L);
        pv.setVnombre("Metales SA");
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("material", p);
        m.put("proveedores", Collections.singletonList(pv));
        m.put("titulo", "Editar material");
        return m;
    }

    @Test
    void fichaMaterialLlevaCamposDeJoyeriaConSuValor() {
        Producto p = new Producto();
        p.setId(7L);
        p.setCodigo("ORO18");
        p.setNombre("Hilo oro 18k");
        p.setTipoMaterial("ORO");
        p.setPureza("18k");
        p.setUnidadMedida("GR");
        p.setPrecioPorGramo(52.5);

        String html = render("productos/materialForm", modeloMaterial(p));

        assertTrue(html.contains("Tipo de material"));
        assertTrue(html.contains("Pureza / ley"));
        assertTrue(html.contains("Unidad de medida"));
        assertTrue(html.contains("Precio por gramo (€)"));
        assertTrue(html.contains("name=\"tipoMaterial\""));
        assertTrue(html.contains("<option value=\"ORO\" selected=\"selected\">Oro</option>"));
        assertTrue(html.contains("name=\"pureza\" value=\"18k\""));
        assertTrue(html.contains("maxlength=\"10\""));
        assertTrue(html.contains("<option value=\"GR\" selected=\"selected\">Gramos (GR)</option>"));
        assertTrue(html.contains("name=\"precioPorGramo\" value=\"52.5\""));
        assertTrue(html.contains("min=\"0\""));
    }

    @Test
    void fichaMaterialNuevoPorDefectoUdsYSinClasificar() {
        String html = render("productos/materialForm", modeloMaterial(new Producto()));
        assertTrue(html.contains("<option value=\"UDS\" selected=\"selected\">Unidades (UDS)</option>"));
        assertFalse(html.contains("<option value=\"ORO\" selected=\"selected\">"));
        assertTrue(html.contains("name=\"precioPorGramo\" value=\"\""));
    }

    @Test
    void fichaMaterialConservaUnValorFueraDeLaLista() {
        Producto p = new Producto();
        p.setTipoMaterial("ACERO");
        String html = render("productos/materialForm", modeloMaterial(p));
        assertTrue(html.contains("<option value=\"ACERO\" selected=\"selected\">ACERO</option>"));
    }
}
