package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.EstadoPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import com.bolsadeideas.springboot.app.models.entity.ItemPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import javax.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** P-117: tablas presupuestos/presupuestos_items, numeración y filtros por empresa. */
@DataJpaTest
class PresupuestoDaoJpaTest {
    private static final LocalDate HOY = LocalDate.of(2026, 12, 9);

    @Autowired EmpresaRepository empresas;
    @Autowired IClienteDao clientes;
    @Autowired IProductoDao productos;
    @Autowired IFacturaDao facturas;
    @Autowired PresupuestoDao presupuestos;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    Empresa a;
    Empresa b;
    Cliente clienteA;
    Cliente clienteB;
    Producto productoA;

    @BeforeEach
    void datos() {
        a = empresa("Taller A");
        b = empresa("Taller B");
        clienteA = cliente("Cliente A", a);
        clienteB = cliente("Cliente B", b);
        productoA = producto("Anillo", a);
    }

    @Test
    void ultimoNumeroEsPorEmpresaYEjercicioEIgnoraFacturas() {
        assertEquals(0, presupuestos.ultimoNumero(a.getId(), 2026));
        presupuestos.save(presupuesto(a, clienteA, 2026, 1, LocalDate.of(2026, 3, 1)));
        presupuestos.save(presupuesto(a, clienteA, 2026, 2, LocalDate.of(2026, 3, 2)));
        presupuestos.save(presupuesto(a, clienteA, 2025, 7, LocalDate.of(2025, 12, 30)));
        presupuestos.save(presupuesto(b, clienteB, 2026, 1, LocalDate.of(2026, 3, 1)));
        Factura factura = new Factura();
        factura.setEmpresa(a);
        factura.setDescripcion("Factura");
        factura.setFormapago("Tarjeta");
        factura.setDfechaFactura("2026-03-03");
        factura.setSerieFactura("P");
        factura.setEjercicioSerie(2026);
        factura.setNumeroSerie(50);
        facturas.save(factura);
        em.flush();
        em.clear();

        assertEquals(2, presupuestos.ultimoNumero(a.getId(), 2026));
        assertEquals(7, presupuestos.ultimoNumero(a.getId(), 2025));
        assertEquals(0, presupuestos.ultimoNumero(a.getId(), 2027));
        assertEquals(1, presupuestos.ultimoNumero(b.getId(), 2026));
    }

    @Test
    void mismaEmpresaEjercicioYNumeroViolaClaveUnica() {
        presupuestos.save(presupuesto(a, clienteA, 2026, 1, HOY));
        em.flush();
        // Otra empresa y otro ejercicio con el mismo correlativo sí se admiten.
        presupuestos.save(presupuesto(b, clienteB, 2026, 1, HOY));
        presupuestos.save(presupuesto(a, clienteA, 2025, 1, LocalDate.of(2025, 5, 5)));
        em.flush();

        Exception e = assertThrows(Exception.class, () -> {
            presupuestos.save(presupuesto(a, clienteA, 2026, 1, HOY));
            em.flush();
        });
        assertTrue(mensajes(e).contains("uk_presupuestos_empresa_ejercicio_numero"), mensajes(e));
    }

    @Test
    void guardaLineasEnOrdenYDetalleLasCarga() {
        Presupuesto p = presupuesto(a, clienteA, 2026, 1, HOY);
        p.addItem(linea(productoA, "Segunda", 2));
        p.addItem(linea(productoA, "Primera", 1));
        p = presupuestos.save(p);
        em.flush();
        em.clear();

        Presupuesto detalle = presupuestos.findDetalle(p.getId(), a.getId()).orElseThrow(AssertionError::new);
        assertEquals("PR-2026-000001", detalle.getNumero());
        assertEquals("Cliente A", detalle.getCliente().getNombre());
        assertEquals(2, detalle.getItems().size());
        assertEquals("Primera", detalle.getItems().get(0).getConcepto());
        assertEquals(0, new BigDecimal("1.500").compareTo(detalle.getItems().get(0).getCantidad()));
        assertEquals(EstadoPresupuesto.BORRADOR, detalle.getEstado());
        assertNotNull(detalle.getCreateAt());
        assertEquals(0, BigDecimal.ZERO.compareTo(detalle.getCuotaRetencion()));

        // orphanRemoval: quitar una línea la borra.
        detalle.getItems().remove(1);
        em.flush();
        em.clear();
        assertEquals(1, presupuestos.findDetalle(p.getId(), a.getId()).get().getItems().size());
    }

