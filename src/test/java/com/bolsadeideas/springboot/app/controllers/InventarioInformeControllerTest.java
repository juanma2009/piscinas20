package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.CompraInventarioRepository;
import com.bolsadeideas.springboot.app.models.dao.GastoTallerRepository;
import com.bolsadeideas.springboot.app.models.dao.IProductoDao;
import com.bolsadeideas.springboot.app.models.dao.MovimientoStockRepository;
import com.bolsadeideas.springboot.app.models.dao.OrdenProduccionRepository;
import com.bolsadeideas.springboot.app.models.dto.InformeInventario;
import com.bolsadeideas.springboot.app.models.service.IDashboardService;
import com.bolsadeideas.springboot.app.models.service.InformeInventarioPdfService;
import com.bolsadeideas.springboot.app.models.service.InformeInventarioService;
import com.bolsadeideas.springboot.app.models.service.InventarioJoyeriaService;
import com.bolsadeideas.springboot.app.models.service.PedidoService;
import com.bolsadeideas.springboot.app.models.service.ProveedorService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import ch.qos.logback.classic.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.ExtendedModelMap;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** P-130 criterios 2, 3, 9 y 13: endpoint del informe PDF y KPI del dashboard. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class InventarioInformeControllerTest {
    private static final Long EMPRESA = 7L;

    @Mock CompraInventarioRepository compraRepo;
    @Mock MovimientoStockRepository movimientoRepo;
    @Mock IProductoDao productoDao;
    @Mock ProveedorService proveedorService;
    @Mock InventarioJoyeriaService joyeriaService;
    @Mock OrdenProduccionRepository ordenRepo;
    @Mock PedidoService pedidoService;
    @Mock IDashboardService dashboardService;
    @Mock GastoTallerRepository gastoTallerRepo;
    @Mock InformeInventarioService informeService;
    @Mock InformeInventarioPdfService informePdfService;
    @InjectMocks InventarioController controller;

    private final Principal principal = () -> "admin";

    @BeforeEach
    void tenant() {
        TenantContext.setCurrentTenant(EMPRESA);
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    @Test
    void pdfDevuelveAdjuntoConCabeceras() {
        InformeInventario informe = informe();
        when(informeService.generar(true, true, false, "admin")).thenReturn(informe);
        byte[] bytes = "%PDF-1.4".getBytes();
        when(informePdfService.generar(informe)).thenReturn(bytes);

        ResponseEntity<byte[]> r = controller.informePdf(true, true, false, principal);

        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals(MediaType.APPLICATION_PDF, r.getHeaders().getContentType());
        assertEquals("attachment; filename=\"inventario-2026-12-11.pdf\"", r.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION));
        assertEquals("private, no-store", r.getHeaders().getFirst(HttpHeaders.CACHE_CONTROL));
        assertArrayEquals(bytes, r.getBody());
    }

    @Test
    void sinSeccionesDa400SinGenerar() {
        ResponseEntity<byte[]> r = controller.informePdf(false, false, true, principal);
        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode());
        verifyNoInteractions(informeService, informePdfService);
    }

    @Test
    void falloDelPdfDa500YRegistraLaEmpresa() {
        InformeInventario informe = informe();
        when(informeService.generar(anyBoolean(), anyBoolean(), anyBoolean(), any())).thenReturn(informe);
        when(informePdfService.generar(informe)).thenThrow(new IllegalStateException("No se pudo generar el PDF del inventario"));
        try (LogCaptura log = new LogCaptura(InventarioController.class)) {
            ResponseEntity<byte[]> r = controller.informePdf(true, false, false, principal);
            assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, r.getStatusCode());
            assertTrue(log.hayEventoConTraza(Level.ERROR));
        }
    }

    @Test
    void sinEmpresaPropagaAccessDenied() {
        when(informeService.generar(anyBoolean(), anyBoolean(), anyBoolean(), any()))
                .thenThrow(new AccessDeniedException("Empresa no identificada"));
        assertThrows(AccessDeniedException.class, () -> controller.informePdf(true, true, false, principal));
        verifyNoInteractions(informePdfService);
    }

    @Test
    void dashboardAnadeValorInventarioDelServicio() {
        when(informeService.valorTotal(EMPRESA)).thenReturn(1234.56);
        ExtendedModelMap model = new ExtendedModelMap();
        assertEquals("inventario/dashboard", controller.dashboard(model));
        assertEquals(1234.56, (Double) model.get("valorInventario"), 0.0);
        verify(productoDao).findByEmpresaIdAndCantidadLessThan(EMPRESA, InformeInventarioService.UMBRAL_STOCK_BAJO);
    }

    @Test
    void apiKpiUsaElUmbralUnicoYDevuelveValorInventario() {
        when(informeService.valorTotal(EMPRESA)).thenReturn(10.5);
        when(informeService.stockBajoCount(EMPRESA)).thenReturn(3L);
        Map<String, Object> kpi = controller.kpiJson().getBody();
        assertNotNull(kpi);
        assertEquals(3L, kpi.get("stockBajoCount"));
        assertEquals(10.5, kpi.get("valorInventario"));
        verify(productoDao, never()).findByEmpresaIdAndCantidadLessThan(eq(EMPRESA), any());
    }

    private static InformeInventario informe() {
        InformeInventario i = new InformeInventario();
        i.setEmpresaId(EMPRESA);
        i.setFechaHora(LocalDateTime.of(2026, 12, 11, 10, 32));
        return i;
    }
}
