package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.IClienteDao;
import com.bolsadeideas.springboot.app.models.dao.IFacturaDao;
import com.bolsadeideas.springboot.app.models.dao.PresupuestoDao;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;

import javax.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** P-117 S6: numeración PR-AAAA-NNNNNN por empresa y año, independiente de facturas. */
@DataJpaTest
@Import({NumeracionPresupuestoService.class, NumeracionFacturaService.class})
class NumeracionPresupuestoJpaTest {
    @Autowired EmpresaRepository empresas;
    @Autowired IClienteDao clientes;
    @Autowired IFacturaDao facturas;
    @Autowired PresupuestoDao presupuestos;
    @Autowired NumeracionPresupuestoService numeracion;
    @Autowired NumeracionFacturaService numeracionFacturas;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    Empresa a;
    Empresa b;
    Cliente clienteA;
    Cliente clienteB;

    @BeforeEach
    void datos() {
        a = empresa("Taller A");
        b = empresa("Taller B");
        clienteA = cliente("Cliente A", a);
        clienteB = cliente("Cliente B", b);
    }

    @Test
    void correlativoPorEmpresaYAnio() {
        Presupuesto p1 = crear(a, clienteA, LocalDate.of(2026, 3, 1));
        Presupuesto p2 = crear(a, clienteA, LocalDate.of(2026, 3, 2));
        Presupuesto pb = crear(b, clienteB, LocalDate.of(2026, 3, 2));
        assertEquals("PR-2026-000001", p1.getNumero());
        assertEquals("PR-2026-000002", p2.getNumero());
        assertEquals(2026, p2.getEjercicio());
        assertEquals(2, p2.getNumeroSerie());
        assertEquals("PR-2026-000001", pb.getNumero(), "la empresa B empieza en 1");
    }

    @Test
    void cambiarDeAnioReiniciaElContador() {
        crear(a, clienteA, LocalDate.of(2026, 12, 30));
        crear(a, clienteA, LocalDate.of(2026, 12, 31));
        Presupuesto enero = crear(a, clienteA, LocalDate.of(2027, 1, 2));
        assertEquals("PR-2027-000001", enero.getNumero());
    }

    @Test
    void lasFacturasNoAlteranLaNumeracionNiAlReves() {
        crear(a, clienteA, LocalDate.of(2026, 3, 1));
        Factura factura = new Factura();
        factura.setEmpresa(a);
        factura.setTipoFactura("COMPLETA");
        factura.setDfechaFactura("2026-03-03");
        factura.setDescripcion("Factura de prueba");
        factura.setFormapago("Tarjeta");
        numeracionFacturas.asignar(factura, a.getId());
        facturas.save(factura);
        em.flush();
        assertEquals("P-2026-000001", factura.getNfactura());

        Presupuesto segundo = crear(a, clienteA, LocalDate.of(2026, 3, 4));
        assertEquals("PR-2026-000002", segundo.getNumero());
    }

    @Test
    void presupuestoConNumeroLanzaExcepcion() {
        Presupuesto p = crear(a, clienteA, LocalDate.of(2026, 3, 1));
        assertThrows(IllegalArgumentException.class, () -> numeracion.asignar(p, a.getId()));
        Presupuesto nuevoConNumero = nuevo(a, clienteA, LocalDate.of(2026, 3, 1));
        nuevoConNumero.setNumero("PR-2026-000099");
        assertThrows(IllegalArgumentException.class, () -> numeracion.asignar(nuevoConNumero, a.getId()));
    }

    private Presupuesto crear(Empresa empresa, Cliente cliente, LocalDate emision) {
        Presupuesto p = nuevo(empresa, cliente, emision);
        numeracion.asignar(p, empresa.getId());
        presupuestos.save(p);
        em.flush();
        return p;
    }

    private static Presupuesto nuevo(Empresa empresa, Cliente cliente, LocalDate emision) {
        Presupuesto p = new Presupuesto();
        p.setEmpresa(empresa);
        p.setCliente(cliente);
        p.setFechaEmision(emision);
        p.setFechaValidez(emision.plusDays(30));
        p.setIvaPorcentaje(new BigDecimal("21.00"));
        return p;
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
}
