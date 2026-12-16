package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dto.PermisosRolForm;
import com.bolsadeideas.springboot.app.models.dto.PermisosRolForm.FilaPermisoForm;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import com.bolsadeideas.springboot.app.models.service.IPermisoRolService;
import com.bolsadeideas.springboot.app.models.service.IRoleService;
import com.bolsadeideas.springboot.app.models.service.RoleValidacionException;
import org.springframework.beans.InvalidPropertyException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

/**
 * P-134 fase 2b: casillas de permisos de un rol ({@code /superadmin/roles/{id}/permisos}). Solo el
 * superadministrador: la ruta cae en {@code /superadmin/**} ({@code ReglasAcceso}) y {@code AccessModeFilter}
 * da 404 en la instancia de empresas. Los permisos son configuración global (D3b, sin empresa): aquí no se lee
 * ni se escribe ningún dato de negocio. Nunca enlaza entidades: el POST llega en {@link PermisosRolForm}.
 * Los errores de negocio vuelven con {@code errorMessage} (nunca 500).
 */
@Controller
@RequestMapping("/superadmin/roles/{id}/permisos")
public class PermisoRolController {

    static final String VISTA = "roles/permisos";
    static final String REDIRECT_LISTADO = RoleController.REDIRECT;
    /** Máximo de filas que se enlazan del POST (hay 9 secciones; evita listas enormes por índices altos). */
    static final int MAX_FILAS = 32;
    /** Atributo flash con el mensaje de error que pinta la vista. */
    private static final String ERROR_MESSAGE = "errorMessage";

    private final IPermisoRolService permisoRolService;
    private final IRoleService roleService;

    public PermisoRolController(IPermisoRolService permisoRolService, IRoleService roleService) {
        this.permisoRolService = permisoRolService;
        this.roleService = roleService;
    }

    @InitBinder("permisosRolForm")
    void limitarFilas(WebDataBinder binder) {
        binder.setAutoGrowCollectionLimit(MAX_FILAS);
        binder.setAllowedFields("filas*");
    }

    @GetMapping
    public String mostrar(@PathVariable("id") Long id, Model model, RedirectAttributes flash) {
        Role role;
        try {
            role = roleService.buscarGestionable(id);
            model.addAttribute("filas", permisoRolService.permisosDe(role.getId()));
        } catch (RoleValidacionException e) {
            flash.addFlashAttribute(ERROR_MESSAGE, e.getMessage());
            return REDIRECT_LISTADO;
        }
        model.addAttribute("role", role);
        model.addAttribute("esAdministrador", Role.ADMIN.equals(role.getNombre()));
        model.addAttribute("titulo", "Permisos de " + role.getNombreVisible());
        return VISTA;
    }

    @PostMapping
    public String guardar(@PathVariable("id") Long id, @ModelAttribute("permisosRolForm") PermisosRolForm form,
                          RedirectAttributes flash) {
        Role role;
        try {
            role = roleService.buscarGestionable(id);
        } catch (RoleValidacionException e) {
            flash.addFlashAttribute(ERROR_MESSAGE, e.getMessage());
            return REDIRECT_LISTADO;
        }
        String destino = "redirect:/superadmin/roles/" + role.getId() + "/permisos";
        try {
            permisoRolService.guardar(role.getId(), casillas(form));
            flash.addFlashAttribute("successMessage", "Permisos de " + role.getNombreVisible()
                    + " guardados. Se aplican cuando cada usuario vuelva a iniciar sesión.");
        } catch (RoleValidacionException e) {
            flash.addFlashAttribute(ERROR_MESSAGE, e.getMessage());
        }
        return destino;
    }

    /** Índices de fila por encima de {@link #MAX_FILAS} u otras rutas de propiedad mal formadas: error, nunca 500. */
    @ExceptionHandler(InvalidPropertyException.class)
    public String datosNoValidos(RedirectAttributes flash) {
        flash.addFlashAttribute(ERROR_MESSAGE, "Datos de permisos no válidos.");
        return REDIRECT_LISTADO;
    }

    /**
     * Casillas enviadas por sección ({@code [ver, crear, modificar]}). Ignora filas nulas y códigos desconocidos;
     * una casilla sin enviar es {@code false}; si una sección llega repetida se suman sus casillas. La
     * normalización la hace el servicio.
     */
    static Map<SeccionApp, boolean[]> casillas(PermisosRolForm form) {
        Map<SeccionApp, boolean[]> mapa = new EnumMap<>(SeccionApp.class);
        if (form == null || form.getFilas() == null) {
            return mapa;
        }
        for (FilaPermisoForm fila : form.getFilas()) {
            Optional<SeccionApp> seccion = fila == null ? Optional.empty() : SeccionApp.desdeCodigo(fila.getSeccion());
            if (seccion.isEmpty()) {
                continue;
            }
            boolean[] actual = mapa.computeIfAbsent(seccion.get(), s -> new boolean[3]);
            actual[0] |= Boolean.TRUE.equals(fila.getVer());
            actual[1] |= Boolean.TRUE.equals(fila.getCrear());
            actual[2] |= Boolean.TRUE.equals(fila.getModificar());
        }
        return mapa;
    }
}
