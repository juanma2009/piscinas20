package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.CompraInventarioRepository;
import com.bolsadeideas.springboot.app.models.dao.IProductoDao;
import com.bolsadeideas.springboot.app.models.dao.MovimientoStockRepository;
import com.bolsadeideas.springboot.app.models.dao.OrdenProduccionRepository;
import com.bolsadeideas.springboot.app.models.entity.CompraInventario;
import com.bolsadeideas.springboot.app.models.entity.MovimientoStock;
import com.bolsadeideas.springboot.app.models.entity.OrdenProduccion;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.bolsadeideas.springboot.app.models.entity.GastoTaller;
import com.bolsadeideas.springboot.app.models.dao.GastoTallerRepository;
import com.bolsadeideas.springboot.app.util.TenantContext;
import com.bolsadeideas.springboot.app.models.dto.InformeInventario;
import com.bolsadeideas.springboot.app.models.service.IDashboardService;
import com.bolsadeideas.springboot.app.models.service.InformeInventarioPdfService;
import com.bolsadeideas.springboot.app.models.service.InformeInventarioService;
import com.bolsadeideas.springboot.app.models.service.InventarioJoyeriaService;
import com.bolsadeideas.springboot.app.models.service.PedidoService;
import com.bolsadeideas.springboot.app.models.service.ProveedorService;
import org.springframework.beans.factory.annotation.Autowired;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.annotation.Secured;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.security.Principal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/inventario")
@Secured("ROLE_ADMIN")
public class InventarioController {

    @Autowired
    private CompraInventarioRepository compraRepo;

    @Autowired
    private MovimientoStockRepository movimientoRepo;

    @Autowired
    private IProductoDao productoDao;

    @Autowired
    private ProveedorService proveedorService;

    @Autowired
    private InventarioJoyeriaService joyeriaService;

    @Autowired
    private OrdenProduccionRepository ordenRepo;

    @Autowired
    private PedidoService pedidoService;

    @Autowired
    private IDashboardService dashboardService;

    @Autowired
    private GastoTallerRepository gastoTallerRepo;

    @Autowired
    private InformeInventarioService informeService;

    @Autowired
    private InformeInventarioPdfService informePdfService;

    private final Logger log = LoggerFactory.getLogger(getClass());

