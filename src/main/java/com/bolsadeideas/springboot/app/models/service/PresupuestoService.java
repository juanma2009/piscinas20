package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.IClienteDao;
import com.bolsadeideas.springboot.app.models.dao.IProductoDao;
import com.bolsadeideas.springboot.app.models.dao.PedidoDao;
import com.bolsadeideas.springboot.app.models.dao.PresupuestoDao;
import com.bolsadeideas.springboot.app.models.dao.PresupuestoSpecs;
import com.bolsadeideas.springboot.app.models.dto.FiltroPresupuesto;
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
import org.hibernate.Hibernate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Presupuestos (P-117 fase 1). La empresa sale siempre de {@link TenantContext#requireTenant()}
 * y todas las consultas filtran por ella de forma explícita. Un id de otra empresa
 * (presupuesto, cliente, pedido o producto) lanza {@link AccessDeniedException}.
 * Nunca toca el stock de los productos.
 */
@Service
@Transactional
public class PresupuestoService {

    public static final String NO_EXISTE = "El presupuesto no existe";
    public static final String NO_EDITABLE = "Un presupuesto aceptado o rechazado no se puede modificar";
    public static final String AVISO_REENVIAR = "Has modificado un presupuesto ya enviado; vuelve a enviarlo al cliente";
    public static final int DIAS_VALIDEZ = 30;

    private static final int MAX_PRODUCTOS_BUSQUEDA = 30;

    private final Logger log = LoggerFactory.getLogger(getClass());

    private final PresupuestoDao presupuestos;
    private final IClienteDao clientes;
    private final IProductoDao productos;
    private final PedidoDao pedidos;
    private final NumeracionPresupuestoService numeracion;
    private final PresupuestoCalculoService calculo;
    private final FacturaFiscalService fiscal;

    public PresupuestoService(PresupuestoDao presupuestos, IClienteDao clientes, IProductoDao productos,
                              PedidoDao pedidos, NumeracionPresupuestoService numeracion,
                              PresupuestoCalculoService calculo, FacturaFiscalService fiscal) {
        this.presupuestos = presupuestos;
        this.clientes = clientes;
        this.productos = productos;
        this.pedidos = pedidos;
        this.numeracion = numeracion;
        this.calculo = calculo;
        this.fiscal = fiscal;
    }

    // ---------------------------------------------------------------- lectura

    /** Listado paginado con filtros, ordenado por fecha de emisión y número descendentes. */
    @Transactional(readOnly = true)
    public Page<Presupuesto> buscar(FiltroPresupuesto filtro, Pageable pageable) {
        Long empresaId = TenantContext.requireTenant();
        FiltroPresupuesto f = filtro == null ? new FiltroPresupuesto() : filtro;
        Pageable ordenado = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), PresupuestoSpecs.ORDEN_LISTADO);
        Page<Presupuesto> pagina = presupuestos.findAll(
                PresupuestoSpecs.filtrar(empresaId, f.getCliente(), f.getEstado(), f.getDesde(), f.getHasta(),
                        f.getNumero(), LocalDate.now()), ordenado);
        // open-in-view=false: la vista necesita el nombre del cliente ya cargado.
        pagina.getContent().forEach(p -> Hibernate.initialize(p.getCliente()));
        return pagina;
    }

    /** Presupuesto de la empresa actual con cliente, empresa, pedido y líneas; null si no es suyo. */
    @Transactional(readOnly = true)
    public Presupuesto obtener(Long id) {
        if (id == null) return null;
        Long empresaId = TenantContext.requireTenant();
        Presupuesto p = presupuestos.findDetalle(id, empresaId).orElse(null);
        if (p != null) {
            p.getItems().forEach(i -> Hibernate.initialize(i.getProducto()));
        }
        return p;
    }

    /** Presupuestos de un cliente de la empresa (ficha del cliente). Cliente ajeno: página vacía. */
    @Transactional(readOnly = true)
    public Page<Presupuesto> listarPorCliente(Long clienteId, Pageable pageable) {
        Long empresaId = TenantContext.requireTenant();
        if (clienteId == null || clientes.findByIdAndEmpresaId(clienteId, empresaId).isEmpty()) {
            return Page.empty(pageable);
        }
        Pageable ordenado = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), PresupuestoSpecs.ORDEN_LISTADO);
        return presupuestos.findByEmpresaIdAndClienteId(empresaId, clienteId, ordenado);
    }

    /** Clientes de la empresa para los selectores. */
    @Transactional(readOnly = true)
    public List<Cliente> clientesDeEmpresa() {
        return clientes.findByEmpresaId(TenantContext.requireTenant());
    }

    /** Pedidos del cliente dentro de la empresa (selector opcional). Cliente ajeno: lista vacía. */
    @Transactional(readOnly = true)
    public List<Pedido> pedidosDeCliente(Long clienteId) {
        Long empresaId = TenantContext.requireTenant();
        if (clienteId == null || clientes.findByIdAndEmpresaId(clienteId, empresaId).isEmpty()) {
            return Collections.emptyList();
        }
        return pedidos.findByEmpresaIdAndClienteId(empresaId, clienteId);
    }

    /** Buscador de productos del catálogo de la empresa por nombre o código. */
    @Transactional(readOnly = true)
    public List<Producto> buscarProductos(String termino) {
        Long empresaId = TenantContext.requireTenant();
        String t = termino == null ? "" : termino.trim().toLowerCase(Locale.ROOT);
        return productos.findByEmpresaId(empresaId).stream()
                .filter(p -> t.isEmpty() || contiene(p.getNombre(), t) || contiene(p.getCodigo(), t))
                .limit(MAX_PRODUCTOS_BUSQUEDA)
                .collect(Collectors.toList());
    }

    /** Ids de los clientes que son empresa (regla de {@link FacturaFiscalService#esEmpresa}). */
    public Set<Long> idsClientesEmpresa(Collection<Cliente> lista) {
        Set<Long> ids = new HashSet<>();
        if (lista == null) return ids;
        for (Cliente c : lista) {
            if (c != null && c.getId() != null && fiscal.esEmpresa(c)) ids.add(c.getId());
        }
        return ids;
    }

    /**
     * Rellena concepto e importe de las líneas para repintar el formulario tras un error.
     * El concepto sale del snapshot guardado (si la línea ya estaba en el presupuesto) o del
     * producto de la empresa; nunca de lo enviado por el navegador. Productos ajenos o
     * inexistentes quedan sin concepto. No modifica nada en base de datos.
     */
    @Transactional(readOnly = true)
    public void completarLineas(Long presupuestoId, List<LineaPresupuestoForm> lineas) {
        if (lineas == null || lineas.isEmpty()) return;
        Long empresaId = TenantContext.requireTenant();
        Map<Long, String> previos = new HashMap<>();
        if (presupuestoId != null) {
            presupuestos.findDetalle(presupuestoId, empresaId).ifPresent(p -> {
                for (ItemPresupuesto item : p.getItems()) {
                    if (item.getProducto() != null && item.getProducto().getId() != null) {
                        previos.putIfAbsent(item.getProducto().getId(), item.getConcepto());
                    }
                }
            });
        }
        Map<Long, String> catalogo = new HashMap<>();
        for (LineaPresupuestoForm linea : lineas) {
            Long productoId = linea.getProductoId();
            String concepto = null;
            if (productoId != null) {
                concepto = previos.get(productoId);
                if (concepto == null) {
                    concepto = catalogo.computeIfAbsent(productoId, id -> productos.findByIdAndEmpresaId(id, empresaId)
                            .map(PresupuestoService::conceptoDe).orElse(null));
                }
            }
            linea.setConcepto(concepto);
            linea.setImporte(PresupuestoCalculoService.importeLinea(linea.getCantidad(), linea.getPrecio(), linea.getDescuento()));
        }
    }

    public boolean esEmpresa(Cliente cliente) {
        return fiscal.esEmpresa(cliente);
    }

    public String nifCliente(Cliente cliente) {
        return fiscal.nifRegistrado(cliente);
    }

    // ---------------------------------------------------------------- alta y edición

    /** Presupuesto nuevo con los valores por defecto (S2, S5). Un cliente de otra empresa se ignora. */
    @Transactional(readOnly = true)
    public Presupuesto nuevo(Long clienteId) {
        Long empresaId = TenantContext.requireTenant();
        Presupuesto p = new Presupuesto();
        LocalDate hoy = LocalDate.now();
        p.setFechaEmision(hoy);
        p.setFechaValidez(hoy.plusDays(DIAS_VALIDEZ));
        p.setIvaPorcentaje(PresupuestoCalculoService.IVA_POR_DEFECTO);
        p.setEstado(EstadoPresupuesto.BORRADOR);
        if (clienteId != null) {
            clientes.findByIdAndEmpresaId(clienteId, empresaId).ifPresent(p::setCliente);
        }
        return p;
    }

    /**
     * Alta ({@code datos.id == null}) o edición. De {@code datos} solo se leen los campos
     * editables y los ids de cliente y pedido; todo se vuelve a cargar filtrando por empresa.
     *
     * @throws AccessDeniedException          si el presupuesto, cliente, pedido o algún producto no es de la empresa
     * @throws IllegalStateException          si el presupuesto está ACEPTADO o RECHAZADO ({@link #NO_EDITABLE})
     * @throws PresupuestoValidacionException con los errores del criterio 5 (no se guarda nada)
     */
    public PresupuestoGuardado guardar(Presupuesto datos, List<LineaPresupuestoForm> lineas) {
        Long empresaId = TenantContext.requireTenant();
        boolean alta = datos.getId() == null;

        Presupuesto destino;
        if (alta) {
            destino = new Presupuesto();
            Empresa empresa = new Empresa();
            empresa.setId(empresaId);
            destino.setEmpresa(empresa);
            destino.setEstado(EstadoPresupuesto.BORRADOR);
        } else {
            destino = presupuestos.findDetalle(datos.getId(), empresaId)
                    .orElseThrow(() -> new AccessDeniedException(NO_EXISTE));
            if (!destino.getEstado().permiteEdicion()) {
                throw new IllegalStateException(NO_EDITABLE);
            }
        }

        Cliente cliente = null;
        if (datos.getCliente() != null && datos.getCliente().getId() != null) {
            cliente = clientes.findByIdAndEmpresaId(datos.getCliente().getId(), empresaId)
                    .orElseThrow(() -> new AccessDeniedException("Cliente no válido"));
        }
        Pedido pedido = null;
        if (datos.getPedido() != null && datos.getPedido().getNpedido() != null) {
            pedido = pedidos.findByNpedidoAndEmpresaId(datos.getPedido().getNpedido(), empresaId)
                    .orElseThrow(() -> new AccessDeniedException("Pedido no válido"));
        }

        // Snapshot del concepto ya guardado por producto (S4): editar no cambia el nombre emitido.
        Map<Long, String> conceptosPrevios = new HashMap<>();
        for (ItemPresupuesto previo : destino.getItems()) {
            if (previo.getProducto() != null && previo.getProducto().getId() != null) {
                conceptosPrevios.putIfAbsent(previo.getProducto().getId(), previo.getConcepto());
            }
        }

        // Candidato transitorio: se valida antes de modificar nada.
        Presupuesto candidato = new Presupuesto();
        candidato.setCliente(cliente);
        candidato.setPedido(pedido);
        candidato.setFechaEmision(datos.getFechaEmision());
        candidato.setFechaValidez(datos.getFechaValidez());
        candidato.setIvaPorcentaje(escala(datos.getIvaPorcentaje(), 2));
        candidato.setRetencionIrpf(escala(datos.getRetencionIrpf(), 2));
        candidato.setConcepto(limpio(datos.getConcepto()));
        candidato.setObservaciones(limpio(datos.getObservaciones()));
        candidato.setCondiciones(limpio(datos.getCondiciones()));
        if (lineas != null) {
            for (LineaPresupuestoForm linea : lineas) {
                ItemPresupuesto item = new ItemPresupuesto();
                if (linea.getProductoId() != null) {
                    Producto producto = productos.findByIdAndEmpresaId(linea.getProductoId(), empresaId)
                            .orElseThrow(() -> new AccessDeniedException("Producto no válido"));
                    item.setProducto(producto);
                    String concepto = conceptosPrevios.get(producto.getId());
                    item.setConcepto(concepto != null ? concepto : conceptoDe(producto));
                }
                item.setCantidad(escala(linea.getCantidad(), 3));
                item.setPrecioUnitario(escala(linea.getPrecio(), 2));
                item.setDescuento(linea.getDescuento() == null ? BigDecimal.ZERO.setScale(2) : escala(linea.getDescuento(), 2));
                candidato.addItem(item);
            }
        }

        List<String> errores = new ArrayList<>(calculo.validar(candidato));
        if (pedido != null && cliente != null
                && (pedido.getCliente() == null || !Objects.equals(pedido.getCliente().getId(), cliente.getId()))) {
            errores.add("El pedido elegido no es de ese cliente.");
        }
        if (!errores.isEmpty()) {
            throw new PresupuestoValidacionException(errores);
        }

        // Aplicar al destino.
        destino.setCliente(cliente);
        destino.setPedido(pedido);
        destino.setFechaEmision(candidato.getFechaEmision());
        destino.setFechaValidez(candidato.getFechaValidez());
        destino.setIvaPorcentaje(candidato.getIvaPorcentaje());
        destino.setRetencionIrpf(candidato.getRetencionIrpf());
        destino.setConcepto(candidato.getConcepto());
        destino.setObservaciones(candidato.getObservaciones());
        destino.setCondiciones(candidato.getCondiciones());
        destino.clearItems();
        int orden = 1;
        for (ItemPresupuesto item : new ArrayList<>(candidato.getItems())) {
            item.setOrden(orden++);
            destino.addItem(item);
        }
        calculo.calcular(destino);

        if (alta) {
            destino.setCreadoPor(usuarioActual());
            numeracion.asignar(destino, empresaId);
        }
        Presupuesto guardado = presupuestos.save(destino);
        log.info("Presupuesto {} {} en empresa {}", guardado.getId(), alta ? "creado" : "modificado", empresaId);
        String aviso = !alta && guardado.getEstado() == EstadoPresupuesto.ENVIADO ? AVISO_REENVIAR : null;
        return new PresupuestoGuardado(guardado, alta, aviso);
    }

    // ---------------------------------------------------------------- acciones

    /**
     * Cambio manual de estado (S1). Al pasar a ACEPTADO o RECHAZADO guarda la fecha de
     * respuesta; al reabrir (→ BORRADOR) la borra.
     *
     * @throws AccessDeniedException si no es de la empresa
     * @throws IllegalStateException si la transición no está permitida
     */
    public Presupuesto cambiarEstado(Long id, EstadoPresupuesto destino) {
        Presupuesto p = propio(id);
        EstadoPresupuesto origen = p.getEstado();
        if (origen == null || !origen.puedePasarA(destino)) {
            throw new IllegalStateException("No se puede pasar un presupuesto de "
                    + (origen == null ? "—" : origen.getEtiqueta()) + " a "
                    + (destino == null ? "—" : destino.getEtiqueta()) + ".");
        }
        p.setEstado(destino);
        if (destino == EstadoPresupuesto.ACEPTADO || destino == EstadoPresupuesto.RECHAZADO) {
            p.setFechaRespuesta(LocalDateTime.now());
        } else if (destino == EstadoPresupuesto.BORRADOR) {
            p.setFechaRespuesta(null);
        }
        Presupuesto guardado = presupuestos.save(p);
        log.info("Presupuesto {} pasa de {} a {}", id, origen, destino);
        return guardado;
    }

    /** Copia como BORRADOR nuevo: número nuevo, fechas de hoy, mismas líneas e importes recalculados. */
    public Presupuesto duplicar(Long id) {
        Long empresaId = TenantContext.requireTenant();
        Presupuesto origen = presupuestos.findDetalle(id, empresaId)
                .orElseThrow(() -> new AccessDeniedException(NO_EXISTE));
        Presupuesto copia = new Presupuesto();
        Empresa empresa = new Empresa();
        empresa.setId(empresaId);
        copia.setEmpresa(empresa);
        copia.setCliente(origen.getCliente());
        copia.setPedido(origen.getPedido());
        LocalDate hoy = LocalDate.now();
        copia.setFechaEmision(hoy);
        copia.setFechaValidez(hoy.plusDays(DIAS_VALIDEZ));
        copia.setEstado(EstadoPresupuesto.BORRADOR);
        copia.setIvaPorcentaje(origen.getIvaPorcentaje());
        copia.setRetencionIrpf(fiscal.esEmpresa(origen.getCliente()) ? origen.getRetencionIrpf() : null);
        copia.setConcepto(origen.getConcepto());
        copia.setObservaciones(origen.getObservaciones());
        copia.setCondiciones(origen.getCondiciones());
        for (ItemPresupuesto item : origen.getItems()) {
            ItemPresupuesto nueva = new ItemPresupuesto();
            nueva.setProducto(item.getProducto());
            nueva.setConcepto(item.getConcepto());
            nueva.setCantidad(item.getCantidad());
            nueva.setPrecioUnitario(item.getPrecioUnitario());
            nueva.setDescuento(item.getDescuento());
            nueva.setOrden(item.getOrden());
            copia.addItem(nueva);
        }
        calculo.calcular(copia);
        copia.setCreadoPor(usuarioActual());
        numeracion.asignar(copia, empresaId);
        Presupuesto guardado = presupuestos.save(copia);
        log.info("Presupuesto {} duplicado como {} en empresa {}", id, guardado.getId(), empresaId);
        return guardado;
    }

    /**
     * Borra un presupuesto en BORRADOR.
     *
     * @throws AccessDeniedException si no es de la empresa
     * @throws IllegalStateException si no está en BORRADOR
     */
    public void eliminar(Long id) {
        Presupuesto p = propio(id);
        if (p.getEstado() != EstadoPresupuesto.BORRADOR) {
            throw new IllegalStateException("Solo se pueden eliminar presupuestos en borrador.");
        }
        presupuestos.delete(p);
        log.info("Presupuesto {} eliminado", id);
    }

    // ---------------------------------------------------------------- utilidades

    private Presupuesto propio(Long id) {
        Long empresaId = TenantContext.requireTenant();
        if (id == null) throw new AccessDeniedException(NO_EXISTE);
        return presupuestos.findByIdAndEmpresaId(id, empresaId)
                .orElseThrow(() -> new AccessDeniedException(NO_EXISTE));
    }

    private static String conceptoDe(Producto producto) {
        String nombre = producto.getNombre() == null || producto.getNombre().trim().isEmpty()
                ? producto.getCodigo() : producto.getNombre().trim();
        if (nombre == null) nombre = "Producto " + producto.getId();
        return nombre.length() > 500 ? nombre.substring(0, 500) : nombre;
    }

    private static BigDecimal escala(BigDecimal valor, int decimales) {
        return valor == null ? null : valor.setScale(decimales, RoundingMode.HALF_UP);
    }

    private static String limpio(String texto) {
        if (texto == null) return null;
        String t = texto.trim();
        return t.isEmpty() ? null : t;
    }

    private static boolean contiene(String texto, String termino) {
        return texto != null && texto.toLowerCase(Locale.ROOT).contains(termino);
    }

    private static String usuarioActual() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth.getName() == null) return null;
        String nombre = auth.getName();
        return nombre.length() > 100 ? nombre.substring(0, 100) : nombre;
    }
}
