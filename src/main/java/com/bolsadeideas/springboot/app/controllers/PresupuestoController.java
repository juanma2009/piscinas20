package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dto.FiltroPresupuesto;
import com.bolsadeideas.springboot.app.models.dto.LineaPresupuestoForm;
import com.bolsadeideas.springboot.app.models.dto.PresupuestoForm;
import com.bolsadeideas.springboot.app.models.dto.PresupuestoGuardado;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.EstadoPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.ItemPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.bolsadeideas.springboot.app.models.service.PresupuestoCalculoService;
import com.bolsadeideas.springboot.app.models.service.PresupuestoPdfService;
import com.bolsadeideas.springboot.app.models.service.PresupuestoService;
import com.bolsadeideas.springboot.app.models.service.PresupuestoValidacionException;
import com.bolsadeideas.springboot.app.util.paginator.PageRender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.beans.PropertyEditorSupport;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Map;

/**
 * Presupuestos (P-117 fase 1). Sin {@code @SessionAttributes}: el id viaja en un campo
 * oculto y el servicio vuelve a cargar el presupuesto filtrando por la empresa actual.
 * Un presupuesto de otra empresa da 404 en el PDF y, en el resto, redirige al listado
 * con el flash {@code error} "El presupuesto no existe".
 */
@Controller
@RequestMapping("/presupuestos")
public class PresupuestoController {

    static final String VISTA_LISTAR = "presupuesto/listar";
    static final String VISTA_FORM = "presupuesto/form";
    static final String VISTA_VER = "presupuesto/ver";
    static final String REDIRECT_LISTAR = "redirect:/presupuestos/listar";
    static final int TAMANO_PAGINA = 10;

    private static final String ERROR = "error";
    private static final String SUCCESS = "success";
    private static final String WARNING = "warning";
    private static final String TITULO = "titulo";
    private static final String PRESUPUESTO = "presupuesto";
    private static final String PEDIDO_SELECCIONADO = "pedidoSeleccionado";
    private static final String PREFIJO_PRESUPUESTO = "Presupuesto ";
    private static final String REDIRECT_VER = "redirect:/presupuestos/ver/";

    private final Logger log = LoggerFactory.getLogger(getClass());

    private final PresupuestoService presupuestoService;
    private final PresupuestoPdfService pdfService;

    public PresupuestoController(PresupuestoService presupuestoService, PresupuestoPdfService pdfService) {
        this.presupuestoService = presupuestoService;
        this.pdfService = pdfService;
    }

    @InitBinder
    public void initBinder(WebDataBinder binder) {
        binder.registerCustomEditor(LocalDate.class, new FechaEditor());
    }

    // ---------------------------------------------------------------- listado

    @GetMapping({"", "/", "/listar"})
    public String listar(@ModelAttribute("filtro") FiltroPresupuesto filtroRecibido,
                         BindingResult filtroErrores,
                         @RequestParam(name = "page", defaultValue = "0") int page,
                         Model model) {
        FiltroPresupuesto filtro = filtroRecibido != null ? filtroRecibido : new FiltroPresupuesto();
        if (filtroErrores.hasErrors()) {
            // Un filtro mal formado (estado o fecha inválidos) se ignora en vez de dar 400.
            model.addAttribute(WARNING, "Se han ignorado filtros no válidos.");
        }
        Page<Presupuesto> presupuestos = Objects.requireNonNull(
                presupuestoService.buscar(filtro, PageRequest.of(Math.max(page, 0), TAMANO_PAGINA)));
        String urlListado = Objects.requireNonNull(filtro.urlListado("/presupuestos/listar"));
        model.addAttribute(TITULO, "Presupuestos");
        model.addAttribute("presupuestos", presupuestos);
        model.addAttribute("page", new PageRender<>(urlListado, presupuestos));
        model.addAttribute("filtro", filtro);
        List<Cliente> clientes = presupuestoService.clientesDeEmpresa();
        model.addAttribute("clientes", clientes);
        model.addAttribute("clientesEmpresa", presupuestoService.idsClientesEmpresa(clientes));
        model.addAttribute("estados", EstadoPresupuesto.values());
        return VISTA_LISTAR;
    }

