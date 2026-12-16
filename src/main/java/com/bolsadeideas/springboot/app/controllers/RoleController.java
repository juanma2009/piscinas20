package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dto.RoleForm;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.service.IPermisoRolService;
import com.bolsadeideas.springboot.app.models.service.IRoleService;
import com.bolsadeideas.springboot.app.models.service.RoleValidacionException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import javax.validation.Valid;
import java.util.List;

/**
 * P-134 (fase 1): gestión de roles, solo para el superadministrador (instancia superadmin; seguridad por
 * {@code /superadmin/**}). Nunca enlaza la entidad {@link Role}: los datos llegan en {@link RoleForm} y el código
 * técnico lo genera {@link IRoleService}. Cada POST vuelve al listado con un mensaje flash
 * ({@code successMessage} o {@code errorMessage}); los errores de negocio nunca dan 500.
 */
@Controller
@RequestMapping("/superadmin/roles")
public class RoleController {

    static final String REDIRECT = "redirect:/superadmin/roles";

    private final IRoleService roleService;
    private final IPermisoRolService permisoRolService;

    public RoleController(IRoleService roleService, IPermisoRolService permisoRolService) {
        this.roleService = roleService;
        this.permisoRolService = permisoRolService;
    }

    @GetMapping
    public String mostrarRoles(Model model) {
        List<Role> roles = roleService.listarGestionables();
        model.addAttribute("titulo", "Gestión de roles");
        model.addAttribute("roles", roles);
        model.addAttribute("usuariosPorRol", roleService.usuariosPorRol(roles));
        // P-134 fase 2b: secciones con "Ver" de cada rol (una sola consulta; Administrador = todas).
        model.addAttribute("resumenPermisos", permisoRolService.seccionesConVer(roles));
        if (!model.containsAttribute("roleForm")) {
            model.addAttribute("roleForm", new RoleForm());
        }
        return "roles/roles";
    }

    @PostMapping
    public String crearRol(@Valid @ModelAttribute("roleForm") RoleForm form, BindingResult result,
                           RedirectAttributes flash) {
        if (result.hasErrors()) {
            return error(flash, primerError(result));
        }
        try {
            Role role = roleService.crear(form.getEtiqueta(), form.getDescripcion(),
                    form.getEstado() == null || form.getEstado());
            flash.addFlashAttribute("successMessage", "Rol " + role.getNombreVisible()
                    + " creado. Ahora marca sus permisos.");
            // P-134 fase 2b: tras crear, a su pantalla de casillas (un rol nuevo no tiene ningún permiso).
            return role.getId() == null ? REDIRECT : REDIRECT + "/" + role.getId() + "/permisos";
        } catch (RoleValidacionException e) {
            return error(flash, e.getMessage());
        }
    }

    /** Edita nombre visible, descripción y estado. Un parámetro {@code nombre} se ignora (RoleForm no lo tiene). */
    @PostMapping("/update")
    public String actualizarRol(@Valid @ModelAttribute("roleForm") RoleForm form, BindingResult result,
                                RedirectAttributes flash) {
        if (result.hasErrors()) {
            return error(flash, primerError(result));
        }
        try {
            Role role = roleService.actualizar(form.getId(), form.getEtiqueta(), form.getDescripcion(), form.getEstado());
            flash.addFlashAttribute("successMessage", "Rol " + role.getNombreVisible() + " actualizado.");
        } catch (RoleValidacionException e) {
            return error(flash, e.getMessage());
        }
        return REDIRECT;
    }

    @PostMapping("/toggle")
    public String cambiarEstado(@RequestParam(required = false) Long id, RedirectAttributes flash) {
        try {
            Role role = roleService.cambiarEstado(id);
            flash.addFlashAttribute("successMessage", "Rol " + role.getNombreVisible()
                    + (role.isEstado() ? " activado."
                    : " desactivado. Sus usuarios perderán sus permisos en el siguiente inicio de sesión."));
        } catch (RoleValidacionException e) {
            return error(flash, e.getMessage());
        }
        return REDIRECT;
    }

    @PostMapping("/delete")
    public String eliminarRol(@RequestParam(required = false) Long id, RedirectAttributes flash) {
        try {
            roleService.eliminar(id);
            flash.addFlashAttribute("successMessage", "Rol eliminado.");
        } catch (RoleValidacionException e) {
            return error(flash, e.getMessage());
        }
        return REDIRECT;
    }

    private static String error(RedirectAttributes flash, String mensaje) {
        flash.addFlashAttribute("errorMessage", mensaje);
        return REDIRECT;
    }

    /** Mensaje de validación de etiqueta o descripción; un id o estado mal formados dan un texto genérico. */
    private static String primerError(BindingResult result) {
        for (String campo : new String[]{"etiqueta", "descripcion"}) {
            FieldError error = result.getFieldError(campo);
            if (error != null && error.getDefaultMessage() != null && !error.isBindingFailure()) {
                return error.getDefaultMessage();
            }
        }
        return "Datos del rol no válidos.";
    }
}
