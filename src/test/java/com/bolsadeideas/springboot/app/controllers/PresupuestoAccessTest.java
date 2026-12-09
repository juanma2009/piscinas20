package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dto.PresupuestoForm;
import com.bolsadeideas.springboot.app.models.dto.PresupuestoGuardado;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.EstadoPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import com.bolsadeideas.springboot.app.models.service.PresupuestoPdfService;
import com.bolsadeideas.springboot.app.models.service.PresupuestoService;
import com.bolsadeideas.springboot.app.models.service.PresupuestoValidacionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

/**
 * P-117 criterio 13: un presupuesto de otra empresa (el servicio devuelve null o lanza
 * AccessDeniedException) da 404 en el PDF y redirección al listado con el flash en el resto.
 */
class PresupuestoAccessTest {
    private static final Long AJENO = 999L;

    PresupuestoService servicio;
    PresupuestoPdfService pdf;
    PresupuestoController controller;

    @BeforeEach
    void preparar() {
        servicio = mock(PresupuestoService.class);
        pdf = mock(PresupuestoPdfService.class);
        controller = new PresupuestoController(servicio, pdf);
        when(servicio.obtener(AJENO)).thenReturn(null);
        when(servicio.cambiarEstado(eqLong(AJENO), any())).thenThrow(new AccessDeniedException(PresupuestoService.NO_EXISTE));
        when(servicio.duplicar(AJENO)).thenThrow(new AccessDeniedException(PresupuestoService.NO_EXISTE));
        doThrow(new AccessDeniedException(PresupuestoService.NO_EXISTE)).when(servicio).eliminar(AJENO);
    }

    private static Long eqLong(Long v) {
        return org.mockito.ArgumentMatchers.eq(v);
    }

    @Test
    void pdfDeOtraEmpresaDa404SinGenerar() {
        assertEquals(HttpStatus.NOT_FOUND, controller.pdf(AJENO).getStatusCode());
        verifyNoInteractions(pdf);
    }

    @Test
    void pdfSinTenantDa404() {
        when(servicio.obtener(5L)).thenThrow(new AccessDeniedException("Empresa no identificada"));
        assertEquals(HttpStatus.NOT_FOUND, controller.pdf(5L).getStatusCode());
        verifyNoInteractions(pdf);
    }