    // ---------------------------------------------------------------- alta y edición

    @GetMapping("/form")
    public String crear(@RequestParam(name = "clienteId", required = false) Long clienteId, Model model) {
        Presupuesto presupuesto = presupuestoService.nuevo(clienteId);
        prepararFormulario(model, presupuesto, lineasDe(presupuesto), null);
        return VISTA_FORM;
    }

    @GetMapping("/editar/{id}")
    public String editar(@PathVariable Long id, Model model, RedirectAttributes flash) {
        Presupuesto presupuesto = presupuestoService.obtener(id);
        if (presupuesto == null) {
            flash.addFlashAttribute(ERROR, PresupuestoService.NO_EXISTE);
            return REDIRECT_LISTAR;
        }
        if (!presupuesto.getEstado().permiteEdicion()) {
            flash.addFlashAttribute(ERROR, PresupuestoService.NO_EDITABLE);
            return REDIRECT_VER + id;
        }
        prepararFormulario(model, presupuesto, lineasDe(presupuesto), null);
        return VISTA_FORM;
    }

    @PostMapping("/form")
    public String guardar(@ModelAttribute("presupuestoForm") PresupuestoForm form,
                          BindingResult result,
                          @RequestParam(name = "linea_producto[]", required = false) String[] productos,
                          @RequestParam(name = "linea_cantidad[]", required = false) String[] cantidades,
                          @RequestParam(name = "linea_precio[]", required = false) String[] precios,
                          @RequestParam(name = "linea_descuento[]", required = false) String[] descuentos,
                          Model model,
                          RedirectAttributes flash) {
        List<LineaPresupuestoForm> lineas = LineaPresupuestoForm.desdeFormulario(productos, cantidades, precios, descuentos);
        List<String> erroresFormato = erroresDeFormato(result);
        if (!erroresFormato.isEmpty()) {
            return volverAlFormulario(form, lineas, erroresFormato, model, flash);
        }
        try {
            PresupuestoGuardado guardado = presupuestoService.guardar(form, lineas);
            Presupuesto p = guardado.getPresupuesto();
            flash.addFlashAttribute(SUCCESS, PREFIJO_PRESUPUESTO + p.getNumero() + (guardado.isAlta() ? " creado." : " guardado."));
            if (guardado.getAviso() != null) {
                flash.addFlashAttribute(WARNING, guardado.getAviso());
            }
            return REDIRECT_VER + p.getId();
        } catch (PresupuestoValidacionException e) {
            return volverAlFormulario(form, lineas, e.getErrores(), model, flash);
        } catch (IllegalStateException e) {
            flash.addFlashAttribute(ERROR, e.getMessage());
            return REDIRECT_VER + form.getId();
        } catch (AccessDeniedException e) {
            log.warn("Formulario de presupuesto {} con datos de otra empresa o inexistentes", form.getId());
            flash.addFlashAttribute(ERROR, form.getId() == null
                    ? "El cliente, el pedido o algún producto no existe." : PresupuestoService.NO_EXISTE);
            return REDIRECT_LISTAR;
        } catch (RuntimeException e) {
            log.error("Error al guardar el presupuesto {}", form.getId(), e);
            flash.addFlashAttribute(ERROR, "No se pudo guardar el presupuesto. Inténtalo de nuevo.");
            return REDIRECT_LISTAR;
        }
    }

    // ---------------------------------------------------------------- detalle y acciones

