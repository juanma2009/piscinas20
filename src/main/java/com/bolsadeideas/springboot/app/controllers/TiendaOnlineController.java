package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dto.tiendaonline.FiltroTiendaJoya;
import com.bolsadeideas.springboot.app.models.dto.tiendaonline.FotoJoyaDto;
import com.bolsadeideas.springboot.app.models.dto.tiendaonline.TiendaJoyaForm;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.CategoriaJoya;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoya;
import com.bolsadeideas.springboot.app.models.service.tiendaonline.TiendaJoyaFotoService;
import com.bolsadeideas.springboot.app.models.service.tiendaonline.TiendaJoyaService;
import com.bolsadeideas.springboot.app.models.service.tiendaonline.TiendaJoyaValidacionException;
import com.bolsadeideas.springboot.app.models.service.tiendaonline.TiendaOnlineAcceso;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import java.util.Map;

/** Pantallas de gestion de la Tienda online (P-118 F1). Solo Administrador de empresa. */
@Controller
@RequestMapping("/tienda-online/joyas")
public class TiendaOnlineController {

    private final TiendaJoyaService joyaService;
    private final TiendaJoyaFotoService fotoService;
    private final TiendaOnlineAcceso acceso;

    public TiendaOnlineController(TiendaJoyaService joyaService, TiendaJoyaFotoService fotoService,
                                  TiendaOnlineAcceso acceso) {
        this.joyaService = joyaService;
        this.fotoService = fotoService;
        this.acceso = acceso;
    }

    @GetMapping
    public String listado(@ModelAttribute("filtro") FiltroTiendaJoya filtro, Model model, HttpServletRequest request) {
        acceso.exigirVer(request);
        Page<TiendaJoya> page = joyaService.listar(filtro, null);
        model.addAttribute("titulo", "Tienda online");
        model.addAttribute("joyas", page);
        model.addAttribute("preciosDesde", joyaService.preciosDesde(page.getContent()));
        model.addAttribute("categorias", CategoriaJoya.values());
        model.addAttribute("sinMetales", !joyaService.hayMetales());
        return "tiendaonline/listado";
    }

    @GetMapping("/nueva")
    public String nueva(Model model, HttpServletRequest request) {
        acceso.exigirEditar(request);
        datosFormulario(model, joyaService.formularioNuevo(), null);
        return "tiendaonline/form";
    }

    @GetMapping("/{id}/editar")
    public String editar(@PathVariable Long id, Model model, HttpServletRequest request) {
        acceso.exigirEditar(request);
        datosFormulario(model, joyaService.formularioDe(id), id);
        return "tiendaonline/form";
    }

    @PostMapping
    public String guardar(@Valid @ModelAttribute("joya") TiendaJoyaForm form, BindingResult result,
                          Model model, RedirectAttributes flash, HttpServletRequest request) {
        acceso.exigirEditar(request);
        if (!result.hasErrors()) {
            try {
                TiendaJoyaService.Guardado g = joyaService.guardar(form);
                if (!g.faltas().isEmpty()) {
                    flash.addFlashAttribute("warning", "Guardada como borrador: falta " + String.join(", ", g.faltas()));
                } else {
                    flash.addFlashAttribute("success", "Joya guardada");
                }
                return g.nueva() ? "redirect:/tienda-online/joyas/" + g.joya().getId() + "/editar"
                        : "redirect:/tienda-online/joyas";
            } catch (TiendaJoyaValidacionException e) {
                for (Map.Entry<String, String> err : e.getErrores().entrySet()) {
                    result.rejectValue(err.getKey(), "tienda." + err.getKey(), err.getValue());
                }
            }
        }
        joyaService.completarMetales(form);
        datosFormulario(model, form, form.getId());
        return "tiendaonline/form";
    }

    @GetMapping("/{id}/eliminar")
    public String confirmarEliminar(@PathVariable Long id, Model model, HttpServletRequest request) {
        acceso.exigirEditar(request);
        model.addAttribute("titulo", "Eliminar joya");
        model.addAttribute("joyaNombre", joyaService.obtener(id).getNombre());
        model.addAttribute("joyaId", id);
        return "tiendaonline/eliminar";
    }

    @PostMapping("/{id}/eliminar")
    public String eliminar(@PathVariable Long id, RedirectAttributes flash, HttpServletRequest request) {
        acceso.exigirEditar(request);
        joyaService.eliminar(id);
        flash.addFlashAttribute("success", "Joya eliminada");
        return "redirect:/tienda-online/joyas";
    }

    private void datosFormulario(Model model, TiendaJoyaForm form, Long id) {
        model.addAttribute("titulo", id == null ? "Nueva joya" : "Editar joya");
        if (!model.containsAttribute("joya") || model.getAttribute("joya") != form) {
            model.addAttribute("joya", form);
        }
        model.addAttribute("categorias", CategoriaJoya.values());
        model.addAttribute("sinMetales", !joyaService.hayMetales());
        model.addAttribute("joyaId", id);
        if (id != null) {
            java.util.List<FotoJoyaDto> fotos = fotoService.listar(id);
            model.addAttribute("fotos", fotos);
            model.addAttribute("ejemplosPrecio", joyaService.ejemplosPrecio(id));
        }
    }
}