    @Test
    void pdfPropioDevuelvePdfInlineYNoStore() {
        Presupuesto p = propio(EstadoPresupuesto.BORRADOR);
        byte[] bytes = "%PDF-1.4".getBytes();
        when(pdf.generar(p)).thenReturn(bytes);
        ResponseEntity<byte[]> r = controller.pdf(1L);
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals(MediaType.APPLICATION_PDF, r.getHeaders().getContentType());
        assertEquals("inline; filename=\"presupuesto-PR-2026-000001.pdf\"", r.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION));
        assertEquals("private, no-store", r.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL));
        assertArrayEquals(bytes, r.getBody());
    }

    @Test
    void pdfConErrorDa500() {
        Presupuesto p = propio(EstadoPresupuesto.BORRADOR);
        when(pdf.generar(p)).thenThrow(new IllegalStateException("No se pudo generar el PDF del presupuesto"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, controller.pdf(1L).getStatusCode());
    }

    @Test
    void verDeOtraEmpresaRedirigeAlListado() {
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();
        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("redirect:/presupuestos/listar", controller.ver(AJENO, model, flash));
        assertNoExiste(flash);
        assertFalse(model.containsAttribute("presupuesto"));
    }

    @Test
    void editarDeOtraEmpresaRedirigeAlListado() {
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();
        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("redirect:/presupuestos/listar", controller.editar(AJENO, model, flash));
        assertNoExiste(flash);
        assertFalse(model.containsAttribute("presupuesto"));
    }

    @Test
    void postEditarDeOtraEmpresaRedirigeAlListado() {
        when(servicio.guardar(any(), any())).thenThrow(new AccessDeniedException(PresupuestoService.NO_EXISTE));
        PresupuestoForm datos = form(AJENO, 10L);
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();
        String vista = controller.guardar(datos, new BeanPropertyBindingResult(datos, "presupuestoForm"),
                new String[]{"20"}, new String[]{"1"}, new String[]{"10"}, new String[]{"0"}, new ExtendedModelMap(), flash);
        assertEquals("redirect:/presupuestos/listar", vista);
        assertNoExiste(flash);
    }

    @Test
    void estadoDuplicarYEliminarDeOtraEmpresaRedirigenAlListado() {
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();
        assertEquals("redirect:/presupuestos/listar", controller.cambiarEstado(AJENO, "ACEPTADO", flash));
        assertNoExiste(flash);

        flash = new RedirectAttributesModelMap();
        assertEquals("redirect:/presupuestos/listar", controller.cambiarEstado(AJENO, "INVENTADO", flash));
        assertNoExiste(flash);

        flash = new RedirectAttributesModelMap();
        assertEquals("redirect:/presupuestos/listar", controller.duplicar(AJENO, flash));
        assertNoExiste(flash);

        flash = new RedirectAttributesModelMap();
        assertEquals("redirect:/presupuestos/listar", controller.eliminar(AJENO, flash));
        assertNoExiste(flash);
        verifyNoInteractions(pdf);
    }

    @Test
    void editarAceptadoRedirigeAVerConError() {
        propio(EstadoPresupuesto.ACEPTADO);
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();
        assertEquals("redirect:/presupuestos/ver/1", controller.editar(1L, new ExtendedModelMap(), flash));
        assertEquals(PresupuestoService.NO_EDITABLE, flash.getFlashAttributes().get("error"));
    }

    @Test
    void transicionInvalidaDaFlashErrorYVuelveAlDetalle() {
        when(servicio.cambiarEstado(1L, EstadoPresupuesto.BORRADOR)).thenThrow(new IllegalStateException("No se puede pasar"));
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();
        assertEquals("redirect:/presupuestos/ver/1", controller.cambiarEstado(1L, "BORRADOR", flash));
        assertEquals("No se puede pasar", flash.getFlashAttributes().get("error"));
    }

    @Test
    void eliminarNoBorradorDaFlashError() {
        doThrow(new IllegalStateException("Solo se pueden eliminar presupuestos en borrador.")).when(servicio).eliminar(1L);
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();
        assertEquals("redirect:/presupuestos/ver/1", controller.eliminar(1L, flash));
        assertNotNull(flash.getFlashAttributes().get("error"));
    }

    @Test
    void validacionVuelveAlFormularioConErrores() {
        when(servicio.guardar(any(), any())).thenThrow(new PresupuestoValidacionException(List.of("Selecciona un cliente.")));
        when(servicio.nuevo(any())).thenAnswer(inv -> {
            Presupuesto p = new Presupuesto();
            p.setFechaEmision(LocalDate.now());
            return p;
        });
        PresupuestoForm datos = new PresupuestoForm();
        ExtendedModelMap model = new ExtendedModelMap();
        String vista = controller.guardar(datos, new BeanPropertyBindingResult(datos, "presupuestoForm"),
                null, null, null, null, model, new RedirectAttributesModelMap());
        assertEquals("presupuesto/form", vista);
        assertEquals(List.of("Selecciona un cliente."), model.get("errores"));
        assertNotNull(model.get("lineas"));
    }

    @Test
    void editarEnviadoGuardaYAvisaDeReenviar() {
        Presupuesto p = propio(EstadoPresupuesto.ENVIADO);
        when(servicio.guardar(any(), any())).thenReturn(new PresupuestoGuardado(p, false, PresupuestoService.AVISO_REENVIAR));
        PresupuestoForm datos = form(1L, 10L);
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();
        String vista = controller.guardar(datos, new BeanPropertyBindingResult(datos, "presupuestoForm"),
                new String[]{"20"}, new String[]{"1"}, new String[]{"10,5"}, new String[]{""}, new ExtendedModelMap(), flash);
        assertEquals("redirect:/presupuestos/ver/1", vista);
        assertEquals(PresupuestoService.AVISO_REENVIAR, flash.getFlashAttributes().get("warning"));
    }

    private static PresupuestoForm form(Long id, Long clienteId) {
        PresupuestoForm f = new PresupuestoForm();
        f.setId(id);
        f.setClienteId(clienteId);
        return f;
    }

    private Presupuesto propio(EstadoPresupuesto estado) {
        Presupuesto p = new Presupuesto();
        p.setId(1L);
        p.setNumero("PR-2026-000001");
        p.setEstado(estado);
        p.setCliente(new Cliente());
        when(servicio.obtener(1L)).thenReturn(p);
        return p;
    }

    private static void assertNoExiste(RedirectAttributesModelMap flash) {
        assertEquals("El presupuesto no existe", flash.getFlashAttributes().get("error"));
    }
}