    @Test
    void estadoCaducadoNoSePuedeGuardar() {
        Presupuesto p = presupuesto(a, clienteA, 2026, 1, HOY);
        p.setEstado(EstadoPresupuesto.CADUCADO);
        Exception e = assertThrows(Exception.class, () -> { presupuestos.save(p); em.flush(); });
        assertTrue(mensajes(e).contains("no se guarda"), mensajes(e));
    }

    @Test
    void filtrosDelListadoSiempreDentroDeLaEmpresa() {
        Presupuesto vigente = presupuesto(a, clienteA, 2026, 1, HOY);
        Presupuesto caducado = presupuesto(a, clienteA, 2026, 2, HOY.minusDays(40));
        caducado.setFechaValidez(HOY.minusDays(1));
        caducado.setEstado(EstadoPresupuesto.ENVIADO);
        Presupuesto aceptado = presupuesto(a, clienteA, 2026, 3, HOY.minusDays(40));
        aceptado.setFechaValidez(HOY.minusDays(1));
        aceptado.setEstado(EstadoPresupuesto.ACEPTADO);
        Presupuesto deB = presupuesto(b, clienteB, 2026, 1, HOY);
        presupuestos.save(vigente);
        presupuestos.save(caducado);
        presupuestos.save(aceptado);
        presupuestos.save(deB);
        em.flush();
        em.clear();

        assertEquals(List.of("PR-2026-000001", "PR-2026-000003", "PR-2026-000002"),
                numeros(PresupuestoSpecs.filtrar(a.getId(), null, null, null, null, null, HOY)));
        assertEquals(List.of("PR-2026-000002"),
                numeros(PresupuestoSpecs.filtrar(a.getId(), null, EstadoPresupuesto.CADUCADO, null, null, null, HOY)));
        assertTrue(numeros(PresupuestoSpecs.filtrar(a.getId(), null, EstadoPresupuesto.ENVIADO, null, null, null, HOY)).isEmpty());
        assertEquals(List.of("PR-2026-000001"),
                numeros(PresupuestoSpecs.filtrar(a.getId(), null, EstadoPresupuesto.BORRADOR, null, null, null, HOY)));
        assertEquals(List.of("PR-2026-000003"),
                numeros(PresupuestoSpecs.filtrar(a.getId(), null, EstadoPresupuesto.ACEPTADO, null, null, null, HOY)));
        assertEquals(List.of("PR-2026-000001"),
                numeros(PresupuestoSpecs.filtrar(a.getId(), clienteA.getId(), null, HOY, HOY, null, HOY)));
        assertEquals(List.of("PR-2026-000002"),
                numeros(PresupuestoSpecs.filtrar(a.getId(), null, null, null, null, "pr-2026-000002", HOY)));
        assertTrue(numeros(PresupuestoSpecs.filtrar(a.getId(), null, null, null, null, "%", HOY)).isEmpty());
        // El cliente de otra empresa no devuelve nada aunque se pase su id.
        assertTrue(numeros(PresupuestoSpecs.filtrar(a.getId(), clienteB.getId(), null, null, null, null, HOY)).isEmpty());
        assertEquals(List.of("PR-2026-000001"),
                numeros(PresupuestoSpecs.filtrar(b.getId(), null, null, null, null, null, HOY)));
        assertThrows(IllegalArgumentException.class,
                () -> PresupuestoSpecs.filtrar(null, null, null, null, null, null, HOY));

        Page<Presupuesto> deCliente = presupuestos.findByEmpresaIdAndClienteId(a.getId(), clienteA.getId(), PageRequest.of(0, 10));
        assertEquals(3, deCliente.getTotalElements());
    }

    @Test
    void estadoVisibleCalculaCaducado() {
        Presupuesto p = presupuesto(a, clienteA, 2026, 1, LocalDate.now().minusDays(40));
        p.setFechaValidez(LocalDate.now().minusDays(1));
        assertTrue(p.isCaducado());
        assertEquals(EstadoPresupuesto.CADUCADO, p.getEstadoVisible());
        p.setEstado(EstadoPresupuesto.RECHAZADO);
        assertFalse(p.isCaducado());
        assertEquals(EstadoPresupuesto.RECHAZADO, p.getEstadoVisible());
        p.setEstado(EstadoPresupuesto.ENVIADO);
        p.setFechaValidez(LocalDate.now());
        assertFalse(p.isCaducado());
    }

