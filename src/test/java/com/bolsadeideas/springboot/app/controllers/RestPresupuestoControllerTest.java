package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.IClienteDao;
import com.bolsadeideas.springboot.app.models.dao.IProductoDao;
import com.bolsadeideas.springboot.app.models.dao.PedidoDao;
import com.bolsadeideas.springboot.app.models.dao.PresupuestoDao;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.EstadoPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import com.bolsadeideas.springboot.app.models.service.FacturaFiscalService;
import com.bolsadeideas.springboot.app.models.service.NumeracionPresupuestoService;
import com.bolsadeideas.springboot.app.models.service.PresupuestoCalculoService;
import com.bolsadeideas.springboot.app.models.service.PresupuestoService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** P-117 criterio 14: JSON de la ficha del cliente, solo dentro de la empresa actual. */
class RestPresupuestoControllerTest {
    PresupuestoDao presupuestos;
    IClienteDao clientes;
    RestPresupuestoController controller;

    @BeforeEach
    void preparar() {
        TenantContext.setCurrentTenant(1L);
        presupuestos = mock(PresupuestoDao.class);
        clientes = mock(IClienteDao.class);
        FacturaFiscalService fiscal = new FacturaFiscalService();
        PresupuestoService servicio = new PresupuestoService(presupuestos, clientes, mock(IProductoDao.class),
                mock(PedidoDao.class), mock(NumeracionPresupuestoService.class), new PresupuestoCalculoService(fiscal), fiscal);
        controller = new RestPresupuestoController(servicio);
        when(clientes.findByIdAndEmpresaId(anyLong(), anyLong())).thenReturn(Optional.empty());
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    @Test
    void clienteDeOtraEmpresaDevuelveDataVacio() {
        // El cliente 50 existe, pero en la empresa 2: no aparece para la empresa 1.
        when(clientes.findByIdAndEmpresaId(50L, 2L)).thenReturn(Optional.of(new Cliente()));
        Map<String, Object> r = controller.listarPorCliente(50L, 0, 500);
        assertEquals(List.of(), r.get("data"));
        assertEquals(0L, r.get("recordsTotal"));
        assertEquals(0L, r.get("recordsFiltered"));
        verify(presupuestos, never()).findByEmpresaIdAndClienteId(anyLong(), anyLong(), any(Pageable.class));
    }

    @Test
    void clientePropioDevuelvePresupuestosDeLaEmpresa() {
        Cliente cliente = new Cliente();
        cliente.setId(10L);
        when(clientes.findByIdAndEmpresaId(10L, 1L)).thenReturn(Optional.of(cliente));
        Presupuesto p = new Presupuesto();
        p.setId(7L);
        p.setNumero("PR-2026-000003");
        p.setEstado(EstadoPresupuesto.ENVIADO);
        p.setFechaEmision(LocalDate.of(2026, 1, 1));
        p.setFechaValidez(LocalDate.of(2026, 1, 31));
        p.setTotal(new BigDecimal("121.00"));
        when(presupuestos.findByEmpresaIdAndClienteId(eq(1L), eq(10L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(p)));
        Map<String, Object> r = controller.listarPorCliente(10L, 0, 500);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> data = (List<Map<String, Object>>) r.get("data");
        assertEquals(1, data.size());
        assertEquals("PR-2026-000003", data.get(0).get("numero"));
        assertEquals("CADUCADO", data.get(0).get("estado"), "validez pasada: se muestra caducado");
        assertEquals(new BigDecimal("121.00"), data.get(0).get("total"));
        assertEquals(1L, r.get("recordsTotal"));
    }
}
