package com.bolsadeideas.springboot.app.models.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

import javax.persistence.EntityManager;

import com.bolsadeideas.springboot.app.models.dao.*;
import com.bolsadeideas.springboot.app.models.entity.*;
import com.bolsadeideas.springboot.app.util.TenantContext;
import net.sf.jasperreports.engine.*;
import net.sf.jasperreports.engine.data.JRBeanCollectionDataSource;
import org.hibernate.Hibernate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ResourceLoader;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClienteServiceImpl implements IClienteService {

    @Autowired
    private IClienteDao clienteDao;

    @Autowired
    private NumeracionRegistroService numeracionRegistroService;

    @Autowired
    private IProductoDao productoDao;

    @Autowired
    private IFacturaDao facturaDao;

    @Autowired
    private AlbaranDao albaranDAO;

    @Autowired
    private PedidoDao pedidoDao;

    @Autowired
    private ResourceLoader resourceLoader;

    private final Logger log = LoggerFactory.getLogger(getClass());


    EntityManager em;

    @Override
    public Cliente findByUsername(String username) {
        return clienteDao.findByUsername(username);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Cliente> findAll() {
        return clienteDao.findByEmpresaId(empresaActual());
    }

    @Override
    @Transactional
    public Cliente save(Cliente cliente) {
        Long empresaId = empresaActual();
        if (cliente.getId() != null) {
            Cliente existente = clienteDao.findByIdAndEmpresaId(cliente.getId(), empresaId)
                    .orElseThrow(() -> new org.springframework.security.access.AccessDeniedException("Cliente ajeno a esta empresa"));
            cliente.setNumeroEmpresa(existente.getNumeroEmpresa());
        } else cliente.setNumeroEmpresa(null);
        Empresa empresa = new Empresa();
        empresa.setId(empresaId);
        cliente.setEmpresa(empresa);
        numeracionRegistroService.cliente(cliente, empresaId);
        clienteDao.save(cliente);

        return cliente;
    }

    @Override
    @Transactional(readOnly = true)
    public Cliente findOne(Long id) {
        return clienteDao.findByIdAndEmpresaId(id, empresaActual()).orElse(null);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        Cliente cliente = findOne(id);
        if (cliente != null) clienteDao.delete(cliente);

    }

    @Override
    @Transactional(readOnly = true)
    public Page<Cliente> findAll(Pageable pageable) {
        return clienteDao.findByEmpresaId(empresaActual(), pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Producto> findByNombre(String term) {
        return productoDao.findByEmpresaIdAndCodigoContainingIgnoreCase(empresaActual(), term);
    }

    @Override
    public List<Producto> findAllProducto() {
        return productoDao.findByEmpresaId(empresaActual());
    }

    @Override
    @Transactional
    public void saveFactura(Factura factura) {
        if (factura.getId() != null) {
            throw new IllegalStateException("La factura emitida no se puede modificar.");
        }
        Long empresaId = empresaActual();
        if (factura.getCliente() == null || clienteDao.findByIdAndEmpresaId(factura.getCliente().getId(), empresaId).isEmpty())
            throw new org.springframework.security.access.AccessDeniedException("Cliente ajeno a esta empresa");
        Empresa empresa = new Empresa();
        empresa.setId(empresaId);
        factura.setEmpresa(empresa);
        facturaDao.save(factura);
    }

    @Override
    @Transactional(readOnly = true)
    public Producto findProductoById(Long id) {
        return productoDao.findByIdAndEmpresaId(id, empresaActual()).orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public Factura findFacturaById(Long id) {
        Factura factura = facturaDao.findDetalleById(id).orElse(null);
        return factura != null && factura.getEmpresa() != null && empresaActual().equals(factura.getEmpresa().getId()) ? factura : null;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Factura> findFacturaByIdPage(Long id, Pageable pageRequestFactura) {
        return inicializarLineas(facturaDao.findByEmpresaIdAndClienteId(empresaActual(), id, pageRequestFactura));
    }

    @Override
    @Transactional
    public void deleteFactura(Long id) {
        Factura factura = facturaDao.findByIdAndEmpresaId(id, empresaActual()).orElse(null);
        if (factura != null && (factura.getNfactura() != null || factura.getSerieFactura() != null)) {
            throw new IllegalStateException("La factura emitida no se puede eliminar.");
        }
        if (factura != null) facturaDao.delete(factura);
    }

    private Long empresaActual() {
        Long id = TenantContext.getCurrentTenant();
        if (id == null) throw new org.springframework.security.access.AccessDeniedException("Empresa no identificada");
        return id;
    }

    @Override
    public void deletePedido(Long id) {
        pedidoDao.findByNpedidoAndEmpresaId(id, empresaActual()).ifPresent(pedidoDao::delete);
    }


    @Override
    @Transactional // P-165: findOne (transaccional) se llama desde aquí; sin esto Sonar java:S2229
    public void saveAlbaran(Albaran albaran) {
        Long empresaId = empresaActual();
        if (albaran.getId() != null && albaranDAO.findByIdAndEmpresaId(albaran.getId(), empresaId).isEmpty())
            throw new org.springframework.security.access.AccessDeniedException("Albarán ajeno a esta empresa");
        if (albaran.getCliente() == null || findOne(albaran.getCliente().getId()) == null)
            throw new org.springframework.security.access.AccessDeniedException("Cliente ajeno a esta empresa");
        Empresa empresa = new Empresa(); empresa.setId(empresaId); albaran.setEmpresa(empresa);
        albaranDAO.save(albaran);

    }

    @Override
    public Albaran findAlbaranById(Long id) {

        return albaranDAO.findByIdAndEmpresaId(id, empresaActual()).orElse(null);
    }

    @Transactional(readOnly = true)
    @Override
    public Pedido findPedidoById(Long id) {
        Pedido pedido = pedidoDao.findByNpedidoAndEmpresaId(id, empresaActual()).orElse(null);
        if (pedido != null) {
            if (pedido.getCliente() != null) {
                pedido.getCliente().getNombre(); // fuerza la carga dentro de la sesión activa
            }
            // Inicializar la colección para evitar LazyInitializationException en la vista
            if (pedido.getArchivosAdjuntos() != null) {
                pedido.getArchivosAdjuntos().size();
            }
        }
        return pedido;
    }

    @Override
    public void deleteAlbaran(Long id) {
        albaranDAO.findByIdAndEmpresaId(id, empresaActual()).ifPresent(albaranDAO::delete);

    }

    @Override
    public Page<Cliente> findByNombreListar(String cliente, Pageable pageable) {

        return clienteDao.findByEmpresaIdAndNombreContainingIgnoreCase(empresaActual(), cliente, pageable);
    }

    /**
     * Sin implementar: devuelve null. Solo lo usan MaterialController y ProveedoresController
     * como {@code countCliente}, que no se muestra en ninguna plantilla. Pendiente de eliminar.
     */
    @Deprecated
    public Object count() {
        return null;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Factura> findByvenviadoagestor(Pageable pageRequest) {
        return inicializarLineas(facturaDao.pendientesDeEmpresa(empresaActual(), pageRequest));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Factura> findByvenviadoagestorS(Pageable pageRequest) {
        return inicializarLineas(facturaDao.contabilizadasDeEmpresa(empresaActual(), pageRequest));
    }

    /**
     * P-133: con {@code spring.jpa.open-in-view=false} las vistas leen las facturas sin sesión de Hibernate.
     * Carga aquí (dentro de la transacción) el cliente, las líneas y el producto de las líneas sin snapshot
     * para que {@code getBaseImponible()} y {@code getTotalAPagar()} no lancen LazyInitializationException.
     * Las líneas se cargan por lotes gracias a {@code @BatchSize} en {@code Factura.items}.
     */
    private Page<Factura> inicializarLineas(Page<Factura> facturas) {
        if (facturas == null) {
            return Page.empty();
        }
        for (Factura factura : facturas.getContent()) {
            if (factura == null) {
                continue;
            }
            Hibernate.initialize(factura.getCliente());
            Hibernate.initialize(factura.getItems());
            if (factura.getItems() == null) {
                continue;
            }
            for (ItemFactura item : factura.getItems()) {
                if (item != null && item.getPrecioEmitido() == null) {
                    Hibernate.initialize(item.getProducto());
                }
            }
        }
        return facturas;
    }

    @Override
    public Optional<Factura> findOneBy(Long id) {
        return facturaDao.findByIdAndEmpresaId(id, empresaActual());
    }

    @Override
    public Page<Factura> findByClienteAndProveedorAndLugarAndEmviadoS(String desde, String hasta, String cliente, Pageable pageable) {
        log.info("serv S");
        return clienteDao.findByClienteAndProveedorAndLugarAndEnviadoS(empresaActual(), desde, hasta, cliente, pageable);
    }

    @Override
    public Page<Factura> findByClienteAndProveedorAndLugarAndEmviadoN(String desde, String hasta, String cliente, Pageable pageable) {
        log.info("serv N");
        return clienteDao.findByClienteAndProveedorAndLugarAndEnviadoN(empresaActual(), desde, hasta, cliente, pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Factura> findByClienteAndProveedorAndTipo(String cliente, String tipo, Pageable pageable) {
        return inicializarLineas(clienteDao.findByClienteAndProveedorAndTipos(empresaActual(), cliente, tipo, pageable));
    }

    @Override
    public Factura listarFactuaByNumero(String numero) {

        return clienteDao.listarFactuaByNumero(empresaActual(), numero);
    }

    @Override
    public Page<Factura> findAllByCliente(Long id, Pageable pageable) {
        return clienteDao.findByCliente(empresaActual(), id, pageable);
    }


    @Override
    public Page<Factura> findFacturaAll(Pageable pageable) {
        return facturaDao.findByEmpresaId(empresaActual(), pageable);
    }


    @Override
    public JasperPrint generateJasperPrints(String cliente, String tipo) throws IOException, JRException {

        org.springframework.core.io.Resource resourceFoto = resourceLoader.getResource("classpath:static/jasperReport/logoTallerJoyeria.png");
        InputStream logoEmpresa = resourceFoto.getInputStream();

        //obtener el listado de pedidos con parametros de estado y cliente
        Iterable<Factura> pedido = findAllByClienteAndTipo(cliente, tipo);

        log.info("servicio "+cliente+tipo);
        // Obtener la ruta del archivo JRXML desde el directorio static
        org.springframework.core.io.Resource resources = resourceLoader.getResource("classpath:static/jasperReport/albaran.jrxml");
        InputStream jrxmlFilePath = resources.getInputStream();

        // Obtener la plantilla del informe (.jrxml) y compilarla
        JasperReport jasperReport = JasperCompileManager.compileReport(jrxmlFilePath);

        // Crear el DataSource del informe
        JRBeanCollectionDataSource ds = new JRBeanCollectionDataSource((Collection<?>) pedido);

        // Mapa de parámetros para el informe
        Map<String, Object> parameters = new HashMap<>();

        // Llenar los parámetros del informe (si es necesario)
        parameters.put("ds", ds);
        parameters.put("logo", logoEmpresa);

        // Generar el informe
        return JasperFillManager.fillReport(jasperReport, parameters, ds);
    }

    private Iterable<Factura> findAllByClienteAndTipo(String cliente, String tipo) {
        return clienteDao.findByClienteAndProveedorAndTipo(empresaActual(), cliente, tipo);
    }


    /*
        @Override
        public Factura obtenerUltimaFactura() {
            return clienteDao.findTopByOrderByNfacturaDesc();
        }*/
    @Override
    public Factura modificarContbilizar(Factura factura) {
        Long empresaId = empresaActual();
        if (factura.getId() != null && facturaDao.findByIdAndEmpresaId(factura.getId(), empresaId).isEmpty())
            throw new org.springframework.security.access.AccessDeniedException("Factura ajena a esta empresa");
        com.bolsadeideas.springboot.app.models.entity.Empresa empresa = new com.bolsadeideas.springboot.app.models.entity.Empresa();
        empresa.setId(empresaId); factura.setEmpresa(empresa);
        if (factura.getId() == null) {
            em.persist(factura);
            return factura;
        } else {
            return em.merge(factura);
        }
    }

    /**
     * Sin implementar y sin llamadas. Lanza excepción para que un uso futuro falle de forma visible.
     * Pendiente de eliminar junto con su declaración en {@link IClienteService}.
     */
    @Deprecated
    @Override
    public Page<Factura> findByClienteAndProveedorAndLugarAndEnviadoSS(String cliente, String proveedor, String lugar,
                                                                       Pageable pageable) {
        throw new UnsupportedOperationException("findByClienteAndProveedorAndLugarAndEnviadoSS no está implementado");
    }


}
