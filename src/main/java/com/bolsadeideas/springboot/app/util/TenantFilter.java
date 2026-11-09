package com.bolsadeideas.springboot.app.util;

import com.bolsadeideas.springboot.app.models.service.CustomUserDetails;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.User;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.LocalDate;

public class TenantFilter extends OncePerRequestFilter {
    private final EmpresaRepository empresas;
    private final UserRepository usuarios;

    public TenantFilter(EmpresaRepository empresas, UserRepository usuarios) {
        this.empresas = empresas;
        this.usuarios = usuarios;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String ruta = request.getRequestURI().substring(request.getContextPath().length());
        return ruta.equals("/suscripcion/vencida") || ruta.equals("/suscripcion/contacto")
                || ruta.equals("/logout") || ruta.equals("/login")
                || ruta.startsWith("/css/") || ruta.startsWith("/js/") || ruta.startsWith("/images/")
                || ruta.startsWith("/admin/dist/") || ruta.startsWith("/admin/plugins/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        
        if (authentication != null && authentication.getPrincipal() instanceof CustomUserDetails) {
            CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
            Long empresaId = userDetails.getEmpresaId();
            User usuario = usuarios.findByUsername(userDetails.getUsername());
            if (usuario == null || !usuario.isActive()) {
                if (request.getRequestURI().substring(request.getContextPath().length()).startsWith("/api/")) {
                    response.sendError(HttpServletResponse.SC_FORBIDDEN, "Usuario desactivado");
                } else {
                    response.sendRedirect(request.getContextPath() + "/login?disabled");
                }
                return;
            }
            boolean superAdmin = authentication.getAuthorities().stream()
                    .anyMatch(authority -> "ROLE_SUPER_ADMIN".equals(authority.getAuthority()));
            if (!superAdmin && (empresaId == null || usuario.getEmpresa() == null
                    || !empresaId.equals(usuario.getEmpresa().getId()))) {
                response.sendError(HttpServletResponse.SC_FORBIDDEN, "Empresa no identificada");
                return;
            }
            if (empresaId != null) {
                boolean permitida = empresas.permiteAcceso(empresaId, LocalDate.now());
                if (!permitida) {
                    if (request.getRequestURI().substring(request.getContextPath().length()).startsWith("/api/")) {
                        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                        response.setContentType("application/json;charset=UTF-8");
                        response.getWriter().write("{\"message\":\"Acceso suspendido por contrato, pago o desactivación\"}");
                    } else {
                        response.sendRedirect(request.getContextPath() + "/suscripcion/vencida");
                    }
                    return;
                }
                TenantContext.setCurrentTenant(empresaId);
            }
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
