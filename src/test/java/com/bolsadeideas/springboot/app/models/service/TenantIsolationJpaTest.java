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
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Proveedor;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.entity.ArchivoAdjunto;
import com.bolsadeideas.springboot.app.models.entity.Albaran;
import com.bolsadeideas.springboot.app.models.entity.Notificacion;
import com.bolsadeideas.springboot.app.models.entity.OrdenProduccion;
import com.bolsadeideas.springboot.app.models.entity.configuracion.Servicio;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import javax.persistence.EntityManager;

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
}
