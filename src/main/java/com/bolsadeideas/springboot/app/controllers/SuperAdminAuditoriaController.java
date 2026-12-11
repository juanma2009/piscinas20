package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.CategoriaAuditoria;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.TipoEventoAuditoria;
import com.bolsadeideas.springboot.app.models.service.auditoria.AuditoriaEventoVista;
import com.bolsadeideas.springboot.app.models.service.auditoria.AuditoriaService;
import com.bolsadeideas.springboot.app.models.service.auditoria.FiltroAuditoria;
import com.bolsadeideas.springboot.app.util.paginator.PageRender;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.LocalDate;
import java.util.List;

/**
 * Auditoría de todos los talleres (P-120, spec D7): solo superadministrador ({@code /superadmin/**} ya lo
 * exige en {@code SecurityConfig}; se comprueba también aquí). Filtro por empresa o "Sin empresa".
 */
@Controller
@RequestMapping("/superadmin/auditoria")
public class SuperAdminAuditoriaController {

    static final String VISTA = "superadmin/auditoria";

    private final AuditoriaService auditoria;

    public SuperAdminAuditoriaController(AuditoriaService auditoria) {
        this.auditoria = auditoria;
    }

    @GetMapping({"", "/"})
    public String listar(@ModelAttribute("filtro") FiltroAuditoria filtro,
                         @RequestParam(name = "page", defaultValue = "0") int page,
                         Model model) {
        if (!AuditoriaService.tieneRol(SecurityContextHolder.getContext().getAuthentication(), "ROLE_SUPER_ADMIN")) {
            throw new AccessDeniedException("Solo el superadministrador");
        }
        if (filtro.isSinEmpresa()) {
            filtro.setEmpresaId(null);
        }
        boolean recortado = auditoria.normalizar(filtro, LocalDate.now(AuditoriaEventoVista.MADRID));
        Page<AuditoriaEventoVista> eventos = auditoria.buscarGlobal(filtro, PageRequest.of(Math.max(page, 0),
                AuditoriaService.TAMANO_PAGINA));
        List<Empresa> listaEmpresas = auditoria.empresasParaFiltro();

        model.addAttribute("titulo", "Auditoría de todos los talleres");
        model.addAttribute("eventos", eventos);
        model.addAttribute("page", new PageRender<>(
                AuditoriaController.urlConFiltros("/superadmin/auditoria", filtro, true), eventos));
        model.addAttribute("usuarios", auditoria.usuariosDeEmpresa(filtro.getEmpresaId()));
        model.addAttribute("empresas", listaEmpresas);
        model.addAttribute("categorias", CategoriaAuditoria.values());
        model.addAttribute("tipos", TipoEventoAuditoria.values());
        model.addAttribute("rangoRecortado", recortado);
        model.addAttribute("maxDias", AuditoriaService.MAX_DIAS_CONSULTA);
        model.addAttribute("superadmin", true);
        return VISTA;
    }
}
