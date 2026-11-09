package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import java.util.Optional;

@Controller
@RequestMapping("/empresa/perfil")
public class EmpresaPerfilController {
    private final EmpresaRepository empresas;
    private final UserRepository usuarios;

    public EmpresaPerfilController(EmpresaRepository empresas, UserRepository usuarios) {
        this.empresas = empresas;
        this.usuarios = usuarios;
    }

    @GetMapping
    public String perfil(Authentication auth, Model model) {
        Empresa empresa = empresaActual(auth).orElseThrow(() -> new IllegalStateException("Empresa no asignada."));
        model.addAttribute("empresa", empresa);
        model.addAttribute("titulo", "Perfil fiscal de la empresa");
        return "empresa/perfil";
    }

    @PostMapping
    public String guardar(Authentication auth, @RequestParam String nombreFiscal, @RequestParam String nif,
                          @RequestParam String direccion, @RequestParam(required = false) String codigoPostal,
                          @RequestParam(required = false) String ciudad, @RequestParam(required = false) String provincia,
                          @RequestParam(required = false) String telefono, @RequestParam(required = false) String email,
                          @RequestParam(required = false) MultipartFile logo, RedirectAttributes flash) throws IOException {
        Empresa empresa = empresaActual(auth).orElseThrow(() -> new IllegalStateException("Empresa no asignada."));
        if (nombreFiscal.trim().isEmpty() || nif.trim().isEmpty() || direccion.trim().isEmpty()) {
            flash.addFlashAttribute("error", "Nombre fiscal, NIF y domicilio fiscal son obligatorios.");
            return "redirect:/empresa/perfil";
        }
        if (logo != null && !logo.isEmpty()) {
            byte[] bytes = logo.getBytes();
            String tipo = logo.getContentType();
            boolean png = bytes.length >= 8 && bytes[0] == (byte) 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4e && bytes[3] == 0x47;
            boolean jpeg = bytes.length >= 3 && bytes[0] == (byte) 0xff && bytes[1] == (byte) 0xd8 && bytes[2] == (byte) 0xff;
            if (bytes.length > 1024 * 1024 || !(png && "image/png".equals(tipo) || jpeg && "image/jpeg".equals(tipo))
                    || ImageIO.read(new ByteArrayInputStream(bytes)) == null) {
                flash.addFlashAttribute("error", "El logotipo debe ser PNG o JPEG y ocupar como máximo 1 MB.");
                return "redirect:/empresa/perfil";
            }
            empresa.setLogo(bytes);
            empresa.setLogoContentType(tipo);
        }
        empresa.setNombreFiscal(nombreFiscal.trim());
        empresa.setCif(nif.trim());
        empresa.setDireccion(direccion.trim());
        empresa.setCodigoPostal(codigoPostal);
        empresa.setCiudad(ciudad);
        empresa.setProvincia(provincia);
        empresa.setTelefono(telefono);
        empresa.setEmail(email);
        empresas.save(empresa);
        flash.addFlashAttribute("success", "Perfil fiscal guardado.");
        return "redirect:/empresa/perfil";
    }

    @GetMapping("/logo")
    public ResponseEntity<byte[]> logo(Authentication auth) {
        Empresa empresa = empresaActual(auth).orElseThrow(() -> new IllegalStateException("Empresa no asignada."));
        if (empresa.getLogo() == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(empresa.getLogoContentType())).body(empresa.getLogo());
    }

    private Optional<Empresa> empresaActual(Authentication auth) {
        if (auth == null || !auth.isAuthenticated()) return Optional.empty();
        User user = usuarios.findByUsername(auth.getName());
        if (user == null || user.getEmpresa() == null) return Optional.empty();
        Long tenantId = TenantContext.getCurrentTenant();
        if (tenantId != null && !tenantId.equals(user.getEmpresa().getId())) return Optional.empty();
        return empresas.findById(user.getEmpresa().getId());
    }
}
