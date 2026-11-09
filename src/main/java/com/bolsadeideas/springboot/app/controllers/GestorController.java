package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Gestor;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.GestorService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.springframework.security.access.annotation.Secured;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.validation.Valid;

@Controller
@RequestMapping("/gestor")
@Secured("ROLE_ADMIN")
public class GestorController {
    private final GestorService service;
    private final UserRepository userRepository;

    public GestorController(GestorService service, UserRepository userRepository) {
        this.service = service;
        this.userRepository = userRepository;
    }

    @GetMapping
    public String form(Model model, RedirectAttributes flash) {
        Long empresaId = empresaActual();
        if (empresaId == null) {
            flash.addFlashAttribute("error", "El usuario actual no tiene una empresa asignada.");
            return "redirect:/admin/dashboard-gestion";
        }
        model.addAttribute("gestor", service.gestorDe(empresaId));
        model.addAttribute("titulo", "Configuracion del gestor");
        return "gestor/form";
    }

    @PostMapping
    public String guardar(@Valid @ModelAttribute("gestor") Gestor gestor, BindingResult result,
                          Model model, RedirectAttributes flash) {
        Long empresaId = empresaActual();
        if (empresaId == null) {
            flash.addFlashAttribute("error", "El usuario actual no tiene una empresa asignada.");
            return "redirect:/admin/dashboard-gestion";
        }
        if (result.hasErrors()) {
            model.addAttribute("titulo", "Configuracion del gestor");
            return "gestor/form";
        }
        service.guardar(empresaId, gestor);
        flash.addFlashAttribute("success", "Configuracion del gestor guardada.");
        return "redirect:/gestor";
    }

    private Long empresaActual() {
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId != null) return tenantId;

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) return null;
        User user = userRepository.findByUsername(authentication.getName());
        return user != null && user.getEmpresa() != null ? user.getEmpresa().getId() : null;
    }
}
