package com.bolsadeideas.springboot.app.models.service.tiendaonline;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;

/**
 * Control de acceso a la seccion "Tienda online" (P-118 F1). De momento solo el Administrador de empresa
 * (no el superadministrador). Con P-134 fase 2 solo cambia el cuerpo de estos metodos.
 */
@Component
public class TiendaOnlineAcceso {

    public boolean puedeEditar(HttpServletRequest request) {
        return request != null && request.isUserInRole("ADMIN") && !request.isUserInRole("SUPER_ADMIN");
    }

    public void exigirVer(HttpServletRequest request) {
        if (!puedeEditar(request)) {
            throw new AccessDeniedException("Acceso denegado a Tienda online");
        }
    }

    public void exigirEditar(HttpServletRequest request) {
        if (!puedeEditar(request)) {
            throw new AccessDeniedException("Acceso denegado a Tienda online");
        }
    }
}
