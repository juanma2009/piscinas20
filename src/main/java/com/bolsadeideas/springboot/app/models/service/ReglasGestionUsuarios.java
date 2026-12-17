package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import com.bolsadeideas.springboot.app.models.entity.User;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * P-134 fase 2c: qué puede hacer con otros usuarios de su empresa quien tiene la sección Usuarios sin ser
 * Administrador (spec {@code P-134-roles.md}, «Fase 2c — especificación»).
 * <ul>
 *   <li>El Administrador gestiona a cualquier usuario de su empresa salvo al superadministrador.</li>
 *   <li>Un no administrador necesita {@code SECCION_USUARIOS_MODIFICAR} y solo gestiona a usuarios que no son
 *       Administrador ni superadministrador y cuyos permisos de sección están todos incluidos en los suyos
 *       (nadie «por encima» de él).</li>
 *   <li>Un no administrador solo asigna roles que no sean Administrador ni superadministrador y cuyos permisos
 *       estén incluidos en los suyos (no puede dar privilegios que no tiene).</li>
 * </ul>
 * Los permisos del actor salen de la sesión (autoridades calculadas al iniciar sesión, D6). La empresa del usuario
 * destino la comprueba quien llama (siempre con la empresa del usuario autenticado, nunca de la petición).
 */
@Component
public class ReglasGestionUsuarios {

    static final String USUARIOS_MODIFICAR = SeccionApp.USUARIOS.authorityModificar();

    private final IPermisoRolService permisoRolService;

    public ReglasGestionUsuarios(IPermisoRolService permisoRolService) {
        this.permisoRolService = permisoRolService;
    }

    /**
     * Cierto si el usuario autenticado puede editar a {@code objetivo} (datos, roles y contraseña). No mira la
     * empresa: el llamador ya ha cargado {@code objetivo} filtrando por la empresa del usuario autenticado.
     *
     * @param actorEsAdmin si el usuario autenticado es Administrador de su empresa
     */
    public boolean puedeGestionar(User objetivo, boolean actorEsAdmin) {
        if (objetivo == null || tieneRol(objetivo.getRoles(), Role.SUPER_ADMIN)) {
            return false;
        }
        if (actorEsAdmin) {
            return true;
        }
        Set<String> propias = autoridadesSesion();
        if (propias.contains("ROLE_SUPER_ADMIN") || !propias.contains(USUARIOS_MODIFICAR)) {
            return false;
        }
        if (tieneRol(objetivo.getRoles(), Role.ADMIN)) {
            return false;
        }
        return propias.containsAll(seccionesDe(objetivo.getRoles()));
    }

    /** Como {@link #puedeGestionar}, pero lanza {@link AccessDeniedException} (403) si no puede. */
    public void exigirGestionar(User objetivo, boolean actorEsAdmin) {
        if (!puedeGestionar(objetivo, actorEsAdmin)) {
            throw new AccessDeniedException("No puedes gestionar a este usuario");
        }
    }

    /**
     * Comprueba que el usuario autenticado puede asignar todos esos roles (para un Administrador no hay límite
     * aquí; la regla de dar o quitar Administrador está en {@link IRoleService#comprobarCambioAdministrador}).
     *
     * @throws RoleValidacionException con un texto para el usuario si algún rol está por encima de sus permisos
     */
    public void comprobarRolesAsignables(Collection<Role> roles, boolean actorEsAdmin) {
        if (actorEsAdmin || roles == null) {
            return;
        }
        Set<String> propias = autoridadesSesion();
        for (Role role : roles) {
            if (!puedeAsignar(role, propias)) {
                throw new RoleValidacionException("No puedes asignar el rol " + role.getNombreVisible()
                        + ": tiene permisos que tú no tienes.");
            }
        }
    }

    /** Roles de la lista que el usuario autenticado puede asignar (todos si es Administrador). */
    public List<Role> filtrarAsignables(List<Role> roles, boolean actorEsAdmin) {
        if (roles == null) {
            return Collections.emptyList();
        }
        if (actorEsAdmin) {
            return roles;
        }
        Set<String> propias = autoridadesSesion();
        return roles.stream().filter(r -> puedeAsignar(r, propias)).collect(Collectors.toList());
    }

    private boolean puedeAsignar(Role role, Set<String> propias) {
        if (role == null || Role.ADMIN.equals(role.getNombre()) || Role.SUPER_ADMIN.equalsIgnoreCase(role.getNombre())) {
            return false;
        }
        // La acción (alta = Usuarios·Crear, edición = Usuarios·Modificar) ya la controlan la URL y puedeGestionar.
        if (propias.contains("ROLE_SUPER_ADMIN")) {
            return false;
        }
        return propias.containsAll(seccionesDe(Collections.singleton(role)));
    }

    private Set<String> seccionesDe(Collection<Role> roles) {
        if (roles == null || roles.isEmpty()) {
            return Collections.emptySet();
        }
        return permisoRolService.autoridadesDe(roles).stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }

    private static boolean tieneRol(Collection<Role> roles, String nombre) {
        return roles != null && roles.stream().anyMatch(r -> r != null && nombre.equalsIgnoreCase(r.getNombre()));
    }

    private static Set<String> autoridadesSesion() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return Collections.emptySet();
        }
        return auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
    }
}
