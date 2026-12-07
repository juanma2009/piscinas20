package com.bolsadeideas.springboot.app.controllers;

import ch.qos.logback.classic.Level;
import com.bolsadeideas.springboot.app.models.service.GestorService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** P-116: los fallos al enviar/reenviar al gestor se registran y el flash "error" nunca queda vacío. */
class FacturaGestorErroresTest {

    private static final String SIN_GESTOR = "Configure un gestor activo antes de enviar documentación.";

    private GestorService gestor;
    private FacturaController controller;

    @BeforeEach
    void preparar() {
        TenantContext.setCurrentTenant(1L);
        gestor = mock(GestorService.class);
        controller = new FacturaController();
        ReflectionTestUtils.setField(controller, "gestorService", gestor);
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    @Test
    void envioConErrorSinMensajeUsaTextoFijoYRegistraError() throws Exception {
        doThrow(new RuntimeException()).when(gestor).enviarFacturas(1L, List.of(42L));
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        boolean hayError;
        try (LogCaptura log = new LogCaptura(FacturaController.class)) {
            controller.enviarSeleccionadas(List.of(42L), flash);
            hayError = log.hayEventoConTraza(Level.ERROR);
        }

        assertEquals("No se pudieron enviar las facturas al gestor. Inténtalo de nuevo o contacta con soporte.",
                flash.getFlashAttributes().get("error"));
        assertTrue(hayError);
    }

    @Test
    void envioRechazadoPorNegocioMantieneMensajeYRegistraWarn() throws Exception {
        doThrow(new IllegalStateException(SIN_GESTOR)).when(gestor).enviarFacturas(1L, List.of(42L));
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        boolean hayWarn;
        try (LogCaptura log = new LogCaptura(FacturaController.class)) {
            controller.enviarSeleccionadas(List.of(42L), flash);
            hayWarn = log.hayEvento(Level.WARN);
        }

        assertEquals(SIN_GESTOR, flash.getFlashAttributes().get("error"));
        assertTrue(hayWarn);
    }

    @Test
    void reenvioConErrorSinMensajeUsaTextoFijoYRegistraError() throws Exception {
        doThrow(new RuntimeException()).when(gestor).reenviarFactura(1L, 42L);
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String vista;
        boolean hayError;
        try (LogCaptura log = new LogCaptura(FacturaController.class)) {
            vista = controller.reenviarGestor(42L, false, null, null, null, flash);
            hayError = log.hayEventoConTraza(Level.ERROR);
        }

        assertEquals("redirect:/facturas/listarFacturasContabilizadas", vista);
        assertEquals("No se pudo reenviar la factura al gestor. Inténtalo de nuevo o contacta con soporte.",
                flash.getFlashAttributes().get("error"));
        assertTrue(hayError);
    }

    @Test
    void reenvioRechazadoPorNegocioMantieneMensajeYRegistraWarn() throws Exception {
        doThrow(new IllegalStateException(SIN_GESTOR)).when(gestor).reenviarFactura(1L, 42L);
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        boolean hayWarn;
        try (LogCaptura log = new LogCaptura(FacturaController.class)) {
            controller.reenviarGestor(42L, false, null, null, null, flash);
            hayWarn = log.hayEvento(Level.WARN);
        }

        assertEquals(SIN_GESTOR, flash.getFlashAttributes().get("error"));
        assertTrue(hayWarn);
    }
}
