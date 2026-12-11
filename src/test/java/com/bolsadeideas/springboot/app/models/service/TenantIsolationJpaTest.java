package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.IClienteDao;
import com.bolsadeideas.springboot.app.models.dao.ProveedorDao;
import com.bolsadeideas.springboot.app.models.dao.PedidoDao;
import com.bolsadeideas.springboot.app.models.dao.ArchivoAdjuntoDao;
import com.bolsadeideas.springboot.app.models.dao.AlbaranDao;
import com.bolsadeideas.springboot.app.models.dao.NotificacionRepository;
import com.bolsadeideas.springboot.app.models.dao.OrdenProduccionRepository;
import com.bolsadeideas.springboot.app.models.dao.configuracion.ServicioDao;
import com.bolsadeideas.springboot.app.models.dao.IProductoDao;
import com.bolsadeideas.springboot.app.models.dao.PresupuestoDao;
import com.bolsadeideas.springboot.app.models.dao.PresupuestoSpecs;
import com.bolsadeideas.springboot.app.models.entity.EstadoPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.ItemPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Proveedor;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.entity.ArchivoAdjunto;
import com.bolsadeideas.springboot.app.models.entity.Albaran;
import com.bolsadeideas.springboot.app.models.entity.Notificacion;
import com.bolsadeideas.springboot.app.models.entity.OrdenProduccion;
import com.bolsadeideas.springboot.app.models.entity.configuracion.Servicio;
import com.bolsadeideas.springboot.app.models.dto.LineaInventarioValorado;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import javax.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.data.domain.PageRequest;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
class TenantIsolationJpaTest {
    @Autowired EmpresaRepository empresas;
    @Autowired ProveedorDao proveedores;
    @Autowired IClienteDao clientes;
    @Autowired ServicioDao servicios;
    @Autowired PedidoDao pedidos;
    @Autowired ArchivoAdjuntoDao archivos;
    @Autowired AlbaranDao albaranes;
    @Autowired NotificacionRepository notificaciones;
    @Autowired OrdenProduccionRepository ordenes;
    @Autowired IProductoDao productos;
    @Autowired PresupuestoDao presupuestos;
    @Autowired EntityManager em;
    @MockBean IUploadFileService uploadFileService;

    @Test
    void proveedoresYClientesSeFiltranAunqueNoSeActiveFiltroHibernate() {
        Empresa primera = new Empresa(); primera.setNombre("Primera"); primera = empresas.save(primera);
        Empresa segunda = new Empresa(); segunda.setNombre("Segunda"); segunda = empresas.save(segunda);
        Proveedor ajeno = new Proveedor(); ajeno.setVnombre("Proveedor ajeno"); ajeno.setEmpresa(primera); proveedores.save(ajeno);
        Cliente clienteAjeno = new Cliente(); clienteAjeno.setNombre("Cliente ajeno"); clienteAjeno.setEmpresa(primera); clientes.save(clienteAjeno);
        em.flush(); em.clear();
        assertTrue(proveedores.findByEmpresaId(segunda.getId()).isEmpty());
        assertTrue(proveedores.findByNproveedorAndEmpresaId(ajeno.getNproveedor(), segunda.getId()).isEmpty());
        assertTrue(clientes.findByEmpresaId(segunda.getId()).isEmpty());
        assertTrue(clientes.findByIdAndEmpresaId(clienteAjeno.getId(), segunda.getId()).isEmpty());
        Servicio servicioAjeno = new Servicio(); servicioAjeno.setNombre("Servicio ajeno"); servicioAjeno.setEmpresa(primera); servicios.save(servicioAjeno);
        em.flush(); em.clear();
        assertTrue(servicios.findByEmpresaId(segunda.getId()).isEmpty());
        assertTrue(servicios.findByIdAndEmpresaId(servicioAjeno.getId(), segunda.getId()).isEmpty());
        Pedido pedidoAjeno = new Pedido(); pedidoAjeno.setCliente(clienteAjeno); pedidoAjeno.setEmpresa(primera); pedidos.save(pedidoAjeno);
        em.flush();
        ArchivoAdjunto fotoAjena = new ArchivoAdjunto(pedidoAjeno.getNpedido(), "foto.jpg", "https://example.test/foto.jpg");
        archivos.save(fotoAjena); em.flush(); em.clear();
        assertTrue(archivos.findDePedidoYEmpresa(pedidoAjeno.getNpedido(), segunda.getId()).isEmpty());
        assertTrue(archivos.findPorNombreYEmpresa("foto.jpg", segunda.getId()).isEmpty());
        Albaran albaranAjeno = new Albaran(); albaranAjeno.setCliente(clienteAjeno); albaranAjeno.setEmpresa(primera); albaranes.save(albaranAjeno);
        Notificacion avisoAjeno = new Notificacion(); avisoAjeno.setMensaje("Aviso privado"); avisoAjeno.setEmpresa(primera); notificaciones.save(avisoAjeno);
        OrdenProduccion ordenAjena = new OrdenProduccion(); ordenAjena.setEmpresa(primera); ordenAjena.setPesoEntradaGr(0.0); ordenes.save(ordenAjena);
        em.flush(); em.clear();
        assertTrue(albaranes.findByEmpresaId(segunda.getId()).isEmpty());
        assertTrue(albaranes.findByIdAndEmpresaId(albaranAjeno.getId(), segunda.getId()).isEmpty());
        assertTrue(notificaciones.findByEmpresaId(segunda.getId()).isEmpty());
        assertTrue(ordenes.findByIdAndEmpresaId(ordenAjena.getId(), segunda.getId()).isEmpty());
    }

