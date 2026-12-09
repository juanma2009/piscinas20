package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.IClienteDao;
import com.bolsadeideas.springboot.app.models.dao.IFacturaDao;
import com.bolsadeideas.springboot.app.models.dao.IProductoDao;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-133: reproduce el listado de facturas cortado. En producción {@code spring.jpa.open-in-view=false},
 * así que la plantilla lee las facturas sin sesión de Hibernate. Sin transacción en el test
 * ({@code NOT_SUPPORTED}), leer las líneas tras llamar al servicio lanzaba LazyInitializationException
 * si el servicio no las inicializaba.
 *
 * Cada test crea sus propias empresas: como no hay transacción de test no hay rollback,
 * y las comprobaciones se hacen solo sobre las empresas creadas en ese test.
 */
@DataJpaTest
@Import(ClienteServiceImpl.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class FacturaListadoServiceTest {
    private static final PageRequest PAGINA = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "id"));

    @Autowired IClienteService servicio;
    @Autowired EmpresaRepository empresas;
    @Autowired IClienteDao clientes;
    @Autowired IProductoDao productos;
    @Autowired IFacturaDao facturas;
    @MockBean NumeracionRegistroService numeracionRegistroService;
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
        clienteA = cliente("Cliente Listado A", a);
        clienteB = cliente("Cliente Listado B", b);
        productoA = producto("Anillo", a);
        TenantContext.setCurrentTenant(a.getId());
    }

    @AfterEach
    void limpiarTenant() {
        TenantContext.clear();
    }

    @Test
    void pendientesSeLeenFueraDeTransaccionYSoloDeLaEmpresa() {
        Factura conSnapshot = facturas.save(conLineaSnapshot(factura(a, clienteA, null)));
        Factura sinSnapshot = facturas.save(conLineaSinSnapshot(factura(a, clienteA, "NO")));
        Factura sinLineas = facturas.save(factura(a, clienteA, "NO"));
        Factura deB = facturas.save(conLineaSnapshot(factura(b, clienteB, null)));

        Page<Factura> pagina = servicio.findByvenviadoagestor(PAGINA);

        assertEquals(List.of(sinLineas.getId(), sinSnapshot.getId(), conSnapshot.getId()), ids(pagina));
        assertFalse(ids(pagina).contains(deB.getId()));
        for (Factura f : pagina.getContent()) {
            assertNull(f.getTotal());
            assertEquals("Cliente Listado A", f.getCliente().getNombre());
            if (f.getId().equals(conSnapshot.getId())) {
                assertEquals(100.0, f.getBaseImponible());
                assertEquals(106.0, f.getTotalAPagar()); // 100 + 21 - 15
            } else if (f.getId().equals(sinSnapshot.getId())) {
                // Producto a 100 con descuento 0, cantidad 1; sin IVA ni retención.
                assertEquals(100.0, f.getBaseImponible());
                assertEquals(100.0, f.getTotalAPagar());
            } else {
                assertEquals(0.0, f.getBaseImponible());
                assertEquals(0.0, f.getTotalAPagar());
            }
        }
    }

    @Test
    void contabilizadasSeLeenFueraDeTransaccionYSoloDeLaEmpresa() {
        Factura contabilizada = facturas.save(conLineaSinSnapshot(factura(a, clienteA, "SI")));
        Factura conTotal = factura(a, clienteA, "SI");
        conTotal.setTotal(121.0);
        conTotal = facturas.save(conTotal);
        facturas.save(conLineaSnapshot(factura(a, clienteA, "NO")));
        Factura deB = facturas.save(conLineaSnapshot(factura(b, clienteB, "SI")));

        Page<Factura> pagina = servicio.findByvenviadoagestorS(PAGINA);

        assertEquals(List.of(conTotal.getId(), contabilizada.getId()), ids(pagina));
        assertFalse(ids(pagina).contains(deB.getId()));
        for (Factura f : pagina.getContent()) {
            assertNotNull(f.getBaseImponible());
            assertNotNull(f.getTotalAPagar());
            if (f.getId().equals(conTotal.getId())) {
                assertEquals(121.0, f.getTotalAPagar());
            }
        }
    }

    @Test
    void busquedaYFacturasDelClienteSeLeenFueraDeTransaccion() {
        Factura arreglo = conLineaSinSnapshot(factura(a, clienteA, null));
        arreglo.setTipoPedido("ARREGLO");
        arreglo = facturas.save(arreglo);
        Factura arregloB = conLineaSnapshot(factura(b, clienteB, null));
        arregloB.setTipoPedido("ARREGLO");
        arregloB = facturas.save(arregloB);

        Page<Factura> encontradas = servicio.findByClienteAndProveedorAndTipo("Cliente Listado", "ARREGLO", PAGINA);
        assertEquals(List.of(arreglo.getId()), ids(encontradas));
        Factura encontrada = encontradas.getContent().get(0);
        assertEquals("Cliente Listado A", encontrada.getCliente().getNombre());
        assertEquals(100.0, encontrada.getBaseImponible());
        assertEquals(100.0, encontrada.getTotalAPagar());

        Page<Factura> delCliente = servicio.findFacturaByIdPage(clienteA.getId(), PAGINA);
        assertEquals(List.of(arreglo.getId()), ids(delCliente));
        assertEquals(100.0, delCliente.getContent().get(0).getTotalAPagar());
        // Cliente de otra empresa: nada, aunque se pase su id.
        assertTrue(servicio.findFacturaByIdPage(clienteB.getId(), PAGINA).isEmpty());
        // Detalle: la factura de B no se devuelve con el tenant de A.
        assertNull(servicio.findFacturaById(arregloB.getId()));
        assertNotNull(servicio.findFacturaById(arreglo.getId()));
    }

    private static List<Long> ids(Page<Factura> pagina) {
        return pagina.getContent().stream().map(Factura::getId).collect(Collectors.toList());
    }

    /** Base 100 con snapshot, IVA 21 % (cuota 21) e IRPF 15 %: total a pagar 106. */
    private Factura conLineaSnapshot(Factura f) {
        ItemFactura linea = new ItemFactura();
        linea.setProducto(f.getEmpresa() == a ? productoA : null);
        linea.setCantidad(2);
        linea.setPrecioEmitido(50.0);
        linea.setDescuentoEmitido(0.0);
        f.addItemFactura(linea);
        f.setIva(21.0);
        f.setIvaTotal(21.0);
        f.setRetencionIrpf(15.0);
        return f;
    }

    /** Línea antigua sin snapshot: el importe sale del producto (precio 100, descuento 0). */
    private Factura conLineaSinSnapshot(Factura f) {
        ItemFactura linea = new ItemFactura();
        linea.setProducto(productoA);
        linea.setCantidad(1);
        f.addItemFactura(linea);
        return f;
    }

    private static Factura factura(Empresa empresa, Cliente cliente, String enviadoAGestor) {
        Factura f = new Factura();
        f.setEmpresa(empresa);
        f.setCliente(cliente);
        f.setDescripcion("Reparación de anillo");
        f.setFormapago("Tarjeta");
        f.setDfechaFactura("2026-12-09");
        f.setEnviadoagestor(enviadoAGestor);
        return f;
    }

    private Empresa empresa(String nombre) {
        Empresa e = new Empresa();
        // Sin transacción de test los datos no se deshacen: nombre único por ejecución (empresas.nombre es único).
        e.setNombre(nombre + " " + java.util.UUID.randomUUID());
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
        p.setCodigo("C-" + nombre + "-" + System.nanoTime());
        p.setPrecio(100.0);
        p.setPrecioCompra(50.0);
        p.setCantidad(3.0);
        p.setEmpresa(empresa);
        return productos.save(p);
    }
}
