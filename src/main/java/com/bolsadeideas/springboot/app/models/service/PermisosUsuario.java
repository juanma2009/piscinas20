package com.bolsadeideas.springboot.app.models.service;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * P-134 fase 2a: comprobación de autoridades del usuario autenticado dentro de un controlador,
 * para las decisiones que la URL no basta para tomar (p. ej. alta frente a edición en el mismo
 * {@code POST /pedidos/form}). El Administrador tiene siempre todos los permisos de sección.
 */
@Component
public class PermisosUsuario {

    static final String ROLE_ADMIN = "ROLE_ADMIN";
    static final String ROLE_SUPER_ADMIN = "ROLE_SUPER_ADMIN";

    /** Cierto si el usuario autenticado tiene la autoridad o es Administrador (nunca para el superadministrador). */
    public boolean tiene(String autoridad) {
        Authentication auth = autenticacion();
        if (auth == null || tieneAutoridad(auth, ROLE_SUPER_ADMIN)) {
            return false;
        }
        return tieneAutoridad(auth, ROLE_ADMIN) || tieneAutoridad(auth, autoridad);
    }

    /** Lanza {@link AccessDeniedException} (403) si el usuario autenticado no tiene la autoridad. */
    public void exigir(String autoridad) {
        if (!tiene(autoridad)) {
            throw new AccessDeniedException("No tienes permiso para esta acción");
        }
    }

    /** Cierto si el usuario autenticado tiene {@code ROLE_ADMIN}. */
    public static boolean esAdministrador() {
        Authentication auth = autenticacion();
        return auth != null && tieneAutoridad(auth, ROLE_ADMIN);
    }

    private static Authentication autenticacion() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return null;
        }
        return auth;
    }

    private static boolean tieneAutoridad(Authentication auth, String autoridad) {
        return autoridad != null && auth.getAuthorities().stream()
                .anyMatch(a -> autoridad.equals(a.getAuthority()));
    }
}
