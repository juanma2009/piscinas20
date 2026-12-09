package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.IClienteDao;
import com.bolsadeideas.springboot.app.models.dao.IProductoDao;
import com.bolsadeideas.springboot.app.models.dao.PresupuestoDao;
import com.bolsadeideas.springboot.app.models.dto.FiltroPresupuesto;
import com.bolsadeideas.springboot.app.models.dto.LineaPresupuestoForm;
import com.bolsadeideas.springboot.app.models.dto.PresupuestoForm;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.EstadoPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;

import javax.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** P-117: PresupuestoService contra H2 (alta, edición de líneas, duplicar, borrar y aislamiento). */
@DataJpaTest
@Import({PresupuestoService.class, NumeracionPresupuestoService.class, PresupuestoCalculoService.class,
        FacturaFiscalService.class})
class PresupuestoServiceJpaTest {
    @Autowired PresupuestoService servicio;
    @Autowired EmpresaRepository empresas;
    @Autowired IClienteDao clientes;
    @Autowired IProductoDao productos;
    @Autowired PresupuestoDao presupuestos;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    Empresa a;
    Empresa b;
    Cliente clienteA;
    Cliente clienteB;
    Producto anillo;
    Producto engaste;
    Producto productoB;

    @BeforeEach
    void datos() {
        a = empresa("Taller A");
        b = empresa("Taller B");
        clienteA = cliente("Cliente A", a);
        clienteB = cliente("Cliente B", b);
        anillo = producto("Anillo", a);
        engaste = producto("Engaste", a);
        productoB = producto("Pulsera", b);
        TenantContext.setCurrentTenant(a.getId());
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    @Test
    void altaEdicionDuplicadoYBorradoEnBaseDeDatos() {
        Presupuesto creado = servicio.guardar(datos(null, clienteA), List.of(
                linea(anillo, "2", "100", "10"), linea(engaste, "1", "50", "0"))).getPresupuesto();
        em.flush();
        em.clear();
        String anio = String.valueOf(LocalDate.now().getYear());
        assertEquals("PR-" + anio + "-000001", creado.getNumero());

        Presupuesto leido = servicio.obtener(creado.getId());
        assertEquals(2, leido.getItems().size());
        assertEquals(0, new BigDecimal("278.30").compareTo(leido.getTotal()));
        assertEquals(a.getId(), leido.getEmpresa().getId());

        // Edición: cambia el catálogo (no afecta al snapshot) y se sustituyen las líneas.
        anillo.setNombre("Anillo renombrado");
        productos.save(anillo);
        PresupuestoForm editar = datos(creado.getId(), clienteA);
        servicio.guardar(editar, List.of(linea(anillo, "1", "80", "0")));
        em.flush();
        em.clear();
        leido = servicio.obtener(creado.getId());
        assertEquals(1, leido.getItems().size());
        assertEquals("Anillo", leido.getItems().get(0).getConcepto());
        assertEquals(0, new BigDecimal("96.80").compareTo(leido.getTotal()));
        assertEquals(creado.getNumero(), leido.getNumero());
        assertEquals(1L, em.createQuery("select count(i) from ItemPresupuesto i", Long.class).getSingleResult());
        assertEquals(3.0, productos.findById(anillo.getId()).get().getCantidad(), "el stock no cambia");

        Presupuesto copia = servicio.duplicar(creado.getId());
        em.flush();
        assertEquals("PR-" + anio + "-000002", copia.getNumero());
        assertEquals(EstadoPresupuesto.BORRADOR, copia.getEstado());

        servicio.cambiarEstado(creado.getId(), EstadoPresupuesto.ACEPTADO);
        em.flush();
        em.clear();
        assertNotNull(servicio.obtener(creado.getId()).getFechaRespuesta());
        assertThrows(IllegalStateException.class, () -> servicio.eliminar(creado.getId()));

        servicio.eliminar(copia.getId());
        em.flush();
        em.clear();
        assertNull(servicio.obtener(copia.getId()));
        assertEquals(1L, em.createQuery("select count(i) from ItemPresupuesto i", Long.class).getSingleResult());
    }

    @Test
    void otraEmpresaNoVeNiModificaNada() {
        Presupuesto deA = servicio.guardar(datos(null, clienteA), List.of(linea(anillo, "1", "10", "0"))).getPresupuesto();
        em.flush();
        em.clear();

        TenantContext.setCurrentTenant(b.getId());
        assertNull(servicio.obtener(deA.getId()));
        assertTrue(servicio.buscar(new FiltroPresupuesto(), PageRequest.of(0, 10)).isEmpty());
        assertTrue(servicio.buscar(new FiltroPresupuesto(clienteA.getId(), null, null, null, null), PageRequest.of(0, 10)).isEmpty());
        assertTrue(servicio.listarPorCliente(clienteA.getId(), PageRequest.of(0, 10)).isEmpty());
        assertThrows(AccessDeniedException.class, () -> servicio.cambiarEstado(deA.getId(), EstadoPresupuesto.ENVIADO));
        assertThrows(AccessDeniedException.class, () -> servicio.duplicar(deA.getId()));
        assertThrows(AccessDeniedException.class, () -> servicio.eliminar(deA.getId()));
        assertThrows(AccessDeniedException.class, () -> servicio.guardar(datos(deA.getId(), clienteB), List.of(linea(productoB, "1", "1", "0"))));
        // Alta en B con cliente o producto de A
        assertThrows(AccessDeniedException.class, () -> servicio.guardar(datos(null, clienteA), List.of(linea(productoB, "1", "1", "0"))));
        assertThrows(AccessDeniedException.class, () -> servicio.guardar(datos(null, clienteB), List.of(linea(anillo, "1", "1", "0"))));
        assertTrue(servicio.buscarProductos("anillo").isEmpty());
        em.flush();
        em.clear();

        TenantContext.setCurrentTenant(a.getId());
        Presupuesto intacto = servicio.obtener(deA.getId());
        assertEquals(EstadoPresupuesto.BORRADOR, intacto.getEstado());
        assertEquals(1, presupuestos.count());
        assertEquals(1, servicio.buscar(new FiltroPresupuesto(), PageRequest.of(0, 10)).getTotalElements());
        assertEquals(1, servicio.buscarProductos("anillo").size());
    }

    private static PresupuestoForm datos(Long id, Cliente cliente) {
        PresupuestoForm d = new PresupuestoForm();
        d.setId(id);
        d.setClienteId(cliente.getId());
        d.setFechaEmision(LocalDate.now());
        d.setFechaValidez(LocalDate.now().plusDays(30));
        d.setIvaPorcentaje(new BigDecimal("21"));
        return d;
    }

    private static LineaPresupuestoForm linea(Producto producto, String cantidad, String precio, String dto) {
        return new LineaPresupuestoForm(producto.getId(), new BigDecimal(cantidad), new BigDecimal(precio), new BigDecimal(dto));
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
