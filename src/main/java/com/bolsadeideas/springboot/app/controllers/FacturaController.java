package com.bolsadeideas.springboot.app.controllers;

import java.io.IOException;
import java.net.MalformedURLException;
import java.util.Arrays;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.time.LocalDate;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;

import com.bolsadeideas.springboot.app.models.dto.mapper.FacturaMapper;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.entity.*;
import com.bolsadeideas.springboot.app.models.service.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.SessionAttributes;
import org.springframework.web.bind.support.SessionStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.bolsadeideas.springboot.app.util.paginator.PageRender;

import static javax.xml.bind.DatatypeConverter.parseString;


@Controller
@RequestMapping("/facturas")
@SessionAttributes("factura")
public class FacturaController {

    @Autowired
    private ProveedorServiceImpl proveedorService;
    @Autowired
    private ProductoServiceImpl materialService;
    @Autowired
    private ServiceMetodo metodoService;
    @Autowired
    private IClienteService clienteService;
    @Autowired
    private IUploadFileService uploadFileService;
    private final Logger log = LoggerFactory.getLogger(getClass());
    @Autowired
    private ProveedorServiceImpl proveedores;

    @Autowired
    private PedidoService pedidoService;

    @Autowired
    private FacturaMapper facturaMapper;

    @Autowired
    private NotificacionService notificacionService;

    @Autowired
    private GestorService gestorService;

    @Autowired
    private FacturaPdfService facturaPdfService;

    @Autowired
    private FacturaFiscalService facturaFiscalService;

    @Autowired
    private NumeracionFacturaService numeracionFacturaService;

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired
    private HttpServletRequest request;

    private String fechadefactura;
    private Double total;
    private Double anticipo;

    private Date date = new Date();

    /** P-133 (F7): 10 facturas por página, la más reciente (id mayor) primero. */
    static final int TAMANO_PAGINA = 10;
    static final Sort ORDEN_RECIENTES = Sort.by(Sort.Direction.DESC, "id");


    @GetMapping(value = "/uploads/{filename:.+}")
    public ResponseEntity<Resource> verFoto(@PathVariable String filename) {

        Resource recurso = null;

        try {
            recurso = uploadFileService.load(filename);
            return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + recurso.getFilename() + "\"").body(recurso);
        } catch (MalformedURLException e) {
            log.error("No se pudo cargar el fichero subido '{}'", filename, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }


    @RequestMapping(value = "/listarFacturasSinContabilizar", method = RequestMethod.GET)
    public String listar(@RequestParam(name = "page", defaultValue = "0") int page, Model model) {

        Pageable pageRequest = PageRequest.of(page, TAMANO_PAGINA, ORDEN_RECIENTES);

        Page<Factura> facturas = clienteService.findByvenviadoagestor(pageRequest);

        List<String> tipos = Arrays.asList("REDISEÑO", "DISEÑO NUEVO", "ARREGLO");

        //cargramos los clientes para el filtro y tipo de pedido
        model.addAttribute("clientes", clienteService.findAll());
        model.addAttribute("tipos", tipos);

        PageRender<Factura> pageRender = new PageRender<Factura>("/facturas/listarFacturasSinContabilizar", facturas);
        model.addAttribute("titulo", "Listado de Facturas Sin Contabilizar");
        model.addAttribute("facturas", facturas);
        model.addAttribute("page", pageRender);
        return "factura/listarFactura";
    }

    @RequestMapping(value = "/listarFacturasContabilizadas", method = RequestMethod.GET)
    public String listarB(@RequestParam(name = "page", defaultValue = "0") int page, Model model) {

        Pageable pageRequest = PageRequest.of(page, TAMANO_PAGINA, ORDEN_RECIENTES);

        Page<Factura> facturas = clienteService.findByvenviadoagestorS(pageRequest);

        PageRender<Factura> pageRender = new PageRender<Factura>("/facturas/listarFacturasContabilizadas", facturas);
        model.addAttribute("titulo", "Listado de Facturas Contabilizadas");
        model.addAttribute("facturas", facturas);
        model.addAttribute("date", date);
        model.addAttribute("page", pageRender);
        return "factura/listarFacturaCon";
    }


    @GetMapping("/pdf/{id}")
    public ResponseEntity<byte[]> imprimirPdf(@PathVariable Long id) {
        Factura factura = clienteService.findFacturaById(id);
        Long empresaId = com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant();
        if (empresaId == null || factura == null || factura.getEmpresa() == null
                || !empresaId.equals(factura.getEmpresa().getId())) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"factura-" + id + ".pdf\"")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(factura.getPdfEmitido() == null ? facturaPdfService.generar(factura) : factura.getPdfEmitido());
    }

