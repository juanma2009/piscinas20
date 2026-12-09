package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dto.FiltroPresupuesto;
import com.bolsadeideas.springboot.app.models.dto.LineaPresupuestoForm;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.EstadoPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import com.bolsadeideas.springboot.app.models.service.PresupuestoCalculoService;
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

import java.math.BigDecimal;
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
 * P-117 (frontend): las plantillas de presupuestos se procesan con el layout de administración
 * y pintan lo que pide la spec (badges, IRPF solo empresa, transiciones, errores por línea...).
 * Sin contexto de Spring: motor Thymeleaf con los mismos dialectos que la aplicación.
 */
class PresupuestoTemplatesTest {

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
        WebContext ctx = new WebContext(request, new MockHttpServletResponse(), servletContext, new Locale("es", "ES"));
        ctx.setVariable("_csrf", new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", "token"));
        ctx.setVariables(modelo);
        // Espacios normalizados para comparar fragmentos sin depender de los saltos de línea.
        return motor.process(plantilla, ctx).replaceAll("\\s+", " ");
    }

    // ------------------------------------------------------------------ datos

    private static Cliente particular() {
        Cliente c = new Cliente();
        c.setId(1L);
        c.setNombre("Ana");
        c.setApellido("López");
        c.setEmail("ana@example.com");
        c.setTelefono("600000000");
        c.setDireccion("Calle Mayor 1");
        return c;
    }

    private static Cliente empresa() {
        Cliente c = new Cliente();
        c.setId(2L);
        c.setNombre("Joyas SL");
        c.setApellido("CIF: B12345678");
        return c;
    }

    private static Presupuesto presupuesto(Long id, String numero, EstadoPresupuesto estado, Cliente cliente, LocalDate validez) {
        Presupuesto p = new Presupuesto();
        p.setId(id);
        p.setNumero(numero);
        p.setEstado(estado);
        p.setCliente(cliente);
        p.setFechaEmision(LocalDate.of(2026, 12, 1));
        p.setFechaValidez(validez);
        p.setIvaPorcentaje(new BigDecimal("21.00"));
        p.setBaseImponible(new BigDecimal("230.00"));
        p.setCuotaIva(new BigDecimal("48.30"));
        p.setTotal(new BigDecimal("1278.30"));
        return p;
    }

    private static List<LineaPresupuestoForm> lineas() {
        LineaPresupuestoForm a = new LineaPresupuestoForm(10L, new BigDecimal("2.000"), new BigDecimal("100.00"), new BigDecimal("10.00"));
        a.setConcepto("Engaste <brillante>");
        a.setImporte(new BigDecimal("180.00"));
        LineaPresupuestoForm b = new LineaPresupuestoForm(11L, new BigDecimal("1"), new BigDecimal("50.00"), BigDecimal.ZERO);
        b.setConcepto("Pulido");
        b.setImporte(new BigDecimal("50.00"));
        return new ArrayList<>(Arrays.asList(a, b));
    }

