package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.SeccionApp;
import com.bolsadeideas.springboot.app.util.ReglasAcceso;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

/**
 * P-134 fase 2b: datos de permisos que necesitan las plantillas para ocultar lo que el usuario no puede usar.
 * <ul>
 *   <li>{@code urlInicio}: página de entrada del usuario (logo del menú y marca de la cabecera), la misma que
 *       tras el login ({@link ReglasAcceso#destinoTrasLogin}); {@code null} si no hay sesión.</li>
 *   <li>{@code permisosSeccion}: autoridades {@code SECCION_*} del usuario, que {@code admin_layout} publica en
 *       {@code window.PERMISOS_SECCION} para el helper JS {@code window.tienePermiso('X_NIVEL')}. El Administrador
 *       (sin {@code SUPER_ADMIN}) recibe todas aunque su sesión no las tenga; el superadministrador y el
 *       anónimo, ninguna.</li>
 * </ul>
 * Ocultar no es proteger: el servidor ya da 403 ({@code ReglasAcceso}). Sin dependencias (métodos estáticos sobre
 * el {@code SecurityContext}) para que arranque en todos los {@code @WebMvcTest}. Solo expone nombres de
 * autoridades, nunca datos del usuario ni de la empresa.
 */
@ControllerAdvice
public class VistaPermisosAdvice {

    private static final String ROLE_ADMIN = Role.ADMIN;
    private static final String ROLE_SUPER_ADMIN = Role.SUPER_ADMIN;

    @ModelAttribute("urlInicio")
    public String urlInicio() {
        return urlInicio(autenticacion());
    }

    @ModelAttribute("permisosSeccion")
    public List<String> permisosSeccion() {
        return permisosSeccion(autenticacion());
    }

    static String urlInicio(Authentication auth) {
        if (auth == null) {
            return null;
        }
        return ReglasAcceso.destinoTrasLogin(auth.getAuthorities());
    }

    static List<String> permisosSeccion(Authentication auth) {
        if (auth == null) {
            return List.of();
        }
        Collection<? extends GrantedAuthority> autoridades = auth.getAuthorities();
        if (tiene(autoridades, ROLE_SUPER_ADMIN)) {
            return List.of();
        }
        if (tiene(autoridades, ROLE_ADMIN)) {
            return SeccionApp.todasLasAutoridades();
        }
        return autoridades.stream()
                .filter(Objects::nonNull)
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a != null && a.startsWith(SeccionApp.PREFIJO_AUTORIDAD))
                .distinct()
                .sorted()
                .toList();
    }

    /** Autenticación del hilo, o {@code null} si no hay o es anónima. */
    private static Authentication autenticacion() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || auth instanceof AnonymousAuthenticationToken || !auth.isAuthenticated()) {
            return null;
        }
        return auth;
    }

    private static boolean tiene(Collection<? extends GrantedAuthority> autoridades, String nombre) {
        return autoridades != null && autoridades.stream()
                .anyMatch(a -> a != null && nombre.equals(a.getAuthority()));
    }
}
