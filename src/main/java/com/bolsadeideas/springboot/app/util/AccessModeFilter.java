package com.bolsadeideas.springboot.app.util;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** Restricts the two web instances to their own routes. */
public class AccessModeFilter extends OncePerRequestFilter {
    private static final String SUPERADMIN = "/superadmin";
    private static final String MODO_SUPERADMIN = "superadmin";
    private final String mode;

    public AccessModeFilter(String mode) {
        this.mode = mode;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (("GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod()))
                && (path.isEmpty() || path.equals("/")) && !MODO_SUPERADMIN.equals(mode) && !haySesion()) {
            // Quien abre la direccion de la aplicacion sin sesion va directo al login.
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }
        if ("company".equals(mode) && (path.startsWith(SUPERADMIN + "/") || path.equals(SUPERADMIN))) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        if (MODO_SUPERADMIN.equals(mode) && (path.isEmpty() || path.equals("/"))) {
            // La raíz del panel lleva al panel (antes daba 404 con la página de error en blanco).
            response.sendRedirect(request.getContextPath() + SUPERADMIN);
            return;
        }
        if (MODO_SUPERADMIN.equals(mode) && !isSuperadminPath(path)) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean haySesion() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken);
    }

    private boolean isSuperadminPath(String path) {
        return path.equals("/login") || path.equals("/logout") || path.equals("/verify_2fa")
                || path.equals("/verify_2fa/reenviar")
                || path.equals("/error") || path.equals("/version") || path.equals("/favicon.ico")
                || path.equals("/style.css") || path.equals("/sw.js")
                || path.equals(SUPERADMIN) || path.startsWith(SUPERADMIN + "/")
                || path.startsWith("/css/") || path.startsWith("/js/")
                || path.startsWith("/images/") || path.startsWith("/admin/dist/")
                || path.startsWith("/admin/plugins/");
    }
}
