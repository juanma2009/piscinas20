package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dto.FiltroPresupuesto;
import com.bolsadeideas.springboot.app.models.dto.LineaPresupuestoForm;
import com.bolsadeideas.springboot.app.models.dto.PresupuestoForm;
import com.bolsadeideas.springboot.app.models.dto.PresupuestoGuardado;
import com.bolsadeideas.springboot.app.models.entity.EstadoPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import com.bolsadeideas.springboot.app.models.service.PresupuestoPdfService;
import com.bolsadeideas.springboot.app.models.service.PresupuestoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * P-117: nombres de campos del formulario y de los filtros que espera el controlador
 * (MockMvc standalone, sin renderizar plantillas).
 */
class PresupuestoControllerBindingTest {
    PresupuestoService servicio;
    MockMvc mvc;

    @BeforeEach
    void preparar() {
        servicio = mock(PresupuestoService.class);
        mvc = MockMvcBuilders.standaloneSetup(new PresupuestoController(servicio, mock(PresupuestoPdfService.class))).build();
    }

    @Test
    @SuppressWarnings("unchecked")
    void postFormBindeaCamposPermitidosYLineas() throws Exception {
        Presupuesto guardado = new Presupuesto();
        guardado.setId(5L);
        guardado.setNumero("PR-2026-000005");
        when(servicio.guardar(any(), any())).thenReturn(new PresupuestoGuardado(guardado, true, null));

        mvc.perform(post("/presupuestos/form")
                        .param("clienteId", "10")
                        .param("pedidoId", "30")
                        .param("fechaEmision", "09/12/2026")
                        .param("fechaValidez", "2027-01-08")
                        .param("ivaPorcentaje", "10")
                        .param("retencionIrpf", "")
                        .param("concepto", "Restauración")
                        .param("observaciones", "Obs")
                        .param("condiciones", "Cond")
                        .param("estado", "ACEPTADO")          // no existe en el DTO: se ignora
                        .param("numero", "PR-1999-999999")   // no existe en el DTO: se ignora
                        .param("total", "1")                 // no existe en el DTO: se ignora
                        .param("linea_producto[]", "20", "21")
                        .param("linea_cantidad[]", "1,5", "2")
                        .param("linea_precio[]", "100", "12.50")
                        .param("linea_descuento[]", "", "10"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/presupuestos/ver/5"))
                .andExpect(flash().attribute("success", "Presupuesto PR-2026-000005 creado."));

        ArgumentCaptor<PresupuestoForm> datos = ArgumentCaptor.forClass(PresupuestoForm.class);
        ArgumentCaptor<List<LineaPresupuestoForm>> lineas = ArgumentCaptor.forClass(List.class);
        verify(servicio).guardar(datos.capture(), lineas.capture());
        PresupuestoForm d = datos.getValue();
        assertEquals(10L, d.getClienteId());
        assertEquals(30L, d.getPedidoId());
        assertEquals(LocalDate.of(2026, 12, 9), d.getFechaEmision());
        assertEquals(LocalDate.of(2027, 1, 8), d.getFechaValidez());
        assertEquals(0, new BigDecimal("10").compareTo(d.getIvaPorcentaje()));
        assertNull(d.getRetencionIrpf());
        assertEquals("Restauración", d.getConcepto());
        assertEquals("Obs", d.getObservaciones());
        assertEquals("Cond", d.getCondiciones());
        assertNull(d.getId());
        assertEquals(2, lineas.getValue().size());
        assertEquals(20L, lineas.getValue().get(0).getProductoId());
        assertEquals(0, new BigDecimal("1.5").compareTo(lineas.getValue().get(0).getCantidad()));
        assertEquals(0, BigDecimal.ZERO.compareTo(lineas.getValue().get(0).getDescuento()));
        assertEquals(0, new BigDecimal("12.50").compareTo(lineas.getValue().get(1).getPrecio()));
        assertEquals(0, BigDecimal.TEN.compareTo(lineas.getValue().get(1).getDescuento()));
    }

    @Test
    void fechaMalFormadaVuelveAlFormularioSinGuardar() throws Exception {
        when(servicio.nuevo(any())).thenReturn(new Presupuesto());
        mvc.perform(post("/presupuestos/form").param("clienteId", "10").param("fechaEmision", "no-es-fecha"))
                .andExpect(status().isOk())
                .andExpect(view().name("presupuesto/form"))
                .andExpect(model().attributeExists("errores", "presupuesto", "lineas", "clientes", "pedidos", "tiposIva"));
        verify(servicio, never()).guardar(any(), any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void erroresDeValidacionRepintanLineasConConceptoDelServidor() throws Exception {
        when(servicio.nuevo(any())).thenReturn(new Presupuesto());
        when(servicio.guardar(any(), any())).thenThrow(new com.bolsadeideas.springboot.app.models.service
                .PresupuestoValidacionException(List.of("Línea 1: la cantidad debe ser mayor que 0.")));
        doAnswer(inv -> {
            List<LineaPresupuestoForm> l = inv.getArgument(1);
            l.forEach(x -> x.setConcepto("Anillo de oro"));
            return null;
        }).when(servicio).completarLineas(any(), any());
        when(servicio.clientesDeEmpresa()).thenReturn(List.of());
        when(servicio.idsClientesEmpresa(any())).thenReturn(java.util.Set.of(2L));

        mvc.perform(post("/presupuestos/form").param("clienteId", "10")
                        .param("linea_producto[]", "20").param("linea_cantidad[]", "0")
                        .param("linea_precio[]", "10").param("linea_descuento[]", "0")
                        .param("linea_concepto[]", "TEXTO DEL NAVEGADOR"))
                .andExpect(status().isOk())
                .andExpect(view().name("presupuesto/form"))
                .andExpect(model().attribute("clientesEmpresa", java.util.Set.of(2L)));
        ArgumentCaptor<List<LineaPresupuestoForm>> lineas = ArgumentCaptor.forClass(List.class);
        verify(servicio).completarLineas(org.mockito.ArgumentMatchers.isNull(), lineas.capture());
        assertEquals("Anillo de oro", lineas.getValue().get(0).getConcepto());
    }

    @Test
    void listarBindeaFiltrosYConservaLosEnLaPaginacion() throws Exception {
        when(servicio.buscar(any(), any())).thenReturn(Page.empty(Pageable.ofSize(10)));
        mvc.perform(get("/presupuestos/listar")
                        .param("cliente", "10").param("estado", "CADUCADO")
                        .param("desde", "2026-01-01").param("hasta", "31/12/2026").param("numero", "0001"))
                .andExpect(status().isOk())
                .andExpect(view().name("presupuesto/listar"))
                .andExpect(model().attributeExists("presupuestos", "page", "filtro", "clientes", "estados"));
        ArgumentCaptor<FiltroPresupuesto> filtro = ArgumentCaptor.forClass(FiltroPresupuesto.class);
        verify(servicio).buscar(filtro.capture(), any());
        FiltroPresupuesto f = filtro.getValue();
        assertEquals(10L, f.getCliente());
        assertEquals(EstadoPresupuesto.CADUCADO, f.getEstado());
        assertEquals(LocalDate.of(2026, 1, 1), f.getDesde());
        assertEquals(LocalDate.of(2026, 12, 31), f.getHasta());
        assertEquals("/presupuestos/listar?cliente=10&estado=CADUCADO&desde=2026-01-01&hasta=2026-12-31&numero=0001",
                f.urlListado("/presupuestos/listar"));
    }

    @Test
    void estadoInvalidoEnFiltroSeIgnora() throws Exception {
        when(servicio.buscar(any(), any())).thenReturn(Page.empty(Pageable.ofSize(10)));
        mvc.perform(get("/presupuestos/listar").param("estado", "NOEXISTE"))
                .andExpect(status().isOk())
                .andExpect(view().name("presupuesto/listar"));
    }
}