    @Test
    void transicionesDeEstado() {
        assertTrue(EstadoPresupuesto.BORRADOR.puedePasarA(EstadoPresupuesto.ENVIADO));
        assertTrue(EstadoPresupuesto.BORRADOR.puedePasarA(EstadoPresupuesto.ACEPTADO));
        assertTrue(EstadoPresupuesto.BORRADOR.puedePasarA(EstadoPresupuesto.RECHAZADO));
        assertTrue(EstadoPresupuesto.ENVIADO.puedePasarA(EstadoPresupuesto.ACEPTADO));
        assertTrue(EstadoPresupuesto.ENVIADO.puedePasarA(EstadoPresupuesto.RECHAZADO));
        assertTrue(EstadoPresupuesto.ACEPTADO.puedePasarA(EstadoPresupuesto.BORRADOR));
        assertTrue(EstadoPresupuesto.RECHAZADO.puedePasarA(EstadoPresupuesto.BORRADOR));

        assertFalse(EstadoPresupuesto.ENVIADO.puedePasarA(EstadoPresupuesto.BORRADOR));
        assertFalse(EstadoPresupuesto.ACEPTADO.puedePasarA(EstadoPresupuesto.RECHAZADO));
        assertFalse(EstadoPresupuesto.RECHAZADO.puedePasarA(EstadoPresupuesto.ACEPTADO));
        assertFalse(EstadoPresupuesto.ACEPTADO.puedePasarA(EstadoPresupuesto.ENVIADO));
        assertFalse(EstadoPresupuesto.BORRADOR.puedePasarA(EstadoPresupuesto.BORRADOR));
        assertFalse(EstadoPresupuesto.BORRADOR.puedePasarA(EstadoPresupuesto.CADUCADO));
        assertFalse(EstadoPresupuesto.CADUCADO.puedePasarA(EstadoPresupuesto.BORRADOR));
        assertFalse(EstadoPresupuesto.BORRADOR.puedePasarA(null));

        assertTrue(EstadoPresupuesto.BORRADOR.permiteEdicion());
        assertTrue(EstadoPresupuesto.ENVIADO.permiteEdicion());
        assertFalse(EstadoPresupuesto.ACEPTADO.permiteEdicion());
        assertFalse(EstadoPresupuesto.RECHAZADO.permiteEdicion());
    }

    private static String mensajes(Throwable t) {
        StringBuilder sb = new StringBuilder();
        for (Throwable c = t; c != null; c = c.getCause()) {
            sb.append(c.getMessage()).append(" | ");
        }
        return sb.toString().toLowerCase();
    }

    private List<String> numeros(org.springframework.data.jpa.domain.Specification<Presupuesto> spec) {
        return presupuestos.findAll(spec, PresupuestoSpecs.ORDEN_LISTADO).stream()
                .map(Presupuesto::getNumero).collect(Collectors.toList());
    }

    private Empresa empresa(String nombre) {
        Empresa e = new Empresa();
        e.setNombre(nombre);
        return empresas.save(e);
    }

    private Cliente cliente(String nombre, Empresa empresa) {
        Cliente c = new Cliente();
        c.setNombre(nombre);
        c.setEmpresa(empresa);
        return clientes.save(c);
    }

    private Producto producto(String nombre, Empresa empresa) {
        Producto p = new Producto();
        p.setNombre(nombre);
        p.setCodigo("C-" + nombre);
        p.setPrecio(100.0);
        p.setPrecioCompra(50.0);
        p.setCantidad(3.0);
        p.setEmpresa(empresa);
        return productos.save(p);
    }

    static Presupuesto presupuesto(Empresa empresa, Cliente cliente, int ejercicio, int numeroSerie, LocalDate emision) {
        Presupuesto p = new Presupuesto();
        p.setEmpresa(empresa);
        p.setCliente(cliente);
        p.setEjercicio(ejercicio);
        p.setNumeroSerie(numeroSerie);
        p.setNumero(String.format("PR-%d-%06d", ejercicio, numeroSerie));
        p.setFechaEmision(emision);
        p.setFechaValidez(emision.plusDays(30));
        p.setIvaPorcentaje(new BigDecimal("21.00"));
        p.setBaseImponible(new BigDecimal("100.00"));
        p.setCuotaIva(new BigDecimal("21.00"));
        p.setTotal(new BigDecimal("121.00"));
        return p;
    }

    private ItemPresupuesto linea(Producto producto, String concepto, int orden) {
        ItemPresupuesto i = new ItemPresupuesto();
        i.setProducto(producto);
        i.setConcepto(concepto);
        i.setOrden(orden);
        i.setCantidad(new BigDecimal("1.500"));
        i.setPrecioUnitario(new BigDecimal("10.00"));
        i.setImporte(new BigDecimal("15.00"));
        return i;
    }
}
