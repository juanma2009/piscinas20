package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.service.GestorService;
import com.bolsadeideas.springboot.app.models.service.IClienteService;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.ItemFactura;
import com.bolsadeideas.springboot.app.models.service.FacturaFiscalService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import org.springframework.ui.ExtendedModelMap;
import javax.servlet.http.HttpServletRequest;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FacturaNavigationTest {
    @AfterEach
    void limpiarEmpresa() { TenantContext.clear(); }

    private FacturaController controllerCon(IClienteService clientes) {
        FacturaController controller = new FacturaController();
        ReflectionTestUtils.setField(controller, "clienteService", clientes);
        ReflectionTestUtils.setField(controller, "facturaFiscalService", mock(FacturaFiscalService.class));
        ReflectionTestUtils.setField(controller, "gestorService", mock(GestorService.class));
        ReflectionTestUtils.setField(controller, "request", mock(HttpServletRequest.class));
        return controller;
    }

    private Factura facturaDeEmpresa(long empresaId) {
        Empresa empresa = new Empresa();
        empresa.setId(empresaId);
        Factura factura = new Factura();
        factura.setId(42L);
        factura.setEmpresa(empresa);
        return factura;
    }

    @Test
    void facturaEmitidaAbreDetalle() {
        TenantContext.setCurrentTenant(1L);
        IClienteService clientes = mock(IClienteService.class);
        Factura factura = facturaDeEmpresa(1L);
        // Como la factura 68 de producción: base 56, cuota 11,76 y total guardado sin IVA (56).
        ItemFactura linea = new ItemFactura();
        linea.setCantidad(1);
        linea.setPrecioEmitido(56.0);
        factura.addItemFactura(linea);
        factura.setIva(21.0);
        factura.setIvaTotal(11.76);
        factura.setTotal(56.0);
        factura.setEnviadoagestor("NO");
        when(clientes.findFacturaById(42L)).thenReturn(factura);
        FacturaController controller = controllerCon(clientes);
        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("factura/detalle", controller.ver(42L, model, new RedirectAttributesModelMap()));
        // P-133: la pantalla calcula el total a pagar (base + IVA − retención), no usa el total guardado.
        assertEquals(67.76, model.get("totalConImpuestos"));
        assertEquals(false, model.get("contabilizada"));
        assertSame(factura, model.get("factura"));
        assertEquals("FACTURA Nº 42", model.get("titulo"));
        assertFalse(model.containsAttribute("modoVista"));
        assertFalse(model.containsAttribute("total"));
    }

    @Test
    void contabilizadaSegunEnviadoAGestor() {
        TenantContext.setCurrentTenant(1L);
        IClienteService clientes = mock(IClienteService.class);
        Factura factura = facturaDeEmpresa(1L);
        when(clientes.findFacturaById(42L)).thenReturn(factura);
        FacturaController controller = controllerCon(clientes);

        factura.setEnviadoagestor(null);
        ExtendedModelMap model = new ExtendedModelMap();
        controller.ver(42L, model, new RedirectAttributesModelMap());
        assertEquals(false, model.get("contabilizada"));

        factura.setEnviadoagestor("SI");
        model = new ExtendedModelMap();
        controller.ver(42L, model, new RedirectAttributesModelMap());
        assertEquals(true, model.get("contabilizada"));
    }

    @Test
    void facturaDeOtraEmpresaRedirigeSinDatos() {
        TenantContext.setCurrentTenant(1L);
        IClienteService clientes = mock(IClienteService.class);
        when(clientes.findFacturaById(42L)).thenReturn(facturaDeEmpresa(2L));
        FacturaController controller = controllerCon(clientes);
        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("redirect:/facturas/listarFacturasSinContabilizar",
                controller.ver(42L, model, new RedirectAttributesModelMap()));
        assertFalse(model.containsAttribute("factura"));
    }

    @Test
    void noEliminaFacturaParticularNumerada() {
        IClienteService clientes = mock(IClienteService.class);
        Factura factura = new Factura();
        factura.setSerieFactura("P");
        when(clientes.findFacturaById(42L)).thenReturn(factura);
        FacturaController controller = new FacturaController();
        ReflectionTestUtils.setField(controller, "clienteService", clientes);
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        assertEquals("redirect:/facturas/ver/42", controller.eliminar(42L, flash));
        assertTrue(flash.getFlashAttributes().containsKey("error"));
        verify(clientes, never()).deleteFactura(anyLong());
    }

    @Test
    void envioDesdeFacturaConservaDetalleYMensajeDeError() throws Exception {
        TenantContext.setCurrentTenant(1L);
        GestorService gestor = mock(GestorService.class);
        FacturaController controller = new FacturaController();
        ReflectionTestUtils.setField(controller, "gestorService", gestor);
        when(gestor.coincideDestinatario(1L, 7L, "Gestoría Azul", "gestor@example.test")).thenReturn(true);
        doThrow(new IllegalStateException("Fallo SMTP")).when(gestor).enviarFacturas(1L, List.of(42L));
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();
        assertEquals("redirect:/facturas/ver/42", controller.crearConta(42L, true, 7L, "Gestoría Azul", "gestor@example.test", flash));
        assertEquals("Fallo SMTP", flash.getFlashAttributes().get("error"));
        assertFalse(flash.getFlashAttributes().containsKey("success"));
    }

    @Test
    void reenvioDesdeFacturaConservaDetalleYConfirmacion() throws Exception {
        TenantContext.setCurrentTenant(1L);
        GestorService gestor = mock(GestorService.class);
        FacturaController controller = new FacturaController();
        ReflectionTestUtils.setField(controller, "gestorService", gestor);
        when(gestor.coincideDestinatario(1L, 7L, "Gestoría Azul", "gestor@example.test")).thenReturn(true);
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();
        assertEquals("redirect:/facturas/ver/42", controller.reenviarGestor(42L, true, 7L, "Gestoría Azul", "gestor@example.test", flash));
        verify(gestor).reenviarFactura(1L, 42L);
        assertTrue(flash.getFlashAttributes().containsKey("success"));
    }

    @Test
    void detieneEnvioSiCambioElDestinatario() throws Exception {
        TenantContext.setCurrentTenant(1L);
        GestorService gestor = mock(GestorService.class);
        FacturaController controller = new FacturaController();
        ReflectionTestUtils.setField(controller, "gestorService", gestor);
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();
        assertEquals("redirect:/facturas/ver/42", controller.crearConta(42L, true, 7L, "Anterior", "antiguo@example.test", flash));
        assertTrue(flash.getFlashAttributes().get("error").toString().contains("han cambiado"));
        verify(gestor, never()).enviarFacturas(anyLong(), anyCollection());
    }
}