    @GetMapping("/ver/{id}")
    public String ver(@PathVariable(value = "id") Long id, Model model, RedirectAttributes flash) {
        Factura factura = clienteService.findFacturaById(id);

        if (factura == null) {
            flash.addFlashAttribute("error", "La factura no existe o fue eliminada.");
            return "redirect:/facturas/listarFacturasSinContabilizar";
        }
        Long tenantId = com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant();
        if (tenantId == null || factura.getEmpresa() == null || !tenantId.equals(factura.getEmpresa().getId())) {
            return "redirect:/facturas/listarFacturasSinContabilizar";
        }
        String urlActual = request.getRequestURI();
        String uriAnterior = "/ver/"+id;
        log.info("urlActual: " + urlActual);
        //fechadefactura = factura.getDfechaFactura().substring(2,4);
        //anticipo =factura.getNanticipo();
        total = factura.getBaseImponible();

        model.addAttribute("uriAnterior", urlActual); // Pasamos la URI del controlador anterior al modelo

        model.addAttribute("factura", factura);
        model.addAttribute("clienteEmpresa", facturaFiscalService.esEmpresa(factura.getCliente()));
        model.addAttribute("modoVista", true);
        model.addAttribute("empresaEmisora", factura.getEmpresa());
        model.addAttribute("totalConImpuestos", factura.getTotalAPagar());
        Long empresaGestorId = com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant();
        model.addAttribute("gestorConfirmacion", empresaGestorId == null ? null : gestorService.gestorDe(empresaGestorId));
        model.addAttribute("titulo", "FACTURA : ".concat(factura.getId().toString()));
        model.addAttribute("fechadefactura", fechadefactura);
        model.addAttribute("anticipo", anticipo);
        model.addAttribute("total", total);
        return "factura/form";
    }

    @GetMapping("/form/{clienteId}")
    public String crear(@PathVariable(value = "clienteId") Long clienteId, Map<String, Object> model, RedirectAttributes flash) {


        Pedido pedido = pedidoService.findOne(clienteId);
        if (pedido == null || Boolean.TRUE.equals(pedido.getFacturado())) {
            flash.addFlashAttribute("error", "El pedido no existe o ya tiene una factura.");
            return "redirect:/pedidos/listarPedidos";
        }

        Factura factura = new Factura();
        factura.setNpedido(pedido.getNpedido());
        factura.setNumeroPedidoEmitido(pedido.getNumeroEmpresa());
        factura.setCliente(pedido.getCliente());
        factura.setDfechaAlbaran(String.valueOf(pedido.getDfecha()));
        factura.setTipoPedido(pedido.getTipoPedido());
        factura.setNifCliente(facturaFiscalService.nifRegistrado(pedido.getCliente()));
        factura.setDomicilioCliente(pedido.getCliente() == null ? null : pedido.getCliente().getDireccion());
        if (!facturaFiscalService.esEmpresa(pedido.getCliente())) {
            factura.setTipoFactura("COMPLETA");
            factura.setClaseOperacion("GENERAL");
            factura.setDfechaFactura(LocalDate.now().toString());
        }


        model.put("factura", factura);
        model.put("titulo", "Crear Factura de Ventas");
        model.put("clienteEmpresa", facturaFiscalService.esEmpresa(pedido.getCliente()));
        Long empresaId = com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant();
        model.put("empresaEmisora", empresaId == null ? null : empresaRepository.findById(empresaId).orElse(null));

        return "factura/form";
    }

