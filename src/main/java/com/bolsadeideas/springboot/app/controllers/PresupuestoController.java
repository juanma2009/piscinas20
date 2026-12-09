package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dto.FiltroPresupuesto;
import com.bolsadeideas.springboot.app.models.dto.LineaPresupuestoForm;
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
import java.util.Map;
import java.util.stream.Collectors;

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

    /** Campos de {@link Presupuesto} que se aceptan del formulario (el resto los pone el servicio). */
    private static final String[] CAMPOS_FORM = {"id", "fechaEmision", "fechaValidez", "ivaPorcentaje",
            "retencionIrpf", "concepto", "observaciones", "condiciones"};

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

    @InitBinder("presupuesto")
    public void initBinderPresupuesto(WebDataBinder binder) {
        binder.setAllowedFields(CAMPOS_FORM);
    }

    // ---------------------------------------------------------------- listado

    @GetMapping({"", "/", "/listar"})
    public String listar(@ModelAttribute("filtro") FiltroPresupuesto filtro,
                         BindingResult filtroErrores,
                         @RequestParam(name = "page", defaultValue = "0") int page,
                         Model model) {
        if (filtroErrores.hasErrors()) {
            // Un filtro mal formado (estado o fecha inválidos) se ignora en vez de dar 400.
            model.addAttribute("warning", "Se han ignorado filtros no válidos.");
        }
        Page<Presupuesto> presupuestos = presupuestoService.buscar(filtro, PageRequest.of(Math.max(page, 0), TAMANO_PAGINA));
        model.addAttribute("titulo", "Presupuestos");
        model.addAttribute("presupuestos", presupuestos);
        model.addAttribute("page", new PageRender<>(filtro.urlListado("/presupuestos/listar"), presupuestos));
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
            flash.addFlashAttribute("error", PresupuestoService.NO_EXISTE);
            return REDIRECT_LISTAR;
        }
        if (!presupuesto.getEstado().permiteEdicion()) {
            flash.addFlashAttribute("error", PresupuestoService.NO_EDITABLE);
            return "redirect:/presupuestos/ver/" + id;
        }
        prepararFormulario(model, presupuesto, lineasDe(presupuesto), null);
        return VISTA_FORM;
    }

    @PostMapping("/form")
    public String guardar(@ModelAttribute("presupuesto") Presupuesto presupuesto,
                          BindingResult result,
                          @RequestParam(name = "clienteId", required = false) Long clienteId,
                          @RequestParam(name = "pedidoId", required = false) Long pedidoId,
                          @RequestParam(name = "linea_producto[]", required = false) String[] productos,
                          @RequestParam(name = "linea_cantidad[]", required = false) String[] cantidades,
                          @RequestParam(name = "linea_precio[]", required = false) String[] precios,
                          @RequestParam(name = "linea_descuento[]", required = false) String[] descuentos,
                          Model model,
                          RedirectAttributes flash) {
        List<LineaPresupuestoForm> lineas = LineaPresupuestoForm.desdeFormulario(productos, cantidades, precios, descuentos);
        if (clienteId != null) {
            Cliente cliente = new Cliente();
            cliente.setId(clienteId);
            presupuesto.setCliente(cliente);
        }
        if (pedidoId != null) {
            Pedido pedido = new Pedido();
            pedido.setNpedido(pedidoId);
            presupuesto.setPedido(pedido);
        }

        List<String> erroresFormato = erroresDeFormato(result);
        if (!erroresFormato.isEmpty()) {
            return volverAlFormulario(presupuesto, lineas, erroresFormato, model, flash);
        }
        try {
            PresupuestoGuardado guardado = presupuestoService.guardar(presupuesto, lineas);
            Presupuesto p = guardado.getPresupuesto();
            flash.addFlashAttribute("success", guardado.isAlta()
                    ? "Presupuesto " + p.getNumero() + " creado."
                    : "Presupuesto " + p.getNumero() + " guardado.");
            if (guardado.getAviso() != null) {
                flash.addFlashAttribute("warning", guardado.getAviso());
            }
            return "redirect:/presupuestos/ver/" + p.getId();
        } catch (PresupuestoValidacionException e) {
            return volverAlFormulario(presupuesto, lineas, e.getErrores(), model, flash);
        } catch (IllegalStateException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/presupuestos/ver/" + presupuesto.getId();
        } catch (AccessDeniedException e) {
            log.warn("Formulario de presupuesto {} con datos de otra empresa o inexistentes", presupuesto.getId());
            flash.addFlashAttribute("error", presupuesto.getId() == null
                    ? "El cliente, el pedido o algún producto no existe." : PresupuestoService.NO_EXISTE);
            return REDIRECT_LISTAR;
        } catch (RuntimeException e) {
            log.error("Error al guardar el presupuesto {}", presupuesto.getId(), e);
            flash.addFlashAttribute("error", "No se pudo guardar el presupuesto. Inténtalo de nuevo.");
            return REDIRECT_LISTAR;
        }
    }

    // ---------------------------------------------------------------- detalle y acciones

    @GetMapping("/ver/{id}")
    public String ver(@PathVariable Long id, Model model, RedirectAttributes flash) {
        Presupuesto presupuesto = presupuestoService.obtener(id);
        if (presupuesto == null) {
            flash.addFlashAttribute("error", PresupuestoService.NO_EXISTE);
            return REDIRECT_LISTAR;
        }
        model.addAttribute("titulo", "Presupuesto " + presupuesto.getNumero());
        model.addAttribute("presupuesto", presupuesto);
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
                flash.addFlashAttribute("error", "Estado no válido.");
                return "redirect:/presupuestos/ver/" + id;
            }
            Presupuesto p = presupuestoService.cambiarEstado(id, destino);
            flash.addFlashAttribute("success", "Presupuesto " + p.getNumero() + ": " + destino.getEtiqueta().toLowerCase() + ".");
            return "redirect:/presupuestos/ver/" + id;
        } catch (AccessDeniedException e) {
            return noExiste(flash);
        } catch (IllegalStateException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/presupuestos/ver/" + id;
        } catch (RuntimeException e) {
            log.error("Error al cambiar el estado del presupuesto {} a {}", id, destino, e);
            flash.addFlashAttribute("error", "No se pudo cambiar el estado del presupuesto.");
            return "redirect:/presupuestos/ver/" + id;
        }
    }

    @PostMapping("/{id}/duplicar")
    public String duplicar(@PathVariable Long id, RedirectAttributes flash) {
        try {
            Presupuesto copia = presupuestoService.duplicar(id);
            flash.addFlashAttribute("success", "Presupuesto duplicado como " + copia.getNumero() + ".");
            return "redirect:/presupuestos/editar/" + copia.getId();
        } catch (AccessDeniedException e) {
            return noExiste(flash);
        } catch (RuntimeException e) {
            log.error("Error al duplicar el presupuesto {}", id, e);
            flash.addFlashAttribute("error", "No se pudo duplicar el presupuesto.");
            return "redirect:/presupuestos/ver/" + id;
        }
    }

    @PostMapping("/{id}/eliminar")
    public String eliminar(@PathVariable Long id, RedirectAttributes flash) {
        try {
            presupuestoService.eliminar(id);
            flash.addFlashAttribute("success", "Presupuesto eliminado.");
            return REDIRECT_LISTAR;
        } catch (AccessDeniedException e) {
            return noExiste(flash);
        } catch (IllegalStateException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/presupuestos/ver/" + id;
        } catch (RuntimeException e) {
            log.error("Error al eliminar el presupuesto {}", id, e);
            flash.addFlashAttribute("error", "No se pudo eliminar el presupuesto.");
            return "redirect:/presupuestos/ver/" + id;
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
        return presupuestoService.buscarProductos(term).stream().map(PresupuestoController::producto).collect(Collectors.toList());
    }

    @GetMapping(value = "/pedidos-cliente/{clienteId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public List<Map<String, Object>> pedidosCliente(@PathVariable Long clienteId) {
        return presupuestoService.pedidosDeCliente(clienteId).stream().map(PresupuestoController::pedido).collect(Collectors.toList());
    }

    // ---------------------------------------------------------------- utilidades

    private String volverAlFormulario(Presupuesto datos, List<LineaPresupuestoForm> lineas, List<String> errores,
                                      Model model, RedirectAttributes flash) {
        Presupuesto mostrar;
        if (datos.getId() != null) {
            Presupuesto guardado = presupuestoService.obtener(datos.getId());
            if (guardado == null) {
                return noExiste(flash);
            }
            // Se muestra lo que tecleó el usuario sobre el presupuesto guardado (número, estado...).
            guardado.setFechaEmision(datos.getFechaEmision());
            guardado.setFechaValidez(datos.getFechaValidez());
            guardado.setIvaPorcentaje(datos.getIvaPorcentaje());
            guardado.setRetencionIrpf(datos.getRetencionIrpf());
            guardado.setConcepto(datos.getConcepto());
            guardado.setObservaciones(datos.getObservaciones());
            guardado.setCondiciones(datos.getCondiciones());
            mostrar = guardado;
        } else {
            mostrar = presupuestoService.nuevo(datos.getCliente() == null ? null : datos.getCliente().getId());
            mostrar.setFechaEmision(datos.getFechaEmision());
            mostrar.setFechaValidez(datos.getFechaValidez());
            mostrar.setIvaPorcentaje(datos.getIvaPorcentaje());
            mostrar.setRetencionIrpf(datos.getRetencionIrpf());
            mostrar.setConcepto(datos.getConcepto());
            mostrar.setObservaciones(datos.getObservaciones());
            mostrar.setCondiciones(datos.getCondiciones());
        }
        Long clienteId = datos.getCliente() == null ? null : datos.getCliente().getId();
        if (clienteId == null) {
            mostrar.setCliente(null);
        } else if (mostrar.getCliente() == null || !clienteId.equals(mostrar.getCliente().getId())) {
            mostrar.setCliente(presupuestoService.nuevo(clienteId).getCliente());
        }
        model.addAttribute("pedidoSeleccionado", datos.getPedido() == null ? null : datos.getPedido().getNpedido());
        // Concepto e importe de cada línea para repintar (del snapshot o del producto de la empresa).
        presupuestoService.completarLineas(datos.getId(), lineas);
        prepararFormulario(model, mostrar, lineas, errores);
        return VISTA_FORM;
    }

    private void prepararFormulario(Model model, Presupuesto presupuesto, List<LineaPresupuestoForm> lineas, List<String> errores) {
        boolean edicion = presupuesto.getId() != null;
        model.addAttribute("titulo", edicion ? "Editar presupuesto " + presupuesto.getNumero() : "Nuevo presupuesto");
        model.addAttribute("presupuesto", presupuesto);
        model.addAttribute("lineas", lineas);
        model.addAttribute("edicion", edicion);
        List<Cliente> clientes = presupuestoService.clientesDeEmpresa();
        model.addAttribute("clientes", clientes);
        model.addAttribute("clientesEmpresa", presupuestoService.idsClientesEmpresa(clientes));
        Cliente cliente = presupuesto.getCliente();
        model.addAttribute("pedidos", cliente == null ? new ArrayList<>()
                : presupuestoService.pedidosDeCliente(cliente.getId()).stream().map(PresupuestoController::pedido).collect(Collectors.toList()));
        if (!model.containsAttribute("pedidoSeleccionado")) {
            model.addAttribute("pedidoSeleccionado", presupuesto.getPedido() == null ? null : presupuesto.getPedido().getNpedido());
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
        flash.addFlashAttribute("error", PresupuestoService.NO_EXISTE);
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