    // ─────────────────────────────────────────────
    //  DASHBOARD PRINCIPAL
    // ─────────────────────────────────────────────
    @GetMapping
    public String dashboard(Model model) {
        Long empresaId = empresaActual();
        LocalDateTime ahora = LocalDateTime.now();

        // Períodos
        LocalDateTime inicioDia    = ahora.toLocalDate().atStartOfDay();
        LocalDateTime inicioSemana = ahora.toLocalDate().with(java.time.DayOfWeek.MONDAY).atStartOfDay();
        LocalDateTime inicioMes    = ahora.toLocalDate().withDayOfMonth(1).atStartOfDay();
        LocalDateTime inicioAnio   = ahora.toLocalDate().withDayOfYear(1).atStartOfDay();

        // KPIs — Compras
        model.addAttribute("comprasHoy",   compraRepo.totalGastadoDeEmpresa(empresaId, inicioDia, ahora));
        model.addAttribute("comprasSemana",compraRepo.totalGastadoDeEmpresa(empresaId, inicioSemana, ahora));
        model.addAttribute("comprasMes",   compraRepo.totalGastadoDeEmpresa(empresaId, inicioMes, ahora));
        model.addAttribute("comprasAnio",  compraRepo.totalGastadoDeEmpresa(empresaId, inicioAnio, ahora));

        // KPIs — Consumo/Salidas
        model.addAttribute("consumoHoy",   movimientoRepo.totalSalidasDeEmpresa(empresaId, inicioDia, ahora));
        model.addAttribute("consumoSemana",movimientoRepo.totalSalidasDeEmpresa(empresaId, inicioSemana, ahora));
        model.addAttribute("consumoMes",   movimientoRepo.totalSalidasDeEmpresa(empresaId, inicioMes, ahora));
        model.addAttribute("consumoAnio",  movimientoRepo.totalSalidasDeEmpresa(empresaId, inicioAnio, ahora));

        // Productos con stock bajo (umbral único compartido con api/kpi y el informe, P-130)
        List<Producto> stockBajo = productoDao.findByEmpresaIdAndCantidadLessThan(empresaId, InformeInventarioService.UMBRAL_STOCK_BAJO);
        model.addAttribute("stockBajo", stockBajo);

        // Últimas compras (Top 5)
        model.addAttribute("ultimasCompras", compraRepo.findTop5ByEmpresaIdOrderByFechaCompraDesc(empresaId));

        // Últimos movimientos (Top 5)
        model.addAttribute("ultimosMovimientos", movimientoRepo.findTop5ByEmpresaIdOrderByFechaDesc(empresaId));

        // Top materiales más consumidos este mes
        List<Object[]> topConsumo = movimientoRepo.topProductosDeEmpresa(empresaId, inicioMes, ahora);
        model.addAttribute("topConsumo", topConsumo);

        // Total productos en inventario
        model.addAttribute("totalProductos", productoDao.countByEmpresaId(empresaId));

        // Valor del inventario a precio de compra: mismo cálculo que el total del informe PDF (P-130)
        model.addAttribute("valorInventario", informeService.valorTotal(empresaId));

        // Datos para gráfico semanal de consumo (últimos 7 días)
        List<String> labels7d = new ArrayList<>();
        List<Double> data7d = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate dia = LocalDate.now().minusDays(i);
            labels7d.add(dia.getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, new Locale("es")));
            Double consumo = movimientoRepo.totalSalidasDeEmpresa(empresaId,
                    dia.atStartOfDay(), dia.atTime(LocalTime.MAX));
            data7d.add(consumo != null ? consumo : 0.0);
        }
        model.addAttribute("labels7d", labels7d);
        model.addAttribute("data7d", data7d);

        // Listas para formularios rápidos
        model.addAttribute("productos", productoDao.findByEmpresaId(empresaId));
        model.addAttribute("proveedores", proveedorService.findAll());

        // Lotes activos (con peso_actual_gr > 0) — para sección "Saldo por Lote"
        List<CompraInventario> lotesActivos = compraRepo.findTop50ByEmpresaIdOrderByFechaCompraDesc(empresaId)
                .stream()
                .filter(c -> c.getCodigoLote() != null
                          && c.getPesoActualGr() != null
                          && c.getPesoActualGr() > 0)
                .limit(5)
                .collect(Collectors.toList());
        model.addAttribute("lotesActivos", lotesActivos);

        // Órdenes de producción en proceso
        model.addAttribute("ordenesEnProceso",
                ordenRepo.findByEmpresaIdAndEstadoOrderByFechaInicioDesc(empresaId, OrdenProduccion.EstadoOrden.EN_PROCESO));

        // Pedidos para asignar consumo
        model.addAttribute("pedidos", pedidoService.findAllPedidos());
        model.addAttribute("metalsJson", dashboardService.getExternalMetalsData("EUR", "XAU"));

        model.addAttribute("titulo", "Centro de Inventario");
        return "inventario/dashboard";
    }

    // ─────────────────────────────────────────────
    //  LISTADO DE COMPRAS
    // ─────────────────────────────────────────────
    @GetMapping("/compras")
    public String listarCompras(Model model) {
        model.addAttribute("compras", compraRepo.findTop50ByEmpresaIdOrderByFechaCompraDesc(empresaActual()));
        Long empresaId = TenantContext.getCurrentTenant();
        model.addAttribute("gastos", empresaId == null ? Collections.emptyList() : gastoTallerRepo.findByEmpresaIdOrderByFechaDesc(empresaId));
        model.addAttribute("gasto", new GastoTaller());
        model.addAttribute("proveedores", proveedorService.findAll());
        model.addAttribute("titulo", "Historial de Compras");
        return "inventario/compras";
    }

    @PostMapping("/gastos/guardar")
    public String guardarGasto(@RequestParam String concepto, @RequestParam java.math.BigDecimal importe,
                               @RequestParam(required=false) String referenciaFactura, @RequestParam(required=false) String observaciones,
                               @RequestParam(required=false) Long proveedorId, RedirectAttributes flash) {
        if (importe.signum() < 0 || concepto.trim().isEmpty()) { flash.addFlashAttribute("error", "Indique concepto e importe válido."); return "redirect:/inventario/compras"; }
        GastoTaller gasto=new GastoTaller(); gasto.setConcepto(concepto.trim()); gasto.setImporte(importe); gasto.setReferenciaFactura(referenciaFactura); gasto.setObservaciones(observaciones);
        if (proveedorId != null && proveedorService.findOne(proveedorId) == null) {
            flash.addFlashAttribute("error", "Proveedor no encontrado en esta empresa.");
            return "redirect:/inventario/compras";
        }
        if(proveedorId!=null) gasto.setProveedor(proveedorService.findOne(proveedorId));
        gastoTallerRepo.save(gasto); flash.addFlashAttribute("success", "Gasto de taller registrado."); return "redirect:/inventario/compras";
    }

    // ─────────────────────────────────────────────
    //  NUEVA COMPRA — formulario GET
    // ─────────────────────────────────────────────
    @GetMapping("/compras/nueva")
    public String nuevaCompraForm(Model model) {
        model.addAttribute("compra", new CompraInventario());
        model.addAttribute("productos", productoDao.findByEmpresaId(empresaActual()));
        model.addAttribute("proveedores", proveedorService.findAll());
        model.addAttribute("titulo", "Registrar Compra");
        return "inventario/formCompra";
    }

    // ─────────────────────────────────────────────
    //  GUARDAR COMPRA — POST
    // ─────────────────────────────────────────────
    @PostMapping("/compras/guardar")
    public String guardarCompra(
            @RequestParam Long productoId,
            @RequestParam(required = false) Long proveedorId,
            @RequestParam Double cantidad,
            @RequestParam Double precioUnitario,
            @RequestParam(required = false) String numAlbaran,
            @RequestParam(required = false) String notas,
            // Campos de lote (joyería) — todos opcionales
            @RequestParam(required = false) Double pesoGramos,
            @RequestParam(required = false) String tipoMaterial,
            @RequestParam(required = false) String pureza,
            Principal principal,
            RedirectAttributes flash) {

        Producto producto = productoDao.findByIdAndEmpresaId(productoId, empresaActual()).orElse(null);
        if (producto == null) {
            flash.addFlashAttribute("error", "Producto no encontrado");
            return "redirect:/inventario/compras/nueva";
        }
        if (proveedorId != null && proveedorId > 0 && proveedorService.findOne(proveedorId) == null) {
            flash.addFlashAttribute("error", "Proveedor no encontrado en esta empresa.");
            return "redirect:/inventario/compras/nueva";
        }

        // Determinar tipo y pureza (del producto si no se especifican en el form)
        String tipo   = (tipoMaterial != null && !tipoMaterial.isBlank()) ? tipoMaterial : producto.getTipoMaterial();
        String ley    = (pureza != null && !pureza.isBlank()) ? pureza : producto.getPureza();
        Double pesado = (pesoGramos != null && pesoGramos > 0) ? pesoGramos : cantidad;

        // Guardar compra
        CompraInventario compra = new CompraInventario();
        compra.setProducto(producto);
        if (proveedorId != null && proveedorId > 0) {
            compra.setProveedor(proveedorService.findOne(proveedorId));
        }
        compra.setCantidad(cantidad);
        compra.setPrecioUnitario(precioUnitario);
        compra.setPrecioTotal(cantidad * precioUnitario);
        compra.setFechaCompra(LocalDateTime.now());
        compra.setNumAlbaran(numAlbaran);
        compra.setNotas(notas);
        compra.setUsuarioRegistro(principal != null ? principal.getName() : "Sistema");

        // ── Campos de lote (joyería) ──────────────────────────────────────────
        if (tipo != null && !tipo.isBlank()) {
            compra.setTipoMaterial(tipo);
            compra.setPureza(ley);
            compra.setPesoInicialGr(pesado);
            compra.setPesoActualGr(pesado);  // empieza igual
            // Generar código de lote automáticamente
            String codigoLote = joyeriaService.generarCodigoLote(tipo, ley);
            compra.setCodigoLote(codigoLote);
        }

        compraRepo.save(compra);

        // Actualizar stock del producto
        producto.setCantidad(producto.getCantidad() + cantidad);
        productoDao.save(producto);

        // Registrar movimiento de ENTRADA
        MovimientoStock mov = new MovimientoStock();
        mov.setProducto(producto);
        mov.setTipo(MovimientoStock.TipoMovimiento.ENTRADA);
        mov.setCantidad(cantidad);
        mov.setFecha(LocalDateTime.now());
        mov.setCompraId(compra.getId());
        mov.setMotivo("Compra a proveedor - Albarán: " + (numAlbaran != null ? numAlbaran : "—")
            + (compra.getCodigoLote() != null ? " | Lote: " + compra.getCodigoLote() : ""));
        mov.setStockResultante(producto.getCantidad());
        mov.setUsuarioRegistro(principal != null ? principal.getName() : "Sistema");
        movimientoRepo.save(mov);

        String msg = "Compra registrada. Stock: " + producto.getCantidad() + " unidades.";
        if (compra.getCodigoLote() != null) msg += " Lote: " + compra.getCodigoLote();
        flash.addFlashAttribute("success", msg);
        return "redirect:/inventario/compras";
    }

    // ─────────────────────────────────────────────
    //  REGISTRAR SALIDA / CONSUMO — POST
    // ─────────────────────────────────────────────
    @PostMapping("/salida")
    public String registrarSalida(
            @RequestParam Long productoId,
            @RequestParam Double cantidad,
            @RequestParam(required = false) String referenciaPedido,
            @RequestParam(required = false) String motivo,
            Principal principal,
            RedirectAttributes flash) {

        Producto producto = productoDao.findByIdAndEmpresaId(productoId, empresaActual()).orElse(null);
        if (producto == null) {
            flash.addFlashAttribute("error", "Producto no encontrado");
            return "redirect:/inventario";
        }
        if (producto.getCantidad() < cantidad) {
            flash.addFlashAttribute("error", "Stock insuficiente. Disponible: " + producto.getCantidad());
            return "redirect:/inventario";
        }

        producto.setCantidad(producto.getCantidad() - cantidad);
        productoDao.save(producto);

        MovimientoStock mov = new MovimientoStock();
        mov.setProducto(producto);
        mov.setTipo(MovimientoStock.TipoMovimiento.SALIDA);
        mov.setCantidad(cantidad);
        mov.setFecha(LocalDateTime.now());
        mov.setReferenciaPedido(referenciaPedido);
        mov.setMotivo(motivo != null ? motivo : "Consumo en taller");
        mov.setStockResultante(producto.getCantidad());
        mov.setUsuarioRegistro(principal != null ? principal.getName() : "Sistema");
        movimientoRepo.save(mov);

        flash.addFlashAttribute("success", "Salida registrada. Stock restante: " + producto.getCantidad());
        return "redirect:/inventario";
    }

    // ─────────────────────────────────────────────
    //  API JSON — KPI en tiempo real (polling)
    // ─────────────────────────────────────────────
    @GetMapping("/api/kpi")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> kpiJson() {
        Long empresaId = empresaActual();
        LocalDateTime ahora = LocalDateTime.now();
        LocalDateTime inicioDia    = ahora.toLocalDate().atStartOfDay();
        LocalDateTime inicioSemana = ahora.toLocalDate().with(java.time.DayOfWeek.MONDAY).atStartOfDay();
        LocalDateTime inicioMes    = ahora.toLocalDate().withDayOfMonth(1).atStartOfDay();
        LocalDateTime inicioAnio   = ahora.toLocalDate().withDayOfYear(1).atStartOfDay();

        Map<String, Object> kpi = new LinkedHashMap<>();
        kpi.put("comprasHoy",    compraRepo.totalGastadoDeEmpresa(empresaId, inicioDia, ahora));
        kpi.put("comprasSemana", compraRepo.totalGastadoDeEmpresa(empresaId, inicioSemana, ahora));
        kpi.put("comprasMes",    compraRepo.totalGastadoDeEmpresa(empresaId, inicioMes, ahora));
        kpi.put("comprasAnio",   compraRepo.totalGastadoDeEmpresa(empresaId, inicioAnio, ahora));
        kpi.put("consumoHoy",    movimientoRepo.totalSalidasDeEmpresa(empresaId, inicioDia, ahora));
        kpi.put("consumoSemana", movimientoRepo.totalSalidasDeEmpresa(empresaId, inicioSemana, ahora));
        kpi.put("consumoMes",    movimientoRepo.totalSalidasDeEmpresa(empresaId, inicioMes, ahora));
        kpi.put("consumoAnio",   movimientoRepo.totalSalidasDeEmpresa(empresaId, inicioAnio, ahora));
        kpi.put("stockBajoCount", informeService.stockBajoCount(empresaId));
        kpi.put("valorInventario", informeService.valorTotal(empresaId));
        kpi.put("timestamp", ahora.toString());
        return ResponseEntity.ok(kpi);
    }

    // ─────────────────────────────────────────────
    //  INFORME PDF — inventario valorado y stock bajo (P-130)
    // ─────────────────────────────────────────────
    @GetMapping("/informe/pdf")
    public ResponseEntity<byte[]> informePdf(@RequestParam(defaultValue = "true") boolean valorado,
                                             @RequestParam(defaultValue = "true") boolean stockBajo,
                                             @RequestParam(defaultValue = "false") boolean porGramo,
                                             Principal principal) {
        if (!valorado && !stockBajo) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        // Sin empresa en el contexto, generar lanza AccessDeniedException (403).
        InformeInventario informe = informeService.generar(valorado, stockBajo, porGramo,
                principal != null ? principal.getName() : null);
        byte[] pdf;
        try {
            pdf = informePdfService.generar(informe);
        } catch (IllegalStateException e) {
            log.error("Error al generar el PDF del inventario de la empresa {}", informe.getEmpresaId(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
        String fecha = informe.getFechaHora().toLocalDate().toString();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"inventario-" + fecha + ".pdf\"")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(pdf);
    }

    // ─────────────────────────────────────────────
    //  API JSON — Datos gráfico consumo 7 días
    // ─────────────────────────────────────────────
    @GetMapping("/api/grafico7d")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> grafico7d() {
        Long empresaId = empresaActual();
        List<String> labels = new ArrayList<>();
        List<Double> compras = new ArrayList<>();
        List<Double> consumo = new ArrayList<>();

        for (int i = 6; i >= 0; i--) {
            LocalDate dia = LocalDate.now().minusDays(i);
            labels.add(dia.toString());
            Double c = compraRepo.totalGastadoDeEmpresa(empresaId, dia.atStartOfDay(), dia.atTime(LocalTime.MAX));
            Double s = movimientoRepo.totalSalidasDeEmpresa(empresaId, dia.atStartOfDay(), dia.atTime(LocalTime.MAX));
            compras.add(c != null ? c : 0.0);
            consumo.add(s != null ? s : 0.0);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("labels", labels);
        result.put("compras", compras);
        result.put("consumo", consumo);
        return ResponseEntity.ok(result);
    }

    // ─────────────────────────────────────────────
    //  API JSON — Precios de Metales por Moneda
    // ─────────────────────────────────────────────
    @GetMapping("/api/metals")
    @ResponseBody
    public ResponseEntity<String> metalsJson(@RequestParam(defaultValue = "EUR") String currency,
                                           @RequestParam(defaultValue = "XAU") String symbol) {
        return ResponseEntity.ok(dashboardService.getExternalMetalsData(currency, symbol));
    }

    private Long empresaActual() {
        Long id = TenantContext.getCurrentTenant();
        if (id == null) throw new org.springframework.security.access.AccessDeniedException("Empresa no identificada");
        return id;
    }
}
