package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.IClienteDao;
import com.bolsadeideas.springboot.app.models.dao.IFacturaDao;
import com.bolsadeideas.springboot.app.models.dao.IProductoDao;
import com.bolsadeideas.springboot.app.models.dto.LineaTotalFactura;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import com.bolsadeideas.springboot.app.models.entity.ItemFactura;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;

import javax.persistence.EntityManager;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-140: el panel de inicio suma el total a pagar de cada factura (base + IVA − retención), igual que
 * el listado, la pantalla y el PDF, con una proyección que no carga entidades Factura.
 */
@DataJpaTest
@Import(DashboardServiceImpl.class)
class DashboardFacturacionTest {

    @Autowired DashboardServiceImpl dashboard;
    @Autowired EmpresaRepository empresas;
    @Autowired IClienteDao clientes;
    @Autowired IProductoDao productos;
    @Autowired IFacturaDao facturas;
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
        productoA = producto("Anillo", a, 50.0, 10);
    }

    @AfterEach
    void limpiarTenant() {
        TenantContext.clear();
    }

    /** Criterio 1 y 4: las cinco facturas del criterio suman 452,52 y cada una coincide con getTotalAPagar(). */
    @Test
    void panelSumaElTotalAPagarDeCadaFacturaYSoloDeLaEmpresa() {
        List<Long> ids = crearFacturasDelCriterio();
        Factura deB = factura(b, clienteB);
        deB.addItemFactura(lineaSnapshot(1, 1000.0));
        deB.setIva(21.0);
        deB.setTotal(1210.0);
        facturas.save(deB);
        em.flush();
        em.clear();

        TenantContext.setCurrentTenant(a.getId());
        assertEquals(452.52, dashboard.getFacturacionTotal());

        // Panel = listado: el valor del panel por factura es idéntico al de la entidad.
        List<LineaTotalFactura> filas = facturas.lineasParaTotalesDeEmpresa(a.getId());
        double sumaEntidades = 0;
        for (Long id : ids) {
            Factura entidad = facturas.findDetalleById(id).orElseThrow();
            List<LineaTotalFactura> deLaFactura = filas.stream().filter(f -> f.getFacturaId().equals(id)).collect(Collectors.toList());
            assertEquals(entidad.getTotalAPagar(), DashboardServiceImpl.sumarTotalesAPagar(deLaFactura), "factura " + id);
            sumaEntidades += entidad.getTotalAPagar();
        }
        assertEquals(452.52, sumaEntidades, 0.0001);

        TenantContext.setCurrentTenant(b.getId());
        assertEquals(1210.0, dashboard.getFacturacionTotal());
    }

    /** Factura tipo 68 sin cuota guardada: iva 21, ivaTotal null, total guardado 56 -> 67,76 (no 56). */
    @Test
    void factura68SinCuotaGuardadaSumaConIva() {
        Factura f68b = factura(a, clienteA);
        f68b.addItemFactura(lineaSnapshot(1, 56.0));
        f68b.setIva(21.0);
        f68b.setIvaTotal(null);
        f68b.setTotal(56.0);
        facturas.save(f68b);
        em.flush();
        em.clear();

        TenantContext.setCurrentTenant(a.getId());
        assertEquals(67.76, dashboard.getFacturacionTotal());
        Date[] hoy = hoy();
        assertEquals(67.76, dashboard.getFacturacionDia(hoy[0], hoy[1]));
        assertEquals(67.76, dashboard.getFacturacionMesTotal(inicioMes(), hoy[1]));
    }

    /** Criterio 2: mes y día usan la misma regla y solo facturas con createAt en el intervalo. */
    @Test
    void mesYDiaSoloCuentanFacturasDelIntervalo() {
        List<Long> ids = crearFacturasDelCriterio();
        Factura deB = factura(b, clienteB);
        deB.setTotal(500.0);
        facturas.save(deB);
        em.flush();
        // @PrePersist pisa createAt al guardar: se mueve después con una actualización JPQL.
        Date haceDosMeses = Date.from(LocalDate.now().minusMonths(2).atStartOfDay(ZoneId.systemDefault()).toInstant());
        em.createQuery("update Factura f set f.createAt = ?1 where f.id = ?2")
                .setParameter(1, haceDosMeses)
                .setParameter(2, ids.get(2)) // la de 121,00 sin líneas
                .executeUpdate();
        em.flush();
        em.clear();

        TenantContext.setCurrentTenant(a.getId());
        Date[] hoy = hoy();
        assertEquals(331.52, dashboard.getFacturacionMesTotal(inicioMes(), hoy[1]));
        assertEquals(331.52, dashboard.getFacturacionDia(hoy[0], hoy[1]));
        assertEquals(452.52, dashboard.getFacturacionTotal());
        Date[] entonces = {haceDosMeses, Date.from(LocalDate.now().minusMonths(2).plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant())};
        assertEquals(121.0, dashboard.getFacturacionDia(entonces[0], entonces[1]));
    }

    /** Criterio 5: sin facturas 0,0 (no null); sin tenant AccessDeniedException. */
    @Test
    void sinFacturasCeroYSinTenantAccesoDenegado() {
        Empresa vacia = empresa("Taller sin facturas");
        TenantContext.setCurrentTenant(vacia.getId());
        Date[] hoy = hoy();
        assertEquals(0.0, dashboard.getFacturacionTotal());
        assertEquals(0.0, dashboard.getFacturacionMesTotal(inicioMes(), hoy[1]));
        assertEquals(0.0, dashboard.getFacturacionDia(hoy[0], hoy[1]));

        TenantContext.clear();
        assertThrows(AccessDeniedException.class, () -> dashboard.getFacturacionTotal());
        assertThrows(AccessDeniedException.class, () -> dashboard.getFacturacionMesTotal(hoy[0], hoy[1]));
        assertThrows(AccessDeniedException.class, () -> dashboard.getFacturacionDia(hoy[0], hoy[1]));
    }

    /**
     * Las cinco facturas del criterio 1 en la empresa A (total 452,52). Devuelve los ids en este orden:
     * F68 (67,76), F68b (67,76), sin líneas (121,00), base 100 con IRPF (106,00), sin snapshot (90,00).
     */
    private List<Long> crearFacturasDelCriterio() {
        List<Long> ids = new ArrayList<>();
        Factura f68 = factura(a, clienteA);
        f68.addItemFactura(lineaSnapshot(1, 56.0));
        f68.setIva(21.0);
        f68.setIvaTotal(11.76);
        f68.setTotal(56.0);
        ids.add(facturas.save(f68).getId());

        Factura f68b = factura(a, clienteA);
        f68b.addItemFactura(lineaSnapshot(1, 56.0));
        f68b.setIva(21.0);
        f68b.setTotal(56.0);
        ids.add(facturas.save(f68b).getId());

        Factura sinLineas = factura(a, clienteA);
        sinLineas.setTotal(121.0);
        ids.add(facturas.save(sinLineas).getId());

        Factura conRetencion = factura(a, clienteA);
        conRetencion.addItemFactura(lineaSnapshot(1, 100.0));
        conRetencion.setIva(21.0);
        conRetencion.setIvaTotal(21.0);
        conRetencion.setRetencionIrpf(15.0);
        ids.add(facturas.save(conRetencion).getId());

        Factura sinSnapshot = factura(a, clienteA);
        ItemFactura linea = new ItemFactura();
        linea.setProducto(productoA);
        linea.setCantidad(2);
        sinSnapshot.addItemFactura(linea);
        ids.add(facturas.save(sinSnapshot).getId());
        return ids;
    }

    private static Date[] hoy() {
        LocalDate hoy = LocalDate.now();
        return new Date[]{
                Date.from(hoy.atStartOfDay(ZoneId.systemDefault()).toInstant()),
                Date.from(hoy.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().minusMillis(1))};
    }

    private static Date inicioMes() {
        return Date.from(LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    private static ItemFactura lineaSnapshot(int cantidad, double precio) {
        ItemFactura linea = new ItemFactura();
        linea.setCantidad(cantidad);
        linea.setPrecioEmitido(precio);
        linea.setDescuentoEmitido(0.0);
        return linea;
    }

    private static Factura factura(Empresa empresa, Cliente cliente) {
        Factura f = new Factura();
        f.setEmpresa(empresa);
        f.setCliente(cliente);
        f.setDescripcion("Reparación de anillo");
        f.setFormapago("Tarjeta");
        f.setDfechaFactura("2026-12-15");
        return f;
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

    private Producto producto(String nombre, Empresa empresa, double precio, int descuento) {
        Producto p = new Producto();
        p.setNombre(nombre);
        p.setCodigo("C-" + nombre);
        p.setPrecio(precio);
        p.setDescuento(descuento);
        p.setPrecioCompra(20.0);
        p.setCantidad(3.0);
        p.setEmpresa(empresa);
        return productos.save(p);
    }
}