    @Test
    void presupuestosDeUnaEmpresaNoSeVenDesdeOtra() {
        Empresa primera = new Empresa(); primera.setNombre("Primera"); primera = empresas.save(primera);
        Empresa segunda = new Empresa(); segunda.setNombre("Segunda"); segunda = empresas.save(segunda);
        Cliente cliente = new Cliente(); cliente.setNombre("Cliente ajeno"); cliente.setEmpresa(primera); clientes.save(cliente);
        Producto producto = new Producto(); producto.setNombre("Anillo"); producto.setCodigo("A1"); producto.setPrecio(10.0);
        producto.setPrecioCompra(5.0); producto.setCantidad(1.0); producto.setEmpresa(primera); productos.save(producto);
        Presupuesto ajeno = new Presupuesto();
        ajeno.setEmpresa(primera); ajeno.setCliente(cliente);
        ajeno.setEjercicio(2026); ajeno.setNumeroSerie(1); ajeno.setNumero("PR-2026-000001");
        LocalDate hoy = LocalDate.of(2026, 12, 9);
        ajeno.setFechaEmision(hoy); ajeno.setFechaValidez(hoy.plusDays(30));
        ajeno.setIvaPorcentaje(new BigDecimal("21")); ajeno.setBaseImponible(new BigDecimal("10.00"));
        ajeno.setCuotaIva(new BigDecimal("2.10")); ajeno.setTotal(new BigDecimal("12.10"));
        ItemPresupuesto linea = new ItemPresupuesto(); linea.setProducto(producto); linea.setConcepto("Anillo");
        linea.setCantidad(BigDecimal.ONE); linea.setPrecioUnitario(new BigDecimal("10.00")); linea.setImporte(new BigDecimal("10.00"));
        ajeno.addItem(linea);
        presupuestos.save(ajeno);
        em.flush(); em.clear();

        Long otra = segunda.getId();
        assertTrue(presupuestos.findByIdAndEmpresaId(ajeno.getId(), otra).isEmpty());
        assertTrue(presupuestos.findDetalle(ajeno.getId(), otra).isEmpty());
        assertTrue(presupuestos.findByEmpresaIdAndClienteId(otra, cliente.getId(), PageRequest.of(0, 10)).isEmpty());
        assertTrue(presupuestos.findAll(PresupuestoSpecs.filtrar(otra, null, null, null, null, null, hoy)).isEmpty());
        assertTrue(presupuestos.findAll(PresupuestoSpecs.filtrar(otra, cliente.getId(), EstadoPresupuesto.BORRADOR,
                hoy, hoy, "PR-2026", hoy)).isEmpty());
        assertEquals(0, presupuestos.ultimoNumero(otra, 2026));
        // Control: la empresa propietaria sí lo ve.
        assertTrue(presupuestos.findDetalle(ajeno.getId(), primera.getId()).isPresent());
        assertEquals(1, presupuestos.ultimoNumero(primera.getId(), 2026));
    }

    @Test
    void informeDeInventarioDeUnaEmpresaNoVeProductosDeOtra() {
        Empresa primera = new Empresa(); primera.setNombre("Primera"); primera = empresas.save(primera);
        Empresa segunda = new Empresa(); segunda.setNombre("Segunda"); segunda = empresas.save(segunda);
        Producto propio = new Producto(); propio.setNombre("Propio"); propio.setCodigo("P1"); propio.setPrecio(1.0);
        propio.setPrecioCompra(2.0); propio.setCantidad(3.0); propio.setTipoMaterial("ORO"); propio.setEmpresa(primera);
        productos.save(propio);
        Producto ajeno = new Producto(); ajeno.setNombre("Ajeno"); ajeno.setCodigo("X1"); ajeno.setPrecio(1.0);
        ajeno.setPrecioCompra(100.0); ajeno.setCantidad(1.0); ajeno.setTipoMaterial("ORO"); ajeno.setEmpresa(segunda);
        productos.save(ajeno);
        em.flush(); em.clear();

        Long id = primera.getId();
        assertEquals(java.util.Collections.singletonList("P1"), productos.lineasValoradasDeEmpresa(id).stream()
                .map(LineaInventarioValorado::getCodigo).collect(java.util.stream.Collectors.toList()));
        assertEquals(java.util.Collections.singletonList("P1"), productos.stockBajoDeEmpresa(id, 5.0).stream()
                .map(LineaInventarioValorado::getCodigo).collect(java.util.stream.Collectors.toList()));
        assertEquals(6.0, productos.valorCompraDeEmpresa(id), 0.005);
        assertEquals(1, productos.totalesPorMaterialDeEmpresa(id).size());
        assertEquals(1L, productos.totalesPorMaterialDeEmpresa(id).get(0).getNumProductos());
        assertEquals(6.0, productos.totalesPorMaterialDeEmpresa(id).get(0).getValorCompra(), 0.005);
    }
}
