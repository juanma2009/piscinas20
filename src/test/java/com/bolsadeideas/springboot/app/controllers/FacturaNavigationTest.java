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

    @Test
    void facturaEmitidaAbreFormularioOriginalEnSoloLectura() {
        TenantContext.setCurrentTenant(1L);
        IClienteService clientes = mock(IClienteService.class);
        FacturaFiscalService fiscal = mock(FacturaFiscalService.class);
        GestorService gestor = mock(GestorService.class);
        HttpServletRequest request = mock(HttpServletRequest.class);
        Empresa empresa = new Empresa();
        empresa.setId(1L);
        Factura factura = new Factura();
        factura.setId(42L);
        factura.setEmpresa(empresa);
        // Como la factura 68 de producción: base 56, cuota 11,76 y total guardado sin IVA (56).
        ItemFactura linea = new ItemFactura();
        linea.setCantidad(1);
        linea.setPrecioEmitido(56.0);
        factura.addItemFactura(linea);
        factura.setIva(21.0);
        factura.setIvaTotal(11.76);
        factura.setTotal(56.0);
        when(clientes.findFacturaById(42L)).thenReturn(factura);
        when(request.getRequestURI()).thenReturn("/facturas/ver/42");
        FacturaController controller = new FacturaController();
        ReflectionTestUtils.setField(controller, "clienteService", clientes);
        ReflectionTestUtils.setField(controller, "facturaFiscalService", fiscal);
        ReflectionTestUtils.setField(controller, "gestorService", gestor);
        ReflectionTestUtils.setField(controller, "request", request);
        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("factura/form", controller.ver(42L, model, new RedirectAttributesModelMap()));
        assertEquals(true, model.get("modoVista"));
        // P-133: la pantalla calcula el total a pagar (base + IVA − retención), no usa el total guardado.
        assertEquals(67.76, model.get("totalConImpuestos"));
        assertEquals(56.0, model.get("total"));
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
