package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import com.bolsadeideas.springboot.app.models.entity.ItemFactura;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import javax.persistence.EntityManager;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** P-133: consultas de facturas siempre dentro de la empresa y totales calculables. */
@DataJpaTest
class FacturaDaoJpaTest {
    private static final PageRequest PAGINA = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "id"));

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
        productoA = producto("Anillo", a);
    }

    @Test
    void pendientesDeEmpresaSoloDevuelveLasDeLaEmpresaOrdenadasPorIdDescendente() {
        Factura a1 = facturas.save(factura(a, clienteA, null));
        Factura a2 = facturas.save(factura(a, clienteA, "NO"));
        Factura aContabilizada = facturas.save(factura(a, clienteA, "SI"));
        Factura b1 = facturas.save(factura(b, clienteB, null));
        em.flush();
        em.clear();

        Page<Factura> pendientesA = facturas.pendientesDeEmpresa(a.getId(), PAGINA);
        assertEquals(List.of(a2.getId(), a1.getId()), ids(pendientesA));
        assertEquals(2, pendientesA.getTotalElements());
        assertFalse(ids(pendientesA).contains(aContabilizada.getId()));
        assertFalse(ids(pendientesA).contains(b1.getId()));

        assertEquals(List.of(b1.getId()), ids(facturas.pendientesDeEmpresa(b.getId(), PAGINA)));
    }

    @Test
    void contabilizadasDeEmpresaSoloDevuelveLasDeLaEmpresa() {
        Factura a1 = facturas.save(factura(a, clienteA, "SI"));
        Factura a2 = facturas.save(factura(a, clienteA, "SI"));
        facturas.save(factura(a, clienteA, "NO"));
        Factura b1 = facturas.save(factura(b, clienteB, "SI"));
        em.flush();
        em.clear();

        Page<Factura> contabilizadasA = facturas.contabilizadasDeEmpresa(a.getId(), PAGINA);
        assertEquals(List.of(a2.getId(), a1.getId()), ids(contabilizadasA));
        assertEquals(2, contabilizadasA.getTotalElements());
        assertEquals(List.of(b1.getId()), ids(facturas.contabilizadasDeEmpresa(b.getId(), PAGINA)));
    }

    @Test
    void porClienteEIdNoCruzanEmpresas() {
        Factura deA = facturas.save(factura(a, clienteA, null));
        Factura deB = facturas.save(factura(b, clienteB, null));
        em.flush();
        em.clear();

        assertEquals(List.of(deA.getId()), ids(facturas.findByEmpresaIdAndClienteId(a.getId(), clienteA.getId(), PAGINA)));
        // El cliente de otra empresa no devuelve nada aunque se pase su id.
        assertTrue(facturas.findByEmpresaIdAndClienteId(a.getId(), clienteB.getId(), PAGINA).isEmpty());
        assertTrue(facturas.findByIdAndEmpresaId(deA.getId(), a.getId()).isPresent());
        assertTrue(facturas.findByIdAndEmpresaId(deB.getId(), a.getId()).isEmpty());
    }

    @Test
    void lineasYTotalesSeLeenDentroDeLaTransaccion() {
        Factura conLineas = factura(a, clienteA, null);
        ItemFactura linea = new ItemFactura();
        linea.setProducto(productoA);
        linea.setCantidad(2);
        linea.setPrecioEmitido(50.0);
        linea.setDescuentoEmitido(0.0);
        conLineas.addItemFactura(linea);
        conLineas.setIva(21.0);
        conLineas.setIvaTotal(21.0);
        conLineas.setRetencionIrpf(15.0);
        conLineas = facturas.save(conLineas);
        Factura conTotal = factura(a, clienteA, null);
        conTotal.setTotal(121.0);
        conTotal = facturas.save(conTotal);
        // Como la factura 68 de producción: total guardado sin IVA (56) y cuota guardada 11,76.
        Factura totalSinIva = factura(a, clienteA, null);
        ItemFactura linea68 = new ItemFactura();
        linea68.setProducto(productoA);
        linea68.setCantidad(1);
        linea68.setPrecioEmitido(56.0);
        linea68.setDescuentoEmitido(0.0);
        totalSinIva.addItemFactura(linea68);
        totalSinIva.setIva(21.0);
        totalSinIva.setIvaTotal(11.76);
        totalSinIva.setTotal(56.0);
        totalSinIva = facturas.save(totalSinIva);
        em.flush();
        em.clear();

        Page<Factura> pagina = facturas.pendientesDeEmpresa(a.getId(), PAGINA);
        assertEquals(3, pagina.getContent().size());
        for (Factura f : pagina.getContent()) {
            if (f.getId().equals(conTotal.getId())) {
                // Sin líneas: se respeta el total guardado.
                assertEquals(0.0, f.getBaseImponible());
                assertEquals(121.0, f.getTotalAPagar());
            } else if (f.getId().equals(totalSinIva.getId())) {
                assertEquals(56.0, f.getBaseImponible());
                assertEquals(56.0, f.getTotal());
                assertEquals(67.76, f.getTotalAPagar());
            } else {
                assertEquals(conLineas.getId(), f.getId());
                assertEquals(100.0, f.getBaseImponible());
                assertNull(f.getTotal());
                // 100 + 21 - 15 = 106
                assertEquals(106.0, f.getTotalAPagar());
            }
        }
    }

    private static List<Long> ids(Page<Factura> pagina) {
        return pagina.getContent().stream().map(Factura::getId).collect(Collectors.toList());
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
}
