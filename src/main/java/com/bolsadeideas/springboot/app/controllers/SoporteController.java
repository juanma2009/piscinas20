package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.IncidenciaAppRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.IncidenciaApp;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/soporte")
public class SoporteController {
    private final IncidenciaAppRepository incidencias;
    private final EmpresaRepository empresas;

    public SoporteController(IncidenciaAppRepository incidencias, EmpresaRepository empresas) {
        this.incidencias = incidencias;
        this.empresas = empresas;
    }

    @GetMapping
    public String listar(Model model) {
        Long empresaId = TenantContext.getCurrentTenant();
        if (empresaId == null) throw new IllegalStateException("Empresa no asignada.");
        model.addAttribute("incidencias", incidencias.findByEmpresaId(empresaId));
        model.addAttribute("titulo", "Soporte e incidencias");
        return "soporte/listar";
    }

    @PostMapping
    public String crear(@RequestParam String asunto, @RequestParam String descripcion,
                        @RequestParam String prioridad, RedirectAttributes flash) {
        Long empresaId = TenantContext.getCurrentTenant();
        if (empresaId == null) throw new IllegalStateException("Empresa no asignada.");
        if (asunto.isBlank() || asunto.length() > 255 || descripcion.isBlank() || descripcion.length() > 4000
                || !("ALTA".equals(prioridad) || "MEDIA".equals(prioridad) || "BAJA".equals(prioridad))) {
            flash.addFlashAttribute("error", "Indica asunto, descripción y prioridad válidos.");
            return "redirect:/soporte";
        }
        Empresa empresa = empresas.findById(empresaId).orElseThrow(() -> new IllegalStateException("Empresa no encontrada."));
        IncidenciaApp incidencia = new IncidenciaApp();
        incidencia.setEmpresa(empresa);
        incidencia.setAsunto(asunto.trim());
        incidencia.setDescripcion(descripcion.trim());
        incidencia.setPrioridad(prioridad);
        incidencias.save(incidencia);
        flash.addFlashAttribute("success", "Incidencia registrada.");
        return "redirect:/soporte";
    }
}