    @GetMapping("/ver/{id}")
    public String ver(@PathVariable Long id, Model model, RedirectAttributes flash) {
        Presupuesto presupuesto = presupuestoService.obtener(id);
        if (presupuesto == null) {
            flash.addFlashAttribute(ERROR, PresupuestoService.NO_EXISTE);
            return REDIRECT_LISTAR;
        }
        model.addAttribute(TITULO, PREFIJO_PRESUPUESTO + presupuesto.getNumero());
        model.addAttribute(PRESUPUESTO, presupuesto);
        model.addAttribute("lineas", lineasDe(presupuesto));
        model.addAttribute("estadoVisible", presupuesto.getEstadoVisible());
        model.addAttribute("transiciones", presupuesto.getEstado().destinosPermitidos());
        model.addAttribute("puedeEditar", presupuesto.getEstado().permiteEdicion());
        model.addAttribute("puedeEliminar", presupuesto.getEstado() == EstadoPresupuesto.BORRADOR);
        model.addAttribute("clienteEmpresa", presupuestoService.esEmpresa(presupuesto.getCliente()));
        model.addAttribute("nifCliente", presupuestoService.nifCliente(presupuesto.getCliente()));
        return VISTA_VER;
    }

    @PostMapping("/{id}/estado")
    public String cambiarEstado(@PathVariable Long id, @RequestParam(name = "estado", required = false) String estado,
                                RedirectAttributes flash) {
        EstadoPresupuesto destino = parseEstado(estado);
        try {
            if (destino == null) {
                // Comprueba la propiedad antes de responder para no distinguir ids ajenos.
                if (presupuestoService.obtener(id) == null) throw new AccessDeniedException(PresupuestoService.NO_EXISTE);
                flash.addFlashAttribute(ERROR, "Estado no válido.");
                return REDIRECT_VER + id;
            }
            Presupuesto p = presupuestoService.cambiarEstado(id, destino);
            flash.addFlashAttribute(SUCCESS, PREFIJO_PRESUPUESTO + p.getNumero() + ": " + destino.getEtiqueta().toLowerCase() + ".");
            return REDIRECT_VER + id;
        } catch (AccessDeniedException e) {
            return noExiste(flash);
        } catch (IllegalStateException e) {
            flash.addFlashAttribute(ERROR, e.getMessage());
            return REDIRECT_VER + id;
        } catch (RuntimeException e) {
            log.error("Error al cambiar el estado del presupuesto {} a {}", id, destino, e);
            flash.addFlashAttribute(ERROR, "No se pudo cambiar el estado del presupuesto.");
            return REDIRECT_VER + id;
        }
    }

    @PostMapping("/{id}/duplicar")
    public String duplicar(@PathVariable Long id, RedirectAttributes flash) {
        try {
            Presupuesto copia = presupuestoService.duplicar(id);
            flash.addFlashAttribute(SUCCESS, "Presupuesto duplicado como " + copia.getNumero() + ".");
            return "redirect:/presupuestos/editar/" + copia.getId();
        } catch (AccessDeniedException e) {
            return noExiste(flash);
        } catch (RuntimeException e) {
            log.error("Error al duplicar el presupuesto {}", id, e);
            flash.addFlashAttribute(ERROR, "No se pudo duplicar el presupuesto.");
            return REDIRECT_VER + id;
        }
    }

    @PostMapping("/{id}/eliminar")
    public String eliminar(@PathVariable Long id, RedirectAttributes flash) {
        try {
            presupuestoService.eliminar(id);
            flash.addFlashAttribute(SUCCESS, "Presupuesto eliminado.");
            return REDIRECT_LISTAR;
        } catch (AccessDeniedException e) {
            return noExiste(flash);
        } catch (IllegalStateException e) {
            flash.addFlashAttribute(ERROR, e.getMessage());
            return REDIRECT_VER + id;
        } catch (RuntimeException e) {
            log.error("Error al eliminar el presupuesto {}", id, e);
            flash.addFlashAttribute(ERROR, "No se pudo eliminar el presupuesto.");
            return REDIRECT_VER + id;
        }
    }

