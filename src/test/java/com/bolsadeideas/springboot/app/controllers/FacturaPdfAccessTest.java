package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import com.bolsadeideas.springboot.app.models.service.FacturaPdfService;
import com.bolsadeideas.springboot.app.models.service.IClienteService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class FacturaPdfAccessTest {
    @AfterEach
    void limpiarTenant() { TenantContext.clear(); }

    @Test
    void entregaElPdfOriginalGuardado() {
        TenantContext.setCurrentTenant(1L);
        Empresa empresa = new Empresa();
        empresa.setId(1L);
        Factura factura = new Factura();
        factura.setEmpresa(empresa);
        byte[] original = new byte[]{1, 2, 3};
        factura.setPdfEmitido(original);
        IClienteService clientes = mock(IClienteService.class);
        FacturaPdfService pdf = mock(FacturaPdfService.class);
        when(clientes.findFacturaById(42L)).thenReturn(factura);
        FacturaController controller = new FacturaController();
        ReflectionTestUtils.setField(controller, "clienteService", clientes);
        ReflectionTestUtils.setField(controller, "facturaPdfService", pdf);
        assertArrayEquals(original, controller.imprimirPdf(42L, false).getBody());
        verifyNoInteractions(pdf);
    }

    @Test
    void noExponeFacturaDeOtraEmpresa() {
        TenantContext.setCurrentTenant(1L);
        Empresa otraEmpresa = new Empresa();
        otraEmpresa.setId(2L);
        Factura factura = new Factura();
        factura.setEmpresa(otraEmpresa);
        IClienteService clientes = mock(IClienteService.class);
        FacturaPdfService pdf = mock(FacturaPdfService.class);
        when(clientes.findFacturaById(42L)).thenReturn(factura);
        FacturaController controller = new FacturaController();
        ReflectionTestUtils.setField(controller, "clienteService", clientes);
        ReflectionTestUtils.setField(controller, "facturaPdfService", pdf);
        assertEquals(HttpStatus.NOT_FOUND, controller.imprimirPdf(42L, false).getStatusCode());
        assertEquals(HttpStatus.NOT_FOUND, controller.imprimirPdf(42L, true).getStatusCode());
        verifyNoInteractions(pdf);
    }

    @Test
    void descargarDevuelveAttachmentYSinParametroInline() {
        TenantContext.setCurrentTenant(1L);
        Empresa empresa = new Empresa();
        empresa.setId(1L);
        Factura factura = new Factura();
        factura.setEmpresa(empresa);
        factura.setPdfEmitido(new byte[]{1});
        IClienteService clientes = mock(IClienteService.class);
        when(clientes.findFacturaById(42L)).thenReturn(factura);
        FacturaController controller = new FacturaController();
        ReflectionTestUtils.setField(controller, "clienteService", clientes);
        ReflectionTestUtils.setField(controller, "facturaPdfService", mock(FacturaPdfService.class));
        assertEquals("attachment; filename=\"factura-42.pdf\"",
                controller.imprimirPdf(42L, true).getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION));
        assertTrue(controller.imprimirPdf(42L, false).getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION).startsWith("inline"));
    }
}
