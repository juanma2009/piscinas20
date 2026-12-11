package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import com.bolsadeideas.springboot.app.models.entity.Gestor;
import com.bolsadeideas.springboot.app.models.entity.ItemFactura;
import nz.net.ultraq.thymeleaf.LayoutDialect;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockServletContext;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.thymeleaf.context.WebContext;
import org.thymeleaf.extras.java8time.dialect.Java8TimeDialect;
import org.thymeleaf.spring5.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-139 (frontend): vista de una factura emitida ({@code factura/detalle}) procesada completa con el
 * layout de administración. Sin contexto de Spring: motor Thymeleaf con los mismos dialectos que la
 * aplicación (como {@link FacturaListadoTemplatesTest}). Jsoup no está en el pom: se comprueba con
 * {@code contains} y expresiones regulares sobre el HTML con los espacios normalizados.
 */
class FacturaDetalleTemplateTest {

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

    private String render(Map<String, Object> modelo) {
        MockHttpServletRequest request = new MockHttpServletRequest(servletContext, "GET", "/facturas/ver/1");
        WebContext ctx = new WebContext(request, new MockHttpServletResponse(), servletContext, ES);
        ctx.setVariable("_csrf", new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "token"));
        ctx.setVariables(modelo);
        return motor.process("factura/detalle", ctx).replaceAll("\\s+", " ");
    }

    /** Solo el contenido de la página (sin el layout, que tiene sus propios scripts y formularios). */
    private static String contenido(String html) {
        int inicio = html.indexOf("id=\"contentFragment\"");
        int fin = html.indexOf("click.detalleFactura");
        assertTrue(inicio >= 0 && fin > inicio, "No se encuentra el contenido de la página");
        int cierre = html.indexOf("</script>", fin);
        return html.substring(inicio, cierre);
    }

    /** Etiqueta de apertura del elemento con ese id. */
    private static String etiqueta(String html, String id) {
        Matcher m = Pattern.compile("<[a-z0-9]+[^>]*\\bid=\"" + id + "\"[^>]*>").matcher(html);
        assertTrue(m.find(), "Falta el elemento #" + id);
        return m.group();
    }

    /** Texto del elemento con ese id (sin etiquetas internas, recortado). */
    private static String texto(String html, String id) {
        Matcher m = Pattern.compile("\\bid=\"" + id + "\"[^>]*>(.*?)</").matcher(html);
        assertTrue(m.find(), "Falta el elemento #" + id);
        return m.group(1).replaceAll("<[^>]+>", "").trim();
    }

    // ------------------------------------------------------------------ datos

    private static Cliente cliente() {
        Cliente c = new Cliente();
        c.setId(5L);
        c.setNombre("Ana");
        c.setApellido("López");
        return c;
    }

    private static Gestor gestor(String nombre) {
        Gestor g = new Gestor();
        g.setId(3L);
        g.setNombre(nombre);
        g.setEmail("gestor@example.com");
        g.setActivo(true);
        return g;
    }

    private static ItemFactura linea(double precio, int cantidad) {
        ItemFactura linea = new ItemFactura();
        linea.setNombreEmitido("Anillo oro");
        linea.setCodigoEmitido("AN-01");
        linea.setPrecioEmitido(precio);
        linea.setCantidad(cantidad);
        return linea;
    }

    /** Factura 68: 1 línea de 56,00, IVA 21 % (11,76), total guardado 56,0 sin IVA, sin contabilizar, particular. */
    private static Factura factura68() {
        Factura f = new Factura();
        f.setId(68L);
        f.setNfactura("F-2026-0068");
        f.setCliente(cliente());
        f.addItemFactura(linea(56.0, 1));
        f.setIva(21.0);
        f.setIvaTotal(11.76);
        f.setTotal(56.0);
        f.setEnviadoagestor("NO");
        f.setNpagadaFactura("PENDIENTE");
        f.setDfechaFactura("2026-11-05");
        f.setNpedido(40L);
        f.setNumeroPedidoEmitido(12L);
        return f;
    }

    /** Empresa con IRPF: base 100, IVA 21, IRPF 15 → 106,00; contabilizada y pagada. */
    private static Factura facturaEmpresaConIrpf() {
        Factura f = new Factura();
        f.setId(70L);
        f.setNfactura("F-2026-0070");
        f.setCliente(cliente());
        f.addItemFactura(linea(100.0, 1));
        f.setIva(21.0);
        f.setIvaTotal(21.0);
        f.setRetencionIrpf(15.0);
        f.setEnviadoagestor("SI");
        f.setNpagadaFactura("PAGADO");
        f.setDfechaFactura("2026-12-01");
        return f;
    }

    private static Map<String, Object> modelo(Factura f, boolean empresa) {
        Map<String, Object> m = new HashMap<>();
        m.put("factura", f);
        m.put("clienteEmpresa", empresa);
        m.put("totalConImpuestos", f.getTotalAPagar());
        m.put("contabilizada", "SI".equalsIgnoreCase(f.getEnviadoagestor()));
        m.put("gestorConfirmacion", gestor("Gestoría Pérez"));
        m.put("titulo", "FACTURA Nº " + f.getNfactura());
        return m;
    }

    // ------------------------------------------------------------------ casos

    @Test
    void factura68SinContabilizarMuestraLoImportanteYNadaDeFormulario() {
        String html = render(modelo(factura68(), false));
        String c = contenido(html);

        assertTrue(texto(c, "detalleTotalAPagar").contains("67,76"));
        assertEquals("Pendiente", texto(c, "detalleEstadoPago"));
        assertTrue(etiqueta(c, "detalleEstadoPago").contains("badge-warning"));
        assertEquals("Sin contabilizar", texto(c, "detalleEstadoGestor"));
        assertTrue(c.contains("Emitida · solo lectura"));
        assertTrue(c.contains("FACTURA Nº F-2026-0068"));

        assertTrue(etiqueta(c, "btnEnviarGestor").contains("btn-outline-success"));
        String form = etiqueta(c, "formEnviarGestor");
        assertTrue(form.contains("action=\"/facturas/contabilizar/68\""), form);
        assertTrue(form.contains("method=\"post\""));
        assertTrue(c.contains("name=\"volverAFactura\" value=\"true\""));
        assertTrue(c.contains("name=\"gestorIdConfirmado\" value=\"3\""));
        assertTrue(c.contains("name=\"correoGestorConfirmado\" value=\"gestor@example.com\""));

        assertEquals("1 artículo", texto(c, "detalleContadorLineas"));
        Matcher tabla = Pattern.compile("id=\"detalleLineas\".*?</thead>").matcher(c);
        assertTrue(tabla.find());
        Matcher th = Pattern.compile("<th[ >]").matcher(tabla.group());
        int columnas = 0;
        while (th.find()) columnas++;
        assertEquals(6, columnas);
        assertFalse(tabla.group().contains("Acción"));
        assertFalse(etiqueta(c, "detalleLineas").contains("data-dt"));

        assertTrue(c.contains("Emitida el 05/11/2026"));
        assertFalse(c.contains("2026-11-05"));

        assertFalse(Pattern.compile("<input(?![^>]*type=\"hidden\")").matcher(c).find(), "Hay inputs visibles");
        assertFalse(c.contains("<select"));
        assertFalse(c.contains("<textarea"));
        assertFalse(c.contains("<fieldset"));
        assertFalse(c.contains("Seleccionar"));
        assertFalse(c.contains("materiales añadidos"));
        assertFalse(c.contains("Generación y desglose"));
        assertFalse(html.contains("productoModal"));
        assertFalse(html.contains("factura-items.js"));
        assertFalse(c.contains("confirm("));
        assertFalse(c.contains("alert("));
    }

    @Test
    void accionesEnOrdenConIconoTextoYAccesibilidad() {
        String c = contenido(render(modelo(factura68(), false)));
        Matcher m = Pattern.compile("id=\"detalleAcciones\"[^>]*>(.*?)</div>").matcher(c);
        assertTrue(m.find());
        String barra = m.group(1);
        assertFalse(etiqueta(c, "detalleAcciones").contains("data-mobile-fab"));
        assertTrue(etiqueta(c, "detalleAcciones").contains("toolbar"));

        String[] orden = {"Ver / Imprimir PDF", "Descargar PDF", "Enviar al gestor", "Pedido #12", "Cliente", "Facturas"};
        int anterior = -1;
        for (String accion : orden) {
            int i = barra.indexOf("</i> " + accion);
            assertTrue(i > anterior, "Orden incorrecto en " + accion);
            anterior = i;
        }
        assertTrue(barra.contains("href=\"/facturas/pdf/68\" target=\"_blank\" rel=\"noopener\""));
        assertTrue(barra.contains("href=\"/facturas/pdf/68?descargar=true\""));
        assertTrue(barra.contains("href=\"/pedidos/ver/40\""));
        assertTrue(barra.contains("href=\"/ver/5\""));
        assertTrue(barra.contains("href=\"/facturas/listarFacturasSinContabilizar\""));
        assertFalse(barra.contains("btn-link"));

        Matcher botones = Pattern.compile("<(a|button) [^>]*>").matcher(barra);
        int total = 0;
        while (botones.find()) {
            String b = botones.group();
            total++;
            assertTrue(b.contains("btn btn-outline-") && b.contains("btn-sm"), b);
            assertTrue(b.contains("title=\"") && b.contains("aria-label=\""), b);
        }
        assertEquals(6, total);
    }

    @Test
    void ordenDeLasSecciones() {
        Factura f = factura68();
        f.setTipoFactura("COMPLETA");
        String c = contenido(render(modelo(f, false)));
        String[] ids = {"detalleCabecera", "detalleAcciones", "detalleCliente", "detalleLineas", "detallePago", "masDatosFiscales"};
        int anterior = -1;
        for (String id : ids) {
            int i = c.indexOf("id=\"" + id + "\"");
            assertTrue(i > anterior, "Orden incorrecto en " + id);
            anterior = i;
        }
    }

    @Test
    void empresaConIrpfContabilizadaYPagada() {
        String c = contenido(render(modelo(facturaEmpresaConIrpf(), true)));
        assertTrue(texto(c, "detalleTotalAPagar").contains("106,00"));
        assertTrue(c.contains("Retención IRPF 15 %"));
        assertTrue(c.contains("15,00 €"));
        assertEquals("Pagada", texto(c, "detalleEstadoPago"));
        assertTrue(etiqueta(c, "detalleEstadoPago").contains("badge-success"));
        assertEquals("Contabilizada", texto(c, "detalleEstadoGestor"));
        assertTrue(etiqueta(c, "detalleEstadoGestor").contains("badge-success"));
        assertFalse(c.contains("id=\"btnEnviarGestor\""));
        assertFalse(c.contains("id=\"formEnviarGestor\""));
        assertTrue(c.contains("href=\"/facturas/listarFacturasContabilizadas\""));
        assertFalse(c.contains("href=\"/facturas/listarFacturasSinContabilizar\""));
        assertTrue(c.contains("Empresa"));
    }

    @Test
    void sinIrpfNoSaleRetencion() {
        String c = contenido(render(modelo(factura68(), false)));
        assertFalse(c.contains("Retención IRPF"));
        Factura cero = factura68();
        cero.setRetencionIrpf(0.0);
        assertFalse(contenido(render(modelo(cero, false))).contains("Retención IRPF"));
    }

    @Test
    void masDatosFiscalesCerradoYSoloConValores() {
        Factura f = factura68();
        f.setTipoFactura("SIMPLIFICADA");
        f.setTerritorioOperacion("CANARIAS");
        f.setFechaOperacion("2026-10-30");
        String c = contenido(render(modelo(f, false)));
        String details = etiqueta(c, "masDatosFiscales");
        assertTrue(details.startsWith("<details"));
        assertFalse(details.contains(" open"));
        assertTrue(c.contains("<summary>Más datos fiscales</summary>"));
        assertTrue(c.contains("Simplificada"));
        assertTrue(c.contains("Canarias"));
        assertTrue(c.contains("30/10/2026"));
        assertFalse(c.contains("2026-10-30"));

        String sin = contenido(render(modelo(factura68(), false)));
        assertFalse(sin.contains("id=\"masDatosFiscales\""));

        Map<String, Object> conEmisor = modelo(factura68(), false);
        Empresa e = new Empresa();
        e.setNombre("Joyería Sol");
        conEmisor.put("empresaEmisora", e);
        String emisor = contenido(render(conEmisor));
        assertTrue(emisor.contains("id=\"masDatosFiscales\""));
        assertTrue(emisor.contains("Joyería Sol"));
    }

    @Test
    void pagoSoloConLosDatosQueTiene() {
        String sin = contenido(render(modelo(factura68(), false)));
        String pagoSin = sin.substring(sin.indexOf("id=\"detallePago\""));
        assertFalse(pagoSin.contains("IBAN"));
        assertFalse(pagoSin.contains("Plazo de pago"));
        assertFalse(pagoSin.contains("Vencimiento"));
        assertTrue(pagoSin.contains("<dt>Estado</dt> <dd>Pendiente</dd>"));

        Factura f = factura68();
        f.setIban("ES12 3456");
        f.setCondicionesPago("30 días");
        f.setFechaVencimiento("2026-12-05");
        f.setFormapago("Transferencia");
        String con = contenido(render(modelo(f, false)));
        assertTrue(con.contains("ES12 3456"));
        assertTrue(con.contains("Plazo de pago"));
        assertTrue(con.contains("<dt>Vencimiento</dt> <dd>05/12/2026</dd>"));
        assertTrue(con.contains("Transferencia"));
        assertTrue(contenido(render(modelo(f, true))).contains("Condiciones de pago"));
    }

    @Test
    void descripcionYObservacionesVaciasNoSePintan() {
        Factura f = factura68();
        f.setDescripcion("   ");
        f.setObservacion(null);
        String c = contenido(render(modelo(f, false)));
        assertFalse(c.contains("id=\"detalleDescripcion\""));
        assertFalse(c.contains("id=\"detalleObservaciones\""));

        f.setDescripcion("Reparación de cierre");
        f.setObservacion("Recoge el lunes");
        String con = contenido(render(modelo(f, false)));
        assertTrue(con.contains("id=\"detalleDescripcion\""));
        assertTrue(con.contains("id=\"detalleObservaciones\""));
    }

    @Test
    void avisosFlash() {
        Map<String, Object> m = modelo(factura68(), false);
        m.put("success", "Facturas enviadas al gestor y contabilizadas.");
        m.put("error", "Fallo de envío");
        String c = contenido(render(m));
        assertTrue(c.contains("<output class=\"d-block alert alert-success\">Facturas enviadas al gestor y contabilizadas.</output>"));
        assertTrue(c.contains("class=\"alert alert-danger\" role=\"alert\">Fallo de envío"));
    }

    @Test
    void nombreDelGestorSeEscapa() {
        Map<String, Object> m = modelo(factura68(), false);
        m.put("gestorConfirmacion", gestor("<b>X</b>"));
        String c = contenido(render(m));
        String boton = etiqueta(c, "btnEnviarGestor");
        assertTrue(boton.contains("data-gestor-nombre=\"&lt;b&gt;X&lt;/b&gt;\""), boton);
        assertTrue(boton.contains("data-gestor-listo=\"true\""), boton);
        assertFalse(c.contains("<b>X</b>"));
    }

    @Test
    void gestorNoListoMantieneElBoton() {
        Map<String, Object> m = modelo(factura68(), false);
        m.put("gestorConfirmacion", null);
        String c = contenido(render(m));
        assertTrue(etiqueta(c, "btnEnviarGestor").contains("data-gestor-listo=\"false\""));
        assertTrue(c.contains("Gestor sin configurar"));
    }

    @Test
    void facturaSinLineasNiNumero() {
        Factura f = new Factura();
        f.setId(9L);
        f.setTotal(50.0);
        Map<String, Object> m = modelo(f, false);
        m.put("gestorConfirmacion", null);
        String c = contenido(render(m));
        assertTrue(c.contains("FACTURA Nº 9"));
        assertEquals("0 artículos", texto(c, "detalleContadorLineas"));
        assertTrue(c.contains("Esta factura no tiene líneas"));
        assertTrue(texto(c, "detalleTotalAPagar").contains("50,00"));
        assertTrue(c.contains("Sin cliente"));
    }
}