    @ModelAttribute("metodos")
    public List<String> metodos() {
        return Arrays.asList("Transferencia", "Tarjeta", "Efectivo", "Otro");

    }

    @GetMapping(value = "/cargar-productos", produces = {"application/json"})
    public @ResponseBody List<Map<String, Object>> cargarProductos() {
        return clienteService.findAllProducto().stream()
                .map(this::productoCatalogo)
                .collect(Collectors.toList());
    }


    @GetMapping(value = "/cargar-productos/{term}", produces = {"application/json"})
    public @ResponseBody List<Map<String, Object>> cargarProductos(@PathVariable String term) {
        return clienteService.findByNombre(term).stream()
                .map(this::productoCatalogo)
                .collect(Collectors.toList());
    }

    private Map<String, Object> productoCatalogo(Producto producto) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("id", producto.getId());
        datos.put("nombre", producto.getNombre());
        datos.put("codigo", producto.getCodigo());
        datos.put("precio", producto.getPrecio());
        datos.put("cantidad", producto.getCantidad());
        datos.put("descuento", producto.getDescuento());
        return datos;
    }

    @PostMapping("/form")
    @Transactional
    public String guardar(@Valid Factura factura,
                          BindingResult result, Model model,
                          @RequestParam(name = "item_id[]", required = false) Long[] itemId,
                          @RequestParam(name = "cantidad[]", required = false) Integer[] cantidad,
                          @RequestParam(value = "npedido") Long npedido,
                          RedirectAttributes flash,
                          SessionStatus status) {

        if (factura.getId() != null || factura.getNfactura() != null || factura.getSerieFactura() != null) {
            flash.addFlashAttribute("error", "Una factura emitida no se puede modificar desde este formulario.");
            return "redirect:/facturas/listarFacturasSinContabilizar";
        }

        log.info("Número de pedido recibido: " + npedido);

        // Obtener el numero de pedido por npedido
        Pedido pedido = pedidoService.findOne(npedido);
        if (pedido == null) {
            flash.addFlashAttribute("error", "El pedido asociado no fue encontrado.");
            return "redirect:/facturas/listarFacturasSinContabilizar";
        }

        factura.setCliente(pedido.getCliente());
        factura.setNpedido(pedido.getNpedido());
        factura.setNumeroPedidoEmitido(pedido.getNumeroEmpresa());
        model.addAttribute("clienteEmpresa", facturaFiscalService.esEmpresa(pedido.getCliente()));
        Long empresaId = com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant();
        Empresa emisor = empresaId == null ? null : empresaRepository.findById(empresaId).orElse(null);
        model.addAttribute("empresaEmisora", emisor);

        if (result.hasErrors()) {
            model.addAttribute("titulo", "Crear Factura");
            return "factura/form";
        }

        if (itemId == null || itemId.length == 0) {
            model.addAttribute("titulo", "Factura de Venta");
            model.addAttribute("error", "Error: La factura NO puede no tener líneas!");
            return "factura/form";
        }

        if (Boolean.TRUE.equals(pedido.getFacturado())) {
            model.addAttribute("error", "Este pedido ya tiene una factura.");
            return "factura/form";
        }

        if (cantidad == null || cantidad.length != itemId.length || Arrays.stream(cantidad).anyMatch(c -> c == null || c < 1)) {
            model.addAttribute("titulo", "Factura de Venta");
            model.addAttribute("error", "Indica una cantidad válida para cada material.");
            return "factura/form";
        }

        factura.getItems().clear();
        for (int i = 0; i < itemId.length; i++) {
            Producto producto = clienteService.findProductoById(itemId[i]);
            if (producto == null) {
                model.addAttribute("error", "Uno de los productos seleccionados ya no está disponible.");
                return "factura/form";
            }

            ItemFactura linea = new ItemFactura();
            linea.setCantidad(cantidad[i]);
            linea.setProducto(producto);
            linea.setNombreEmitido(producto.getNombre());
            linea.setCodigoEmitido(producto.getCodigo());
            linea.setPrecioEmitido(producto.getPrecio());
            linea.setDescuentoEmitido((double) producto.getDescuento());
            factura.addItemFactura(linea);

            log.info("ID: " + itemId[i].toString() + ", cantidad: " + cantidad[i].toString());
        }

        List<String> erroresFiscales = facturaFiscalService.pendientes(factura, emisor);
        if (!erroresFiscales.isEmpty()) {
            model.addAttribute("titulo", "Crear Factura");
            model.addAttribute("erroresFiscales", erroresFiscales);
            return "factura/form";
        }
        facturaFiscalService.calcularImpuestos(factura);
        factura.setNombreClienteEmitido(facturaFiscalService.esEmpresa(pedido.getCliente())
                ? pedido.getCliente().getNombre()
                : pedido.getCliente().getNombre() + " " + pedido.getCliente().getApellido());
        factura.setNombreEmisorEmitido(emisor.getNombreFiscal() == null ? emisor.getNombre() : emisor.getNombreFiscal());
        factura.setNifEmisorEmitido(emisor.getCif());
        factura.setDomicilioEmisorEmitido(emisor.getDireccion());
        boolean clienteEmpresa = facturaFiscalService.esEmpresa(pedido.getCliente());
        factura.setEmpresa(emisor);
        numeracionFacturaService.asignar(factura, empresaId);
        factura.setPdfEmitido(facturaPdfService.generar(factura));

        // Iteramos sobre los ítems para restar la cantidad de material
        IntStream.range(0, itemId.length)
                .forEach(i -> {
                    Producto producto = clienteService.findProductoById(itemId[i]);
                    if (producto != null) {
                        producto.setCantidad(producto.getCantidad() - cantidad[i]);
                        materialService.save(producto);
                    }
                });

        factura.setEnviadoagestor("NO");
        clienteService.saveFactura(factura);
        pedido.setFacturado(true);
        pedidoService.save(pedido);
        notificacionService.verificarStock();
        status.setComplete();
        flash.addFlashAttribute("success", "Factura creada con éxito!");
        if (!clienteEmpresa) {
            String avisoPlazo = facturaFiscalService.advertenciaPlazoParticular(factura);
            if (avisoPlazo != null) flash.addFlashAttribute("warning", avisoPlazo);
        }

        return "redirect:/facturas/ver/" + factura.getId();
    }



    @GetMapping("/eliminar/{id}")
    public String eliminar(@PathVariable(value = "id") Long id, RedirectAttributes flash) {

        Factura factura = clienteService.findFacturaById(id);

        if (factura != null) {
            if (factura.getSerieFactura() != null || factura.getNfactura() != null) {
                flash.addFlashAttribute("error", "Una factura emitida no se puede eliminar: su número debe conservarse en la serie.");
                return "redirect:/facturas/ver/" + id;
            }
            clienteService.deleteFactura(id);
            flash.addFlashAttribute("success", "Factura eliminada con éxito!");
            return "redirect:/ver/" + factura.getCliente().getId();
        }
        flash.addFlashAttribute("error", "La factura no existe en la base de datos, no se pudo eliminar!");

        return "redirect:/listar";
    }


    //filtro de busqueda de facturas
    @PostMapping("/buscar")
    public String buscar(@RequestParam(name = "page", defaultValue = "0") int page,
                         //@RequestParam(name= "proveedor") String proveedor,
                         @RequestParam(name = "cliente") String cliente, @RequestParam(name = "tipo") String tipo,
                         //	@RequestParam(name = "lugar")String lugar,
                         // @RequestParam(name = "desde")String desde,
                         //@RequestParam(name = "hasta")String hasta,
                         Model model) {

        //paginacion de las busquedas totales
        Pageable pageRequest = PageRequest.of(page, TAMANO_PAGINA, ORDEN_RECIENTES);
        Page<Factura> factura = clienteService.findByClienteAndProveedorAndTipo(cliente, tipo, pageRequest);
        log.debug("Busqueda de facturas: cliente='{}', tipo='{}', encontradas={}", cliente, tipo, factura.getNumberOfElements());
        // P-133 (F8): /listarFactura no existe; la paginación vuelve al listado de sin contabilizar.
        PageRender<Factura> pageRender = new PageRender<Factura>("/facturas/listarFacturasSinContabilizar", factura);

        List<String> tipos = Arrays.asList("REDISEÑO", "DISEÑO NUEVO", "ARREGLO");

        //cargramos los clientes para el filtro y tipo de pedido
        model.addAttribute("clientes", clienteService.findAll());
        model.addAttribute("tipos", tipos);

        //captura la candidad buscada en el filtro
        model.addAttribute("cantidad", factura.getNumberOfElements());

        model.addAttribute("titulo", "Lista de Facturas Encontradas Sin Contabilizar");
        model.addAttribute("textoR", "Resultados Encontrados: ");
        model.addAttribute("facturas", factura);
        model.addAttribute("page", pageRender);
        model.addAttribute("countMaterial", materialService.count());
        model.addAttribute("countProveedor", proveedorService.count());

        return "factura/listarFactura";
    }

    //filtro de busqueda de facturas
    @PostMapping("/buscarCon")
    public String buscarCon(@RequestParam(name = "page", defaultValue = "0") int page, @RequestParam(name = "proveedor") String proveedor, @RequestParam(name = "cliente") String cliente, @RequestParam(name = "lugar") String lugar,

                            @RequestParam(name = "desde") String desde,

                            @RequestParam(name = "hasta") String hasta,

                            Model model) {


        Pageable pageRequest = PageRequest.of(page, 10);
        Page<Factura> factura = clienteService.findByClienteAndProveedorAndLugarAndEmviadoS(desde, hasta, cliente, pageRequest);


        log.info("NOMBRE DEL Cliente " + cliente.toString());
        log.info("NOMBRE DEL PROVEEDOR " + proveedor.toString());
        log.info("NOMBRE DEL Lugar " + lugar.toString());/*
         * log.info("NOMBRE DEL fecha "+desde.toString());
         * log.info("NOMBRE DEL fecha "+hasta.toString());
         */

        PageRender<Factura> pageRender = new PageRender<Factura>("/listarFacturaCon", factura);

        //captura la candidad buscada en el filtro
        model.addAttribute("cantidad", clienteService.findByClienteAndProveedorAndLugarAndEmviadoS(desde, hasta, cliente, pageRequest).getNumberOfElements());
        log.info("cantidad encontrada S " + clienteService.findByClienteAndProveedorAndLugarAndEmviadoS(desde, hasta, cliente, pageRequest).getNumberOfElements());

        model.addAttribute("titulo", "Lista de Facturas Encontradas Contabilizadas");
        //model.addAttribute("textoR", "Resultados Encontrados: ");
        model.addAttribute("facturas", factura);
        model.addAttribute("page", pageRender);
        //model.addAttribute("countMaterial", materialService.count());
        //model.addAttribute("countProveedor", proveedorService.count());

        return "factura/listarFacturaCon";
    }

    @PostMapping("/contabilizar/{id}")
    public String crearConta(@PathVariable(value = "id") Long id,
                            @RequestParam(defaultValue = "false") boolean volverAFactura,
                            @RequestParam(required = false) Long gestorIdConfirmado,
                            @RequestParam(required = false) String nombreGestorConfirmado,
                            @RequestParam(required = false) String correoGestorConfirmado,
                            RedirectAttributes flash) {
        Long empresaId = com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant();
        if (volverAFactura && (empresaId == null || !gestorService.coincideDestinatario(empresaId, gestorIdConfirmado, nombreGestorConfirmado, correoGestorConfirmado))) {
            flash.addFlashAttribute("error", "Los datos del gestor han cambiado. Revisa el nombre y correo antes de enviar.");
            return "redirect:/facturas/ver/" + id;
        }
        String destino = enviarSeleccionadas(List.of(id), flash);
        return volverAFactura ? "redirect:/facturas/ver/" + id : destino;
    }

    @PostMapping("/enviar-gestor")
    public String enviarSeleccionadas(@RequestParam(name = "facturaIds", required = false) List<Long> facturaIds,
                                      RedirectAttributes flash) {
        if (facturaIds == null || facturaIds.isEmpty()) {
            flash.addFlashAttribute("error", "Seleccione al menos una factura.");
            return "redirect:/facturas/listarFacturasSinContabilizar";
        }

        Long empresaId = com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant();
        if (empresaId == null) {
            flash.addFlashAttribute("error", "No hay una empresa activa.");
            return "redirect:/facturas/listarFacturasSinContabilizar";
        }
        try {
            gestorService.enviarFacturas(empresaId, facturaIds);
            flash.addFlashAttribute("success", "Facturas enviadas al gestor y contabilizadas.");
        } catch (IllegalStateException e) {
            log.warn("Envío al gestor rechazado (empresa {}, facturas {}): {}", empresaId, facturaIds, e.getMessage());
            flash.addFlashAttribute("error", mensajeError(e, ERROR_ENVIO_GESTOR));
        } catch (Exception e) {
            log.error("Error enviando facturas {} al gestor (empresa {})", facturaIds, empresaId, e);
            flash.addFlashAttribute("error", mensajeError(e, ERROR_ENVIO_GESTOR));
        }
        return "redirect:/facturas/listarFacturasSinContabilizar";
    }

    @PostMapping("/reenviar-gestor/{id}")
    public String reenviarGestor(@PathVariable Long id,
                                @RequestParam(defaultValue = "false") boolean volverAFactura,
                                @RequestParam(required = false) Long gestorIdConfirmado,
                                @RequestParam(required = false) String nombreGestorConfirmado,
                                @RequestParam(required = false) String correoGestorConfirmado,
                                RedirectAttributes flash) {
        String destino = volverAFactura ? "redirect:/facturas/ver/" + id : "redirect:/facturas/listarFacturasContabilizadas";
        Long empresaId = com.bolsadeideas.springboot.app.util.TenantContext.getCurrentTenant();
        if (empresaId == null) {
            flash.addFlashAttribute("error", "No hay una empresa activa.");
            return destino;
        }
        if (volverAFactura && !gestorService.coincideDestinatario(empresaId, gestorIdConfirmado, nombreGestorConfirmado, correoGestorConfirmado)) {
            flash.addFlashAttribute("error", "Los datos del gestor han cambiado. Revisa el nombre y correo antes de reenviar.");
            return destino;
        }
        try {
            gestorService.reenviarFactura(empresaId, id);
            flash.addFlashAttribute("success", "Factura reenviada al gestor.");
        } catch (IllegalStateException e) {
            log.warn("Reenvío al gestor rechazado (empresa {}, factura {}): {}", empresaId, id, e.getMessage());
            flash.addFlashAttribute("error", mensajeError(e, ERROR_REENVIO_GESTOR));
        } catch (Exception e) {
            log.error("Error reenviando la factura {} al gestor (empresa {})", id, empresaId, e);
            flash.addFlashAttribute("error", mensajeError(e, ERROR_REENVIO_GESTOR));
        }
        return destino;
    }

    private static final String ERROR_ENVIO_GESTOR =
            "No se pudieron enviar las facturas al gestor. Inténtalo de nuevo o contacta con soporte.";
    private static final String ERROR_REENVIO_GESTOR =
            "No se pudo reenviar la factura al gestor. Inténtalo de nuevo o contacta con soporte.";

    /** Mensaje para el usuario: el de la excepción si lo tiene, o el texto por defecto. */
    private static String mensajeError(Exception e, String porDefecto) {
        String mensaje = e.getMessage();
        return (mensaje == null || mensaje.isBlank()) ? porDefecto : mensaje;
    }
}
