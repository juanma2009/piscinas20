package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.IClienteDao;
import com.bolsadeideas.springboot.app.models.dao.IProductoDao;
import com.bolsadeideas.springboot.app.models.dao.PedidoDao;
import com.bolsadeideas.springboot.app.models.dao.PresupuestoDao;
import com.bolsadeideas.springboot.app.models.dto.LineaPresupuestoForm;
import com.bolsadeideas.springboot.app.models.dto.PresupuestoGuardado;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.EstadoPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.ItemPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** P-117: reglas de PresupuestoService con DAOs simulados (empresa actual = 1). */
class PresupuestoServiceTest {
    private static final Long EMPRESA = 1L;

    PresupuestoDao presupuestos;
    IClienteDao clientes;
    IProductoDao productos;
    PedidoDao pedidos;
    NumeracionPresupuestoService numeracion;
    PresupuestoService servicio;

    Cliente cliente;
    Producto producto;

    @BeforeEach
    void preparar() {
        TenantContext.setCurrentTenant(EMPRESA);
        presupuestos = mock(PresupuestoDao.class);
        clientes = mock(IClienteDao.class);
        productos = mock(IProductoDao.class);
        pedidos = mock(PedidoDao.class);
        numeracion = mock(NumeracionPresupuestoService.class);
        FacturaFiscalService fiscal = new FacturaFiscalService();
        servicio = new PresupuestoService(presupuestos, clientes, productos, pedidos, numeracion,
                new PresupuestoCalculoService(fiscal), fiscal);

        cliente = new Cliente();
        cliente.setId(10L);
        cliente.setNombre("Ana");
        producto = new Producto();
        producto.setId(20L);
        producto.setNombre("Anillo de oro");
        producto.setPrecio(100.0);
        producto.setCantidad(3.0);

        when(clientes.findByIdAndEmpresaId(anyLong(), anyLong())).thenReturn(Optional.empty());
        when(clientes.findByIdAndEmpresaId(10L, EMPRESA)).thenReturn(Optional.of(cliente));
        when(productos.findByIdAndEmpresaId(anyLong(), anyLong())).thenReturn(Optional.empty());
        when(productos.findByIdAndEmpresaId(20L, EMPRESA)).thenReturn(Optional.of(producto));
        when(pedidos.findByNpedidoAndEmpresaId(anyLong(), anyLong())).thenReturn(Optional.empty());
        when(presupuestos.findDetalle(anyLong(), anyLong())).thenReturn(Optional.empty());
        when(presupuestos.findByIdAndEmpresaId(anyLong(), anyLong())).thenReturn(Optional.empty());
        when(presupuestos.save(any(Presupuesto.class))).thenAnswer(inv -> {
            Presupuesto p = inv.getArgument(0);
            if (p.getId() == null) p.setId(500L);
            return p;
        });
        doAnswer(inv -> {
            Presupuesto p = inv.getArgument(0);
            p.setEjercicio(p.getFechaEmision().getYear());
            p.setNumeroSerie(7);
            p.setNumero("PR-" + p.getFechaEmision().getYear() + "-000007");
            return null;
        }).when(numeracion).asignar(any(Presupuesto.class), eq(EMPRESA));
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    // ------------------------------------------------------------ alta

    @Test
    void altaValidaCalculaNumeraYGuarda() {
        PresupuestoGuardado r = servicio.guardar(datos(null, 10L, null), List.of(
                new LineaPresupuestoForm(20L, new BigDecimal("2"), new BigDecimal("100"), new BigDecimal("10")),
                new LineaPresupuestoForm(20L, new BigDecimal("1"), new BigDecimal("50"), BigDecimal.ZERO)));
        Presupuesto p = r.getPresupuesto();
        assertTrue(r.isAlta());
        assertNull(r.getAviso());
        assertEquals("PR-2026-000007", p.getNumero());
        assertEquals(EstadoPresupuesto.BORRADOR, p.getEstado());
        assertEquals(EMPRESA, p.getEmpresa().getId());
        assertEquals(new BigDecimal("230.00"), p.getBaseImponible());
        assertEquals(new BigDecimal("48.30"), p.getCuotaIva());
        assertEquals(new BigDecimal("278.30"), p.getTotal());
        assertEquals("Anillo de oro", p.getItems().get(0).getConcepto(), "concepto copiado del producto");
        assertEquals(new BigDecimal("100.00"), p.getItems().get(0).getPrecioUnitario(), "precio editable del formulario");
        assertEquals(2, p.getItems().get(1).getOrden());
        verify(numeracion).asignar(p, EMPRESA);
        verify(presupuestos).save(p);
    }

    @Test
    void nuncaTocaElStockNiGuardaProductos() {
        servicio.guardar(datos(null, 10L, null), List.of(linea()));
        assertEquals(3.0, producto.getCantidad());
        verify(productos, never()).save(any());
        verifyNoMoreInteractionsConProductosSalvoLectura();
    }

    private void verifyNoMoreInteractionsConProductosSalvoLectura() {
        verify(productos, atLeastOnce()).findByIdAndEmpresaId(20L, EMPRESA);
        verifyNoMoreInteractions(productos);
    }

    @Test
    void validacionFallidaNoGuardaNada() {
        Presupuesto d = datos(null, 10L, null);
        d.setIvaPorcentaje(new BigDecimal("7"));
        PresupuestoValidacionException e = assertThrows(PresupuestoValidacionException.class,
                () -> servicio.guardar(d, List.of()));
        assertTrue(e.getErrores().stream().anyMatch(m -> m.contains("IVA")));
        assertTrue(e.getErrores().stream().anyMatch(m -> m.contains("al menos una línea")));
        verify(presupuestos, never()).save(any());
        verifyNoInteractions(numeracion);
    }

    @Test
    void clienteDeOtraEmpresaLanzaAccessDenied() {
        assertThrows(AccessDeniedException.class, () -> servicio.guardar(datos(null, 99L, null), List.of(linea())));
        verify(presupuestos, never()).save(any());
    }

    @Test
    void productoDeOtraEmpresaLanzaAccessDenied() {
        LineaPresupuestoForm ajena = new LineaPresupuestoForm(99L, BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ZERO);
        assertThrows(AccessDeniedException.class, () -> servicio.guardar(datos(null, 10L, null), List.of(ajena)));
        verify(presupuestos, never()).save(any());
    }

    @Test
    void pedidoDeOtraEmpresaLanzaAccessDenied() {
        assertThrows(AccessDeniedException.class, () -> servicio.guardar(datos(null, 10L, 77L), List.of(linea())));
        verify(presupuestos, never()).save(any());
    }

    @Test
    void pedidoDeOtroClienteSeRechaza() {
        Cliente otro = new Cliente();
        otro.setId(11L);
        Pedido pedido = new Pedido();
        pedido.setNpedido(30L);
        pedido.setCliente(otro);
        when(pedidos.findByNpedidoAndEmpresaId(30L, EMPRESA)).thenReturn(Optional.of(pedido));
        PresupuestoValidacionException e = assertThrows(PresupuestoValidacionException.class,
                () -> servicio.guardar(datos(null, 10L, 30L), List.of(linea())));
        assertTrue(e.getErrores().stream().anyMatch(m -> m.contains("no es de ese cliente")));
        verify(presupuestos, never()).save(any());
    }

    @Test
    void pedidoDelMismoClienteSeAsocia() {
        Pedido pedido = new Pedido();
        pedido.setNpedido(30L);
        pedido.setCliente(cliente);
        when(pedidos.findByNpedidoAndEmpresaId(30L, EMPRESA)).thenReturn(Optional.of(pedido));
        Presupuesto p = servicio.guardar(datos(null, 10L, 30L), List.of(linea())).getPresupuesto();
        assertSame(pedido, p.getPedido());
    }

    @Test
    void retencionAParticularSeRechaza() {
        Presupuesto d = datos(null, 10L, null);
        d.setRetencionIrpf(new BigDecimal("15"));
        assertThrows(PresupuestoValidacionException.class, () -> servicio.guardar(d, List.of(linea())));
        verify(presupuestos, never()).save(any());
    }

    @Test
    void sinTenantLanzaAccessDenied() {
        TenantContext.clear();
        assertThrows(AccessDeniedException.class, () -> servicio.guardar(datos(null, 10L, null), List.of(linea())));
        assertThrows(AccessDeniedException.class, () -> servicio.obtener(1L));
        assertThrows(AccessDeniedException.class, () -> servicio.cambiarEstado(1L, EstadoPresupuesto.ENVIADO));
        assertThrows(AccessDeniedException.class, () -> servicio.eliminar(1L));
        assertThrows(AccessDeniedException.class, () -> servicio.duplicar(1L));
        assertThrows(AccessDeniedException.class, () -> servicio.nuevo(null));
        verifyNoInteractions(presupuestos);
    }

    // ------------------------------------------------------------ edición (S3)

    @Test
    void editarEnviadoLoDejaEnviadoYAvisaDeReenviar() {
        Presupuesto guardado = existente(EstadoPresupuesto.ENVIADO);
        PresupuestoGuardado r = servicio.guardar(datos(100L, 10L, null), List.of(
                new LineaPresupuestoForm(20L, new BigDecimal("3"), new BigDecimal("80"), BigDecimal.ZERO)));
        assertFalse(r.isAlta());
        assertEquals(EstadoPresupuesto.ENVIADO, r.getPresupuesto().getEstado());
        assertEquals(PresupuestoService.AVISO_REENVIAR, r.getAviso());
        assertEquals("PR-2026-000001", guardado.getNumero(), "el número no cambia");
        assertEquals("Concepto antiguo", guardado.getItems().get(0).getConcepto(), "se conserva el snapshot");
        assertEquals(1, guardado.getItems().size());
        assertEquals(new BigDecimal("240.00"), guardado.getBaseImponible());
        verifyNoInteractions(numeracion);
    }

    @Test
    void editarBorradorNoAvisa() {
        existente(EstadoPresupuesto.BORRADOR);
        PresupuestoGuardado r = servicio.guardar(datos(100L, 10L, null), List.of(linea()));
        assertNull(r.getAviso());
        assertEquals(EstadoPresupuesto.BORRADOR, r.getPresupuesto().getEstado());
    }

    @Test
    void aceptadoYRechazadoNoSeEditan() {
        for (EstadoPresupuesto estado : new EstadoPresupuesto[]{EstadoPresupuesto.ACEPTADO, EstadoPresupuesto.RECHAZADO}) {
            existente(estado);
            IllegalStateException e = assertThrows(IllegalStateException.class,
                    () -> servicio.guardar(datos(100L, 10L, null), List.of(linea())));
            assertEquals(PresupuestoService.NO_EDITABLE, e.getMessage());
        }
        verify(presupuestos, never()).save(any());
    }

    @Test
    void editarPresupuestoDeOtraEmpresaLanzaAccessDenied() {
        assertThrows(AccessDeniedException.class, () -> servicio.guardar(datos(555L, 10L, null), List.of(linea())));
        verify(presupuestos, never()).save(any());
    }

    // ------------------------------------------------------------ estados (S1)

    @Test
    void transicionesValidasYFechaRespuesta() {
        Presupuesto p = propio(EstadoPresupuesto.BORRADOR);
        servicio.cambiarEstado(100L, EstadoPresupuesto.ENVIADO);
        assertEquals(EstadoPresupuesto.ENVIADO, p.getEstado());
        assertNull(p.getFechaRespuesta());

        servicio.cambiarEstado(100L, EstadoPresupuesto.ACEPTADO);
        assertEquals(EstadoPresupuesto.ACEPTADO, p.getEstado());
        assertNotNull(p.getFechaRespuesta());

        servicio.cambiarEstado(100L, EstadoPresupuesto.BORRADOR); // Reabrir
        assertEquals(EstadoPresupuesto.BORRADOR, p.getEstado());
        assertNull(p.getFechaRespuesta());

        servicio.cambiarEstado(100L, EstadoPresupuesto.RECHAZADO);
        assertEquals(EstadoPresupuesto.RECHAZADO, p.getEstado());
        assertNotNull(p.getFechaRespuesta());

        servicio.cambiarEstado(100L, EstadoPresupuesto.BORRADOR); // Reabrir desde rechazado
        assertEquals(EstadoPresupuesto.BORRADOR, p.getEstado());
        verify(presupuestos, times(5)).save(p);
    }

    @Test
    void transicionesInvalidasNoCambianNada() {
        Object[][] casos = {
                {EstadoPresupuesto.ENVIADO, EstadoPresupuesto.BORRADOR},
                {EstadoPresupuesto.ACEPTADO, EstadoPresupuesto.RECHAZADO},
                {EstadoPresupuesto.RECHAZADO, EstadoPresupuesto.ENVIADO},
                {EstadoPresupuesto.BORRADOR, EstadoPresupuesto.CADUCADO},
                {EstadoPresupuesto.BORRADOR, EstadoPresupuesto.BORRADOR},
                {EstadoPresupuesto.BORRADOR, null},
        };
        for (Object[] caso : casos) {
            Presupuesto p = propio((EstadoPresupuesto) caso[0]);
            assertThrows(IllegalStateException.class, () -> servicio.cambiarEstado(100L, (EstadoPresupuesto) caso[1]),
                    caso[0] + " -> " + caso[1]);
            assertEquals(caso[0], p.getEstado());
        }
        verify(presupuestos, never()).save(any());
    }

    @Test
    void cambiarEstadoDeOtraEmpresaLanzaAccessDenied() {
        assertThrows(AccessDeniedException.class, () -> servicio.cambiarEstado(555L, EstadoPresupuesto.ENVIADO));
        verify(presupuestos, never()).save(any());
    }

    // ------------------------------------------------------------ eliminar y duplicar

    @Test
    void eliminarSoloEnBorrador() {
        Presupuesto borrador = propio(EstadoPresupuesto.BORRADOR);
        servicio.eliminar(100L);
        verify(presupuestos).delete(borrador);

        for (EstadoPresupuesto estado : new EstadoPresupuesto[]{EstadoPresupuesto.ENVIADO, EstadoPresupuesto.ACEPTADO, EstadoPresupuesto.RECHAZADO}) {
            Presupuesto p = propio(estado);
            assertThrows(IllegalStateException.class, () -> servicio.eliminar(100L));
            verify(presupuestos, never()).delete(p);
        }
    }

    @Test
    void eliminarDeOtraEmpresaLanzaAccessDenied() {
        assertThrows(AccessDeniedException.class, () -> servicio.eliminar(555L));
        verify(presupuestos, never()).delete(any(Presupuesto.class));
    }

    @Test
    void duplicarCreaBorradorConNumeroNuevoFechasDeHoyYMismasLineas() {
        Presupuesto origen = existente(EstadoPresupuesto.ACEPTADO);
        Presupuesto copia = servicio.duplicar(100L);
        assertNotSame(origen, copia);
        assertEquals(EstadoPresupuesto.BORRADOR, copia.getEstado());
        assertEquals("PR-" + LocalDate.now().getYear() + "-000007", copia.getNumero());
        assertEquals(LocalDate.now(), copia.getFechaEmision());
        assertEquals(LocalDate.now().plusDays(30), copia.getFechaValidez());
        assertEquals(EMPRESA, copia.getEmpresa().getId());
        assertEquals(1, copia.getItems().size());
        assertEquals("Concepto antiguo", copia.getItems().get(0).getConcepto());
        assertSame(copia, copia.getItems().get(0).getPresupuesto());
        assertEquals(new BigDecimal("100.00"), copia.getBaseImponible());
        assertEquals(EstadoPresupuesto.ACEPTADO, origen.getEstado(), "el original no cambia");
        verify(numeracion).asignar(copia, EMPRESA);
        verify(presupuestos).save(copia);
    }

    @Test
    void duplicarDeOtraEmpresaLanzaAccessDenied() {
        assertThrows(AccessDeniedException.class, () -> servicio.duplicar(555L));
        verify(presupuestos, never()).save(any());
    }

    // ------------------------------------------------------------ lectura

    @Test
    void nuevoAplicaValoresPorDefectoEIgnoraClienteAjeno() {
        Presupuesto p = servicio.nuevo(99L);
        assertNull(p.getCliente());
        assertEquals(LocalDate.now(), p.getFechaEmision());
        assertEquals(LocalDate.now().plusDays(30), p.getFechaValidez());
        assertEquals(0, new BigDecimal("21").compareTo(p.getIvaPorcentaje()));
        assertEquals(EstadoPresupuesto.BORRADOR, p.getEstado());
        assertSame(cliente, servicio.nuevo(10L).getCliente());
    }

    @Test
    void obtenerDeOtraEmpresaDevuelveNull() {
        assertNull(servicio.obtener(555L));
        verify(presupuestos).findDetalle(555L, EMPRESA);
    }

    @Test
    void listarPorClienteAjenoDevuelveVacioSinConsultar() {
        assertTrue(servicio.listarPorCliente(99L, org.springframework.data.domain.PageRequest.of(0, 10)).isEmpty());
        verifyNoInteractions(presupuestos);
        assertTrue(servicio.pedidosDeCliente(99L).isEmpty());
        verify(pedidos, never()).findByEmpresaIdAndClienteId(anyLong(), anyLong());
    }

    @Test
    void completarLineasTomaSnapshotOProductoDeLaEmpresaYNuncaElNavegador() {
        existente(EstadoPresupuesto.BORRADOR); // línea previa del producto 20 con "Concepto antiguo"
        Producto otro = new Producto();
        otro.setId(21L);
        otro.setNombre("Engaste");
        when(productos.findByIdAndEmpresaId(21L, EMPRESA)).thenReturn(Optional.of(otro));
        LineaPresupuestoForm previa = new LineaPresupuestoForm(20L, new BigDecimal("2"), new BigDecimal("100"), new BigDecimal("10"));
        previa.setConcepto("TEXTO DEL NAVEGADOR");
        LineaPresupuestoForm nueva = new LineaPresupuestoForm(21L, BigDecimal.ONE, new BigDecimal("50"), BigDecimal.ZERO);
        LineaPresupuestoForm ajena = new LineaPresupuestoForm(99L, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO);
        servicio.completarLineas(100L, List.of(previa, nueva, ajena));
        assertEquals("Concepto antiguo", previa.getConcepto());
        assertEquals(new BigDecimal("180.00"), previa.getImporte());
        assertEquals("Engaste", nueva.getConcepto());
        assertNull(ajena.getConcepto());
        verify(presupuestos, never()).save(any());

        // En un alta (sin id) sale del producto actual.
        LineaPresupuestoForm alta = new LineaPresupuestoForm(20L, BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ZERO);
        servicio.completarLineas(null, List.of(alta));
        assertEquals("Anillo de oro", alta.getConcepto());
    }

    @Test
    void idsClientesEmpresaUsaLaReglaFiscal() {
        Cliente empresa = new Cliente();
        empresa.setId(11L);
        empresa.setApellido("CIF:B12345678");
        Cliente generica = new Cliente();
        generica.setId(12L);
        generica.setApellido(" empresa ");
        assertEquals(java.util.Set.of(11L, 12L), servicio.idsClientesEmpresa(List.of(cliente, empresa, generica)));
    }

    // ------------------------------------------------------------ utilidades

    private static Presupuesto datos(Long id, Long clienteId, Long pedidoId) {
        Presupuesto d = new Presupuesto();
        d.setId(id);
        if (clienteId != null) {
            Cliente c = new Cliente();
            c.setId(clienteId);
            d.setCliente(c);
        }
        if (pedidoId != null) {
            Pedido pe = new Pedido();
            pe.setNpedido(pedidoId);
            d.setPedido(pe);
        }
        d.setFechaEmision(LocalDate.of(2026, 12, 9));
        d.setFechaValidez(LocalDate.of(2027, 1, 8));
        d.setIvaPorcentaje(new BigDecimal("21"));
        return d;
    }

    private static LineaPresupuestoForm linea() {
        return new LineaPresupuestoForm(20L, BigDecimal.ONE, new BigDecimal("100"), BigDecimal.ZERO);
    }

    /** Presupuesto 100 de la empresa 1 con una línea, devuelto por findDetalle. */
    private Presupuesto existente(EstadoPresupuesto estado) {
        Presupuesto p = new Presupuesto();
        p.setId(100L);
        Empresa e = new Empresa();
        e.setId(EMPRESA);
        p.setEmpresa(e);
        p.setCliente(cliente);
        p.setEstado(estado);
        p.setNumero("PR-2026-000001");
        p.setEjercicio(2026);
        p.setNumeroSerie(1);
        p.setFechaEmision(LocalDate.of(2026, 12, 1));
        p.setFechaValidez(LocalDate.of(2026, 12, 31));
        p.setIvaPorcentaje(new BigDecimal("21.00"));
        ItemPresupuesto item = new ItemPresupuesto();
        item.setProducto(producto);
        item.setConcepto("Concepto antiguo");
        item.setCantidad(new BigDecimal("1.000"));
        item.setPrecioUnitario(new BigDecimal("100.00"));
        item.setDescuento(BigDecimal.ZERO);
        p.addItem(item);
        when(presupuestos.findDetalle(100L, EMPRESA)).thenReturn(Optional.of(p));
        when(presupuestos.findByIdAndEmpresaId(100L, EMPRESA)).thenReturn(Optional.of(p));
        return p;
    }

    private Presupuesto propio(EstadoPresupuesto estado) {
        return existente(estado);
    }
}
