package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.CategoriaAuditoria;
import com.bolsadeideas.springboot.app.models.entity.TipoEventoAuditoria;
import com.bolsadeideas.springboot.app.models.service.auditoria.AuditoriaEventoVista;
import com.bolsadeideas.springboot.app.models.service.auditoria.AuditoriaService;
import com.bolsadeideas.springboot.app.models.service.auditoria.FiltroAuditoria;
import com.bolsadeideas.springboot.app.util.paginator.PageRender;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.LocalDate;

/**
 * Auditoría del taller (P-120, spec D7/D10): solo el Administrador, solo su empresa. El rol se comprueba
 * aquí (no hay seguridad por métodos): sin {@code ROLE_ADMIN} → 403. La empresa sale siempre de
 * {@code TenantContext}; un parámetro {@code empresaId} en la URL se ignora.
 */
@Controller
@RequestMapping("/auditoria")
public class AuditoriaController {

    static final String VISTA = "auditoria/listar";

    private final AuditoriaService auditoria;

    public AuditoriaController(AuditoriaService auditoria) {
        this.auditoria = auditoria;
    }

    @GetMapping({"", "/"})
    public String listar(@ModelAttribute("filtro") FiltroAuditoria filtro,
                         @RequestParam(name = "page", defaultValue = "0") int page,
                         Model model) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (!AuditoriaService.tieneRol(auth, "ROLE_ADMIN") || AuditoriaService.tieneRol(auth, "ROLE_SUPER_ADMIN")) {
            throw new AccessDeniedException("Solo el administrador del taller puede ver la auditoría");
        }
        filtro.setEmpresaId(null);
        filtro.setSinEmpresa(false);
        boolean recortado = auditoria.normalizar(filtro, LocalDate.now(AuditoriaEventoVista.MADRID));
        Page<AuditoriaEventoVista> eventos = auditoria.buscarEmpresa(filtro, PageRequest.of(Math.max(page, 0),
                AuditoriaService.TAMANO_PAGINA));

        model.addAttribute("titulo", "Auditoría");
        model.addAttribute("eventos", eventos);
        model.addAttribute("page", new PageRender<>(urlConFiltros("/auditoria", filtro, false), eventos));
        model.addAttribute("usuarios", auditoria.usuariosDeMiEmpresa());
        model.addAttribute("categorias", CategoriaAuditoria.values());
        model.addAttribute("tipos", TipoEventoAuditoria.values());
        model.addAttribute("rangoRecortado", recortado);
        model.addAttribute("maxDias", AuditoriaService.MAX_DIAS_CONSULTA);
        model.addAttribute("superadmin", false);
        return VISTA;
    }

    /** URL de la paginación con los filtros activos (el paginador añade {@code page}). */
    static String urlConFiltros(String base, FiltroAuditoria f, boolean conEmpresa) {
        UriComponentsBuilder b = UriComponentsBuilder.fromPath(base);
        if (f.getUsuarioId() != null) {
            b.queryParam("usuarioId", f.getUsuarioId());
        }
        if (f.getDesde() != null) {
            b.queryParam("desde", f.getDesde());
        }
        if (f.getHasta() != null) {
            b.queryParam("hasta", f.getHasta());
        }
        if (f.getCategoria() != null) {
            b.queryParam("categoria", f.getCategoria().name());
        }
        if (f.getTipo() != null) {
            b.queryParam("tipo", f.getTipo().name());
        }
        if (f.getSeccion() != null) {
            b.queryParam("seccion", f.getSeccion().name());
        }
        if (conEmpresa) {
            if (f.isSinEmpresa()) {
                b.queryParam("sinEmpresa", true);
            } else if (f.getEmpresaId() != null) {
                b.queryParam("empresaId", f.getEmpresaId());
            }
        }
        return b.build().encode().toUriString();
    }
}