    private static Map<String, Object> modeloForm(Presupuesto p, boolean clienteEmpresa, List<String> errores) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("titulo", p.getId() == null ? "Nuevo presupuesto" : "Editar presupuesto " + p.getNumero());
        m.put("presupuesto", p);
        m.put("lineas", lineas());
        m.put("edicion", p.getId() != null);
        m.put("clientes", Arrays.asList(particular(), empresa()));
        m.put("clientesEmpresa", Collections.singleton(2L));
        Map<String, Object> pedido = new LinkedHashMap<>();
        pedido.put("npedido", 77L);
        pedido.put("numero", 7L);
        pedido.put("fecha", "01/12/2026");
        pedido.put("estado", "Pendiente");
        pedido.put("tipoPedido", "Reparación");
        pedido.put("pieza", "Anillo");
        m.put("pedidos", Collections.singletonList(pedido));
        m.put("pedidoSeleccionado", 77L);
        m.put("clienteEmpresa", clienteEmpresa);
        m.put("tiposIva", PresupuestoCalculoService.TIPOS_IVA);
        m.put("avisoEnviado", p.getEstado() == EstadoPresupuesto.ENVIADO);
        m.put("errores", errores);
        return m;
    }

    // ------------------------------------------------------------------ listar

    @Test
    void listarPintaFilasBadgesFiltrosYPaginador() {
        Presupuesto caducado = presupuesto(1L, "PR-2026-000001", EstadoPresupuesto.ENVIADO, particular(), LocalDate.now().minusDays(1));
        Presupuesto aceptado = presupuesto(2L, "PR-2026-000002", EstadoPresupuesto.ACEPTADO, empresa(), LocalDate.now().plusDays(10));
        Page<Presupuesto> page = new PageImpl<>(Arrays.asList(caducado, aceptado), PageRequest.of(0, 10), 25);
        FiltroPresupuesto filtro = new FiltroPresupuesto(1L, EstadoPresupuesto.CADUCADO, LocalDate.of(2026, 1, 5), null, "2026");

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("titulo", "Presupuestos");
        m.put("presupuestos", page);
        m.put("page", new PageRender<>(filtro.urlListado("/presupuestos/listar"), page));
        m.put("filtro", filtro);
        m.put("clientes", Arrays.asList(particular(), empresa()));
        m.put("clientesEmpresa", Collections.singleton(2L));
        m.put("estados", EstadoPresupuesto.values());
        m.put("warning", "Se han ignorado filtros no válidos.");
        m.put("success", "Presupuesto eliminado.");
        String html = render("presupuesto/listar", m);

        assertTrue(html.contains("PR-2026-000001"));
        assertTrue(html.contains("PR-2026-000002"));
        assertTrue(html.contains("badge-warning text-dark"), "Caducado en naranja");
        assertTrue(html.contains(">Caducado<"));
        assertTrue(html.contains("badge-success"));
        assertTrue(html.contains("1.278,30 €"));
        assertTrue(html.contains("Ana López"));
        assertTrue(html.contains(">Joyas SL<"), "Empresa sin el CIF en el nombre");
        assertTrue(html.contains("value=\"05/01/2026\""), "Fecha del filtro en dd/MM/yyyy");
        assertTrue(html.contains("<option value=\"CADUCADO\" selected=\"selected\">Caducado</option>"));
        assertTrue(html.contains("/presupuestos/listar?cliente=1&amp;estado=CADUCADO&amp;desde=2026-01-05&amp;numero=2026&amp;page=1"),
                "El paginador conserva los filtros");
        assertTrue(html.contains("action=\"/presupuestos/2/duplicar\""));
        assertTrue(html.contains("href=\"/presupuestos/pdf/1\" target=\"_blank\""));
        assertTrue(html.contains("Se han ignorado filtros no válidos."));
        assertTrue(html.contains("Presupuesto eliminado."));
        assertTrue(html.contains("/js/presupuestos.js"));
        assertTrue(html.contains("href=\"/presupuestos/listar\""), "Entrada del menú lateral");
    }

    @Test
    void listarVacioMuestraAviso() {
        Page<Presupuesto> page = new PageImpl<>(Collections.emptyList(), PageRequest.of(0, 10), 0);
        FiltroPresupuesto filtro = new FiltroPresupuesto();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("titulo", "Presupuestos");
        m.put("presupuestos", page);
        m.put("page", new PageRender<>(filtro.urlListado("/presupuestos/listar"), page));
        m.put("filtro", filtro);
        m.put("clientes", Collections.emptyList());
        m.put("estados", EstadoPresupuesto.values());
        String html = render("presupuesto/listar", m);
        assertTrue(html.contains("No hay presupuestos con estos filtros."));
        assertFalse(html.contains("tabla-presupuestos table"));
    }

    // ------------------------------------------------------------------ form

    @Test
    void formAltaParticularSinIrpfConLineasYPlantilla() {
        Presupuesto p = presupuesto(null, null, EstadoPresupuesto.BORRADOR, particular(), LocalDate.of(2026, 12, 31));
        String html = render("presupuesto/form", modeloForm(p, false, new ArrayList<>()));

        assertTrue(html.contains("Nuevo presupuesto"));
        assertFalse(html.contains("name=\"id\""), "Sin id oculto en el alta");
        assertTrue(html.contains("action=\"/presupuestos/form\""));
        assertTrue(html.contains("<option value=\"1\" data-empresa=\"false\" selected=\"selected\">Ana López</option>"));
        assertTrue(html.contains("<option value=\"2\" data-empresa=\"true\">Joyas SL (CIF: B12345678)</option>"));
        assertTrue(html.contains("<option value=\"77\" selected=\"selected\">Nº 7 · 01/12/2026 · Anillo · Pendiente</option>"));
        assertTrue(html.contains("value=\"2026-12-01\""));
        assertTrue(html.contains("value=\"2026-12-31\""));
        assertTrue(html.contains("<option value=\"21\" selected=\"selected\">21 %</option>"));
        // IRPF oculto y deshabilitado para un particular.
        assertTrue(html.contains("id=\"grupoIrpf\""));
        assertTrue(html.contains("form-group col-6 col-md-3 d-none\" id=\"grupoIrpf\""));
        assertTrue(html.contains("disabled=\"disabled\"") && html.contains("name=\"retencionIrpf\""));
        // Líneas con los nombres de campo del controlador, escapadas.
        assertEquals(3, contar(html, "name=\"linea_producto[]\""), "2 filas + la plantilla");
        assertTrue(html.contains("value=\"Engaste &lt;brillante&gt;\""));
        assertTrue(html.contains("name=\"linea_cantidad[]\""));
        assertTrue(html.contains("name=\"linea_precio[]\""));
        assertTrue(html.contains("name=\"linea_descuento[]\""));
        assertTrue(html.contains("value=\"100.00\""));
        assertTrue(html.contains("180,00"));
        assertTrue(html.contains("<template id=\"plantillaLineaPresupuesto\">"));
        assertTrue(html.contains("/js/presupuesto-lineas.js"));
        assertFalse(html.contains("table-danger"));
        assertFalse(html.contains("Has modificado un presupuesto ya enviado"));
    }

    @Test
    void formEdicionEnviadoEmpresaConErroresMarcaCamposYLineas() {
        Presupuesto p = presupuesto(5L, "PR-2026-000005", EstadoPresupuesto.ENVIADO, empresa(), LocalDate.now().plusDays(5));
        p.setRetencionIrpf(new BigDecimal("15.00"));
        List<String> errores = Arrays.asList(
                "La fecha de validez no puede ser anterior a la fecha de emisión.",
                "Línea 2: la cantidad debe ser mayor que 0.");
        String html = render("presupuesto/form", modeloForm(p, true, errores));

        assertTrue(html.contains("<input type=\"hidden\" name=\"id\" value=\"5\"/>"));
        assertTrue(html.contains("Editar presupuesto PR-2026-000005"));
        assertTrue(html.contains("Has modificado un presupuesto ya enviado; vuelve a enviarlo al cliente."));
        assertTrue(html.contains("form-group col-6 col-md-3\" id=\"grupoIrpf\""), "IRPF visible para empresa");
        assertTrue(html.contains("value=\"15\""));
        assertTrue(html.contains("La fecha de validez no puede ser anterior a la fecha de emisión."));
        assertTrue(html.contains("form-control is-invalid\" required") || html.contains("is-invalid"));
        assertEquals(1, contar(html, "linea-presupuesto table-danger"), "Solo la línea 2 marcada");
        int fila2 = html.indexOf("value=\"Pulido\"");
        int marcada = html.indexOf("linea-presupuesto table-danger");
        assertTrue(marcada > 0 && marcada < fila2, "La fila marcada es la de la línea 2");
        assertTrue(html.contains("href=\"/presupuestos/ver/5\""));
    }

    @Test
    void formUsaClientesEmpresaDelModeloYNoReplicaLaRegla() {
        Presupuesto p = presupuesto(null, null, EstadoPresupuesto.BORRADOR, particular(), LocalDate.of(2026, 12, 31));
        Map<String, Object> m = modeloForm(p, false, new ArrayList<>());
        // Si el servidor dice que ninguno es empresa, la plantilla no lo deduce del apellido.
        m.put("clientesEmpresa", Collections.emptySet());
        String html = render("presupuesto/form", m);
        assertTrue(html.contains("<option value=\"2\" data-empresa=\"false\">Joyas SL CIF: B12345678</option>"));
        // Y al revés: un cliente marcado como empresa por el servidor sale como empresa.
        m.put("clientesEmpresa", new java.util.HashSet<>(Arrays.asList(1L, 2L)));
        html = render("presupuesto/form", m);
        assertTrue(html.contains("<option value=\"1\" data-empresa=\"true\" selected=\"selected\">Ana (López)</option>"));
    }

    @Test
    void listarYVerUsanElDatoDelServidorParaElNombre() {
        Presupuesto aceptado = presupuesto(2L, "PR-2026-000002", EstadoPresupuesto.ACEPTADO, empresa(), LocalDate.now().plusDays(10));
        Page<Presupuesto> page = new PageImpl<>(Collections.singletonList(aceptado), PageRequest.of(0, 10), 1);
        FiltroPresupuesto filtro = new FiltroPresupuesto();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("titulo", "Presupuestos");
        m.put("presupuestos", page);
        m.put("page", new PageRender<>(filtro.urlListado("/presupuestos/listar"), page));
        m.put("filtro", filtro);
        m.put("clientes", Collections.singletonList(empresa()));
        m.put("clientesEmpresa", Collections.emptySet());
        m.put("estados", EstadoPresupuesto.values());
        assertTrue(render("presupuesto/listar", m).contains("Joyas SL CIF: B12345678"));

        String ver = render("presupuesto/ver", modeloVer(aceptado, false, ""));
        assertTrue(ver.contains("Joyas SL CIF: B12345678"));
        ver = render("presupuesto/ver", modeloVer(aceptado, true, "B12345678"));
        assertFalse(ver.contains("Joyas SL CIF: B12345678"));
        assertTrue(ver.contains("Joyas SL"));
    }

    // ------------------------------------------------------------------ ver

    @Test
    void verBorradorEmpresaConRetencion() {
        Presupuesto p = presupuesto(3L, "PR-2026-000003", EstadoPresupuesto.BORRADOR, empresa(), LocalDate.now().plusDays(30));
        p.setRetencionIrpf(new BigDecimal("15.00"));
        p.setCuotaRetencion(new BigDecimal("34.50"));
        p.setTotal(new BigDecimal("243.80"));
        p.setObservaciones("Línea 1\nLínea 2");
        Pedido pedido = new Pedido();
        pedido.setNpedido(77L);
        p.setPedido(pedido);
        String html = render("presupuesto/ver", modeloVer(p, true, "B12345678"));

        assertTrue(html.contains("Presupuesto PR-2026-000003"));
        assertTrue(html.contains("href=\"/presupuestos/pdf/3\" target=\"_blank\""));
        assertTrue(html.contains("href=\"/presupuestos/editar/3\""));
        assertTrue(html.contains("action=\"/presupuestos/3/duplicar\""));
        assertTrue(html.contains("action=\"/presupuestos/3/eliminar\""));
        assertTrue(html.contains("js-confirmar"));
        assertTrue(html.contains("Marcar como enviado"));
        assertTrue(html.contains("Aceptado por el cliente"));
        assertTrue(html.contains("Rechazado por el cliente"));
        assertFalse(html.contains(">Reabrir<"));
        assertTrue(html.contains("value=\"ENVIADO\""));
        assertTrue(html.contains("NIF:</span> <span>B12345678"));
        assertTrue(html.contains("Retención IRPF (15 %)"));
        assertTrue(html.contains("− 34,50 €"));
        assertTrue(html.contains("TOTAL A PAGAR"));
        assertTrue(html.contains("243,80 €"));
        assertTrue(html.contains("Engaste &lt;brillante&gt;"));
        assertTrue(html.contains("href=\"/pedidos/ver/77\""));
        assertTrue(html.contains("Este documento no es una factura."));
    }

    @Test
    void verAceptadoParticularSoloReabrirYDuplicar() {
        Presupuesto p = presupuesto(4L, "PR-2026-000004", EstadoPresupuesto.ACEPTADO, particular(), LocalDate.now().plusDays(3));
        Map<String, Object> m = modeloVer(p, false, "");
        m.put("success", "Presupuesto PR-2026-000004: aceptado.");
        String html = render("presupuesto/ver", m);

        assertTrue(html.contains("Reabrir"));
        assertTrue(html.contains("value=\"BORRADOR\""));
        assertFalse(html.contains("/presupuestos/editar/4"));
        assertFalse(html.contains("/presupuestos/4/eliminar"));
        assertTrue(html.contains("action=\"/presupuestos/4/duplicar\""));
        assertFalse(html.contains("Retención IRPF"));
        assertTrue(html.contains(">TOTAL<"));
        assertFalse(html.contains("NIF:"));
        assertTrue(html.contains("Presupuesto PR-2026-000004: aceptado."));
    }

    @Test
    void verCaducadoMuestraAviso() {
        Presupuesto p = presupuesto(6L, "PR-2026-000006", EstadoPresupuesto.ENVIADO, particular(), LocalDate.now().minusDays(2));
        String html = render("presupuesto/ver", modeloVer(p, false, ""));
        assertTrue(html.contains("Este presupuesto ha caducado"));
        assertTrue(html.contains("amplía la fecha de validez"));
        assertTrue(html.contains("badge-warning text-dark"));
    }

    private static Map<String, Object> modeloVer(Presupuesto p, boolean clienteEmpresa, String nif) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("titulo", "Presupuesto " + p.getNumero());
        m.put("presupuesto", p);
        m.put("lineas", lineas());
        m.put("estadoVisible", p.getEstadoVisible());
        m.put("transiciones", p.getEstado().destinosPermitidos());
        m.put("puedeEditar", p.getEstado().permiteEdicion());
        m.put("puedeEliminar", p.getEstado() == EstadoPresupuesto.BORRADOR);
        m.put("clienteEmpresa", clienteEmpresa);
        m.put("nifCliente", nif);
        return m;
    }

    // ------------------------------------------------------------------ ficha del cliente

    @Test
    void fichaClienteTienePestanaDePresupuestos() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("titulo", "Cliente");
        m.put("cliente", particular());
        String html = render("ver", m);
        assertTrue(html.contains("href=\"#presupuestosCliente\""));
        assertTrue(html.contains("id=\"tablePresupuestosCliente\""));
        assertTrue(html.contains("/api/presupuesto/listarPorCliente"));
        assertTrue(html.contains("href=\"/presupuestos/form?clienteId=1\""));
        assertEquals(1, contar(html, "id=\"clienteId\""), "Sin ids duplicados");
    }

    private static int contar(String texto, String buscado) {
        int n = 0;
        for (int i = texto.indexOf(buscado); i >= 0; i = texto.indexOf(buscado, i + buscado.length())) n++;
        return n;
    }
}
