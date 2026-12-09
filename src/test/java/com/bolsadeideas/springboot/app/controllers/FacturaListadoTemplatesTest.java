package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import com.bolsadeideas.springboot.app.models.entity.ItemFactura;
import com.bolsadeideas.springboot.app.util.paginator.PageRender;
import nz.net.ultraq.thymeleaf.LayoutDialect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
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
        List<Factura> facturas = Arrays.asList(facturaSinTotalGuardado(), facturaConTotalGuardado());
        Page<Factura> page = new PageImpl<>(facturas, PageRequest.of(0, 10), facturas.size());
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

        // Total guardado: se muestra tal cual.
        ctx.setVariable("factura", facturaConTotalGuardado());
        assertTrue(simple.process(lineaCon("templates/factura/form.html", "id=\"gran_total\""), ctx).contains(">121,00<"));
    }
}