    @GetMapping("/pdf/{id}")
    public ResponseEntity<byte[]> pdf(@PathVariable Long id) {
        Presupuesto presupuesto;
        try {
            presupuesto = presupuestoService.obtener(id);
        } catch (AccessDeniedException e) {
            presupuesto = null;
        }
        if (presupuesto == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        byte[] pdf;
        try {
            pdf = pdfService.generar(presupuesto);
        } catch (IllegalStateException e) {
            log.error("Error al generar el PDF del presupuesto {}", id, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"presupuesto-" + presupuesto.getNumero() + ".pdf\"")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(pdf);
    }

    // ---------------------------------------------------------------- AJAX del formulario

    @GetMapping(value = "/cargar-productos/{term}", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public List<Map<String, Object>> cargarProductos(@PathVariable String term) {
        return presupuestoService.buscarProductos(term).stream().map(PresupuestoController::producto).toList();
    }

    @GetMapping(value = "/pedidos-cliente/{clienteId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public List<Map<String, Object>> pedidosCliente(@PathVariable Long clienteId) {
        return presupuestoService.pedidosDeCliente(clienteId).stream().map(PresupuestoController::pedido).toList();
    }

    // ---------------------------------------------------------------- utilidades

    private String volverAlFormulario(PresupuestoForm form, List<LineaPresupuestoForm> lineas, List<String> errores,
                                      Model model, RedirectAttributes flash) {
        Presupuesto mostrar;
        if (form.getId() != null) {
            // Se muestra lo que tecleó el usuario sobre el presupuesto guardado (número, estado...).
            mostrar = presupuestoService.obtener(form.getId());
            if (mostrar == null) {
                return noExiste(flash);
            }
        } else {
            mostrar = presupuestoService.nuevo(form.getClienteId());
        }
        copiarCabecera(form, mostrar);
        Long clienteId = form.getClienteId();
        if (clienteId == null) {
            mostrar.setCliente(null);
        } else if (mostrar.getCliente() == null || !clienteId.equals(mostrar.getCliente().getId())) {
            mostrar.setCliente(presupuestoService.nuevo(clienteId).getCliente());
        }
        model.addAttribute(PEDIDO_SELECCIONADO, form.getPedidoId());
        // Concepto e importe de cada línea para repintar (del snapshot o del producto de la empresa).
        presupuestoService.completarLineas(form.getId(), lineas);
        prepararFormulario(model, mostrar, lineas, errores);
        return VISTA_FORM;
    }

    /** Solo para pintar: el presupuesto mostrado no se guarda. */
    private static void copiarCabecera(PresupuestoForm form, Presupuesto mostrar) {
        mostrar.setFechaEmision(form.getFechaEmision());
        mostrar.setFechaValidez(form.getFechaValidez());
        mostrar.setIvaPorcentaje(form.getIvaPorcentaje());
        mostrar.setRetencionIrpf(form.getRetencionIrpf());
        mostrar.setConcepto(form.getConcepto());
        mostrar.setObservaciones(form.getObservaciones());
        mostrar.setCondiciones(form.getCondiciones());
    }

    private void prepararFormulario(Model model, Presupuesto presupuesto, List<LineaPresupuestoForm> lineas, List<String> errores) {
        boolean edicion = presupuesto.getId() != null;
        model.addAttribute(TITULO, edicion ? "Editar presupuesto " + presupuesto.getNumero() : "Nuevo presupuesto");
        model.addAttribute(PRESUPUESTO, presupuesto);
        model.addAttribute("lineas", lineas);
        model.addAttribute("edicion", edicion);
        List<Cliente> clientes = presupuestoService.clientesDeEmpresa();
        model.addAttribute("clientes", clientes);
        model.addAttribute("clientesEmpresa", presupuestoService.idsClientesEmpresa(clientes));
        Cliente cliente = presupuesto.getCliente();
        model.addAttribute("pedidos", cliente == null ? new ArrayList<>()
                : presupuestoService.pedidosDeCliente(cliente.getId()).stream().map(PresupuestoController::pedido).toList());
        if (!model.containsAttribute(PEDIDO_SELECCIONADO)) {
            model.addAttribute(PEDIDO_SELECCIONADO, presupuesto.getPedido() == null ? null : presupuesto.getPedido().getNpedido());
        }
        model.addAttribute("clienteEmpresa", presupuestoService.esEmpresa(cliente));
        model.addAttribute("tiposIva", PresupuestoCalculoService.TIPOS_IVA);
        model.addAttribute("avisoEnviado", presupuesto.getEstado() == EstadoPresupuesto.ENVIADO);
        model.addAttribute("errores", errores == null ? new ArrayList<String>() : errores);
    }

    /** Líneas del presupuesto en el formato del formulario (sin tocar relaciones perezosas). */
    static List<LineaPresupuestoForm> lineasDe(Presupuesto presupuesto) {
        List<LineaPresupuestoForm> lineas = new ArrayList<>();
        for (ItemPresupuesto item : presupuesto.getItems()) {
            LineaPresupuestoForm l = new LineaPresupuestoForm(
                    item.getProducto() == null ? null : item.getProducto().getId(),
                    item.getCantidad(), item.getPrecioUnitario(), item.getDescuento());
            l.setConcepto(item.getConcepto());
            l.setImporte(item.getImporte());
            lineas.add(l);
        }
        return lineas;
    }

    private static List<String> erroresDeFormato(BindingResult result) {
        List<String> errores = new ArrayList<>();
        for (FieldError error : result.getFieldErrors()) {
            errores.add(etiquetaCampo(error.getField()) + ": valor no válido.");
        }
        return errores;
    }

    private static String etiquetaCampo(String campo) {
        switch (campo) {
            case "fechaEmision": return "Fecha de emisión";
            case "fechaValidez": return "Válido hasta";
            case "ivaPorcentaje": return "IVA";
            case "retencionIrpf": return "Retención IRPF";
            default: return campo;
        }
    }

    private static EstadoPresupuesto parseEstado(String estado) {
        if (estado == null) return null;
        return Arrays.stream(EstadoPresupuesto.values())
                .filter(e -> e.name().equalsIgnoreCase(estado.trim()))
                .findFirst().orElse(null);
    }

    private static String noExiste(RedirectAttributes flash) {
        flash.addFlashAttribute(ERROR, PresupuestoService.NO_EXISTE);
        return REDIRECT_LISTAR;
    }

    private static Map<String, Object> producto(Producto producto) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("id", producto.getId());
        datos.put("nombre", producto.getNombre());
        datos.put("codigo", producto.getCodigo());
        datos.put("precio", producto.getPrecio());
        datos.put("descuento", producto.getDescuento());
        return datos;
    }

    private static Map<String, Object> pedido(Pedido pedido) {
        Map<String, Object> datos = new LinkedHashMap<>();
        datos.put("npedido", pedido.getNpedido());
        datos.put("numero", pedido.getNumeroEmpresa() != null ? pedido.getNumeroEmpresa() : pedido.getNpedido());
        datos.put("fecha", pedido.getDfecha() == null ? null
                : new java.text.SimpleDateFormat("dd/MM/yyyy").format(pedido.getDfecha()));
        datos.put("estado", pedido.getEstado());
        datos.put("tipoPedido", pedido.getTipoPedido());
        datos.put("pieza", pedido.getPieza());
        return datos;
    }

    /** Acepta {@code yyyy-MM-dd} (input date) y {@code dd/MM/yyyy} (datepicker). Vacío = null. */
    static final class FechaEditor extends PropertyEditorSupport {
        private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

        @Override
        public void setAsText(String texto) {
            if (texto == null || texto.trim().isEmpty()) {
                setValue(null);
                return;
            }
            String t = texto.trim();
            try {
                setValue(t.contains("/") ? LocalDate.parse(t, DMY) : LocalDate.parse(t));
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("Fecha no válida: " + t, e);
            }
        }

        @Override
        public String getAsText() {
            Object v = getValue();
            return v == null ? "" : v.toString();
        }
    }
}
