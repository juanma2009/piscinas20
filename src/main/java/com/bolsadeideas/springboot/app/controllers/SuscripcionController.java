package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.dao.IncidenciaAppRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.IncidenciaApp;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.VigenciaEmpresaService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;

@Controller
public class SuscripcionController {
    private final UserRepository usuarios;
    private final EmpresaRepository empresas;
    private final VigenciaEmpresaService vigencia;
    private final IncidenciaAppRepository incidencias;

    @Value("${app.support-email:${spring.mail.username:}}")
    private String correoSoporte;

    public SuscripcionController(UserRepository usuarios, EmpresaRepository empresas, VigenciaEmpresaService vigencia,
                                 IncidenciaAppRepository incidencias) {
        this.usuarios = usuarios;
        this.empresas = empresas;
        this.vigencia = vigencia;
        this.incidencias = incidencias;
    }

    @GetMapping("/suscripcion/vencida")
    public String vencida(Authentication auth, Model model) {
        User usuario = usuarios.findByUsernameWithEmpresa(auth.getName());
        Empresa empresa = usuario == null || usuario.getEmpresa() == null ? null :
                empresas.findById(usuario.getEmpresa().getId()).orElse(null);
        model.addAttribute("empresa", empresa);
        model.addAttribute("estado", vigencia.estado(empresa, LocalDate.now()));
        model.addAttribute("correoSoporte", correoSoporte);
        return "suscripcion/vencida";
    }

    @PostMapping("/suscripcion/contacto")
    public String solicitarRenovacion(Authentication auth, @RequestParam String mensaje, RedirectAttributes flash) {
        User usuario = usuarios.findByUsernameWithEmpresa(auth.getName());
        if (usuario == null || usuario.getEmpresa() == null || mensaje.isBlank() || mensaje.length() > 2000) {
            flash.addFlashAttribute("error", "Escribe un mensaje de hasta 2000 caracteres.");
            return "redirect:/suscripcion/vencida";
        }
        IncidenciaApp incidencia = new IncidenciaApp();
        incidencia.setEmpresa(usuario.getEmpresa());
        incidencia.setAsunto("Solicitud de renovación de contrato");
        incidencia.setDescripcion(mensaje.trim());
        incidencia.setPrioridad("MEDIA");
        incidencias.save(incidencia);
        flash.addFlashAttribute("success", "Solicitud enviada al administrador de la aplicación.");
        return "redirect:/suscripcion/vencida";
    }
}
