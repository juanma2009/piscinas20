package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.*;
import com.bolsadeideas.springboot.app.models.entity.*;
import com.bolsadeideas.springboot.app.models.dto.AltaEmpresaDTO;
import com.bolsadeideas.springboot.app.models.service.AltaEmpresaService;
import com.bolsadeideas.springboot.app.models.service.VigenciaEmpresaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Date;
import java.time.LocalDate;
import java.math.BigDecimal;
import org.springframework.format.annotation.DateTimeFormat;
import javax.validation.Valid;
import org.springframework.transaction.annotation.Transactional;

@Controller
@RequestMapping("/superadmin")
public class SuperAdminController {

    @Autowired
    private EmpresaRepository empresaRepository;

    @Autowired private UserRepository userRepository;

    @Autowired private VigenciaEmpresaService vigenciaEmpresaService;

    @Autowired
    private AltaEmpresaService altaEmpresaService;

    @Autowired
    private GastoAppRepository gastoAppRepository;

    @Autowired
    private IngresoEmpresaRepository ingresoEmpresaRepository;

    @Autowired
    private IncidenciaAppRepository incidenciaAppRepository;

    @GetMapping({"", "/", "/dashboard"})
    public String dashboard(Model model) {
        long totalEmpresas = empresaRepository.count();
        // Sumar ingresos y gastos (esto se podría hacer con @Query en repositorios para mayor eficiencia)
        double totalIngresos = 0;
        for (IngresoEmpresa i : ingresoEmpresaRepository.findAll()) totalIngresos += i.getImporte();

        double totalGastos = 0;
        for (GastoApp g : gastoAppRepository.findAll()) totalGastos += g.getImporte();

        long incidenciasPendientes = incidenciaAppRepository.findByEstado("PENDIENTE").size();
        long contratosVencidos = 0;
        long contratosPorVencer = 0;
        long pagosSinCobertura = 0;
        long contratosSinPlazo = 0;
        LocalDate hoy = LocalDate.now();
        for (Empresa empresa : empresaRepository.findAll()) {
            if (empresa.getVencimientoContrato() == null) contratosSinPlazo++;
            if (empresa.getVencimientoContrato() != null && empresa.getVencimientoContrato().isBefore(hoy)) contratosVencidos++;
            else if (empresa.getVencimientoContrato() != null && !empresa.getVencimientoContrato().isAfter(hoy.plusDays(30))) contratosPorVencer++;
            if (!vigenciaEmpresaService.pagoAlDia(empresa, hoy)) pagosSinCobertura++;
        }

        model.addAttribute("titulo", "Dashboard Super Admin");
        model.addAttribute("totalEmpresas", totalEmpresas);
        model.addAttribute("totalIngresos", totalIngresos);
        model.addAttribute("totalGastos", totalGastos);
        model.addAttribute("incidenciasPendientes", incidenciasPendientes);
        model.addAttribute("contratosVencidos", contratosVencidos);
        model.addAttribute("contratosPorVencer", contratosPorVencer);
        model.addAttribute("pagosSinCobertura", pagosSinCobertura);
        model.addAttribute("contratosSinPlazo", contratosSinPlazo);
        
        return "superadmin/dashboard";
    }

    // --- GESTIÓN DE EMPRESAS ---
    @GetMapping("/empresas")
    public String empresas(Model model) {
        Iterable<Empresa> empresas = empresaRepository.findAll();
        model.addAttribute("titulo", "Gestión de Empresas / Clientes");
        model.addAttribute("empresas", empresas);
        model.addAttribute("vigencia", vigenciaEmpresaService);
        model.addAttribute("hoy", LocalDate.now());
        return "superadmin/empresas";
    }

    @GetMapping("/empresas/{id}")
    public String detalleEmpresa(@PathVariable Long id, Model model, RedirectAttributes flash) {
        Empresa empresa = empresaRepository.findById(id).orElse(null);
        if (empresa == null) {
            flash.addFlashAttribute("error", "Empresa no encontrada.");
            return "redirect:/superadmin/empresas";
        }
        model.addAttribute("empresa", empresa);
        model.addAttribute("administradores", userRepository.findByEmpresaId(id).stream()
                .filter(usuario -> usuario.getRoles().stream().anyMatch(rol -> "ROLE_ADMIN".equals(rol.getNombre())))
                .collect(java.util.stream.Collectors.toList()));
        model.addAttribute("ultimaConexion", userRepository.findByEmpresaId(id).stream()
                .filter(usuario -> usuario.getUltimoAcceso() != null)
                .max(java.util.Comparator.comparing(User::getUltimoAcceso)).orElse(null));
        model.addAttribute("pagos", ingresoEmpresaRepository.findByEmpresaId(id));
        model.addAttribute("incidencias", incidenciaAppRepository.findByEmpresaId(id));
        model.addAttribute("estado", vigenciaEmpresaService.estado(empresa, LocalDate.now()));
        model.addAttribute("pagoAlDia", vigenciaEmpresaService.pagoAlDia(empresa, LocalDate.now()));
        model.addAttribute("titulo", "Empresa: " + empresa.getNombre());
        return "superadmin/empresa_detalle";
    }

    @PostMapping("/empresas/{id}/contrato")
    public String guardarContrato(@PathVariable Long id, @RequestParam String tipoContrato,
                                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicioContrato,
                                  @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate vencimientoContrato,
                                  @RequestParam BigDecimal importeContrato, RedirectAttributes flash) {
        Empresa empresa = empresaRepository.findById(id).orElse(null);
        if (empresa == null) return "redirect:/superadmin/empresas";
        if (!("SUSCRIPCION".equals(tipoContrato) || "COMPRA_TEMPORAL".equals(tipoContrato))
                || vencimientoContrato.isBefore(inicioContrato) || importeContrato.signum() < 0) {
            flash.addFlashAttribute("error", "Revisa el tipo de contrato, las fechas y el importe.");
            return "redirect:/superadmin/empresas/" + id;
        }
        empresa.setTipoContrato(tipoContrato);
        empresa.setInicioContrato(inicioContrato);
        empresa.setVencimientoContrato(vencimientoContrato);
        empresa.setImporteContrato(importeContrato);
        empresaRepository.save(empresa);
        flash.addFlashAttribute("success", "Contrato actualizado. El acceso se comprobará en cada petición.");
        return "redirect:/superadmin/empresas/" + id;
    }

    @PostMapping("/empresas/{empresaId}/administradores/{usuarioId}/estado")
    public String cambiarEstadoAdministrador(@PathVariable Long empresaId, @PathVariable Long usuarioId,
                                              RedirectAttributes flash) {
        User usuario = userRepository.findByIdWithEmpresa(usuarioId).orElse(null);
        if (usuario == null || usuario.getEmpresa() == null || !empresaId.equals(usuario.getEmpresa().getId())
                || usuario.getRoles().stream().noneMatch(rol -> "ROLE_ADMIN".equals(rol.getNombre()))) {
            flash.addFlashAttribute("error", "Administrador no encontrado en esta empresa.");
        } else {
            usuario.setActive(!usuario.isActive());
            userRepository.save(usuario);
            flash.addFlashAttribute("success", "Acceso del administrador actualizado.");
        }
        return "redirect:/superadmin/empresas/" + empresaId;
    }

    @GetMapping("/empresas/nueva")
    public String nuevaEmpresa(Model model) {
        model.addAttribute("altaEmpresa", new AltaEmpresaDTO());
        model.addAttribute("titulo", "Alta de empresa");
        return "superadmin/empresa_nueva";
    }

    @GetMapping("/empresas/{id}/editar")
    public String editarEmpresa(@PathVariable Long id, Model model, RedirectAttributes flash) {
        Empresa empresa = empresaRepository.findById(id).orElse(null);
        if (empresa == null) {
            flash.addFlashAttribute("error", "Empresa no encontrada.");
            return "redirect:/superadmin/empresas";
        }
        model.addAttribute("empresa", empresa);
        model.addAttribute("administrador", userRepository.findByEmpresaId(id).stream()
                .filter(usuario -> usuario.getRoles().stream().anyMatch(rol -> "ROLE_ADMIN".equals(rol.getNombre())))
                .min(java.util.Comparator.comparing(User::getId)).orElse(null));
        model.addAttribute("titulo", "Editar empresa");
        return "superadmin/empresa_editar";
    }

    @Transactional
    @PostMapping("/empresas/{id}/editar")
    public String guardarEmpresa(@PathVariable Long id,
            @RequestParam String nombre, @RequestParam String nombreFiscal,
            @RequestParam String nif, @RequestParam String direccion,
            @RequestParam(required = false) String codigoPostal,
            @RequestParam(required = false) String ciudad,
            @RequestParam(required = false) String provincia,
            @RequestParam(required = false) String telefono,
            @RequestParam String email,
            @RequestParam(required = false) String administradorNombre,
            @RequestParam(required = false) String administradorTelefono,
            @RequestParam(required = false) String administradorUsername,
            @RequestParam String tipoContrato,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicioContrato,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate vencimientoContrato,
            @RequestParam BigDecimal importeContrato, RedirectAttributes flash) {
        Empresa empresa = empresaRepository.findById(id).orElse(null);
        if (empresa == null) {
            flash.addFlashAttribute("error", "Empresa no encontrada.");
            return "redirect:/superadmin/empresas";
        }
        if (nombre.isBlank() || nombreFiscal.isBlank() || nif.isBlank() || direccion.isBlank()
                || email.isBlank() || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            flash.addFlashAttribute("error", "Completa los datos fiscales y escribe un correo válido.");
            return "redirect:/superadmin/empresas/" + id + "/editar";
        }
        if (empresaRepository.findByNombre(nombre.trim()).filter(otra -> !otra.getId().equals(id)).isPresent()) {
            flash.addFlashAttribute("error", "Ya existe una empresa con ese nombre.");
            return "redirect:/superadmin/empresas/" + id + "/editar";
        }
        User administrador = userRepository.findByEmpresaId(id).stream()
                .filter(usuario -> usuario.getRoles().stream().anyMatch(rol -> "ROLE_ADMIN".equals(rol.getNombre())))
                .min(java.util.Comparator.comparing(User::getId)).orElse(null);
        if (administrador != null && (administradorNombre == null || administradorNombre.isBlank()
                || administradorUsername == null || administradorUsername.isBlank()
                || administradorUsername.trim().length() > 30)) {
            flash.addFlashAttribute("error", "Completa el nombre y el usuario de acceso del administrador.");
            return "redirect:/superadmin/empresas/" + id + "/editar";
        }
        if (administrador != null && !administradorUsername.trim().equals(administrador.getUsername())
                && userRepository.existsByUsername(administradorUsername.trim())) {
            flash.addFlashAttribute("error", "El usuario de acceso ya existe.");
            return "redirect:/superadmin/empresas/" + id + "/editar";
        }
        if (!("SUSCRIPCION".equals(tipoContrato) || "COMPRA_TEMPORAL".equals(tipoContrato))
                || inicioContrato == null || vencimientoContrato == null
                || vencimientoContrato.isBefore(inicioContrato)
                || importeContrato == null || importeContrato.signum() < 0) {
            flash.addFlashAttribute("error", "Revisa el tipo de contrato, las fechas y el importe.");
            return "redirect:/superadmin/empresas/" + id + "/editar";
        }
        empresa.setNombre(nombre.trim());
        empresa.setNombreFiscal(nombreFiscal.trim());
        empresa.setCif(nif.trim());
        empresa.setDireccion(direccion.trim());
        empresa.setCodigoPostal(codigoPostal);
        empresa.setCiudad(ciudad);
        empresa.setProvincia(provincia);
        empresa.setTelefono(telefono);
        empresa.setEmail(email.trim());
        empresa.setTipoContrato(tipoContrato);
        empresa.setInicioContrato(inicioContrato);
        empresa.setVencimientoContrato(vencimientoContrato);
        empresa.setImporteContrato(importeContrato);
        empresaRepository.save(empresa);
        if (administrador != null) {
            administrador.setNombre(administradorNombre.trim());
            administrador.setTelefono(administradorTelefono);
            administrador.setUsername(administradorUsername.trim());
            administrador.setEmail(email.trim());
            userRepository.save(administrador);
        }
        flash.addFlashAttribute("success", "Datos de la empresa actualizados.");
        return "redirect:/superadmin/empresas/" + id;
    }

    @PostMapping("/empresas/nueva")
    public String crearEmpresa(@Valid @ModelAttribute("altaEmpresa") AltaEmpresaDTO altaEmpresa,
                               BindingResult result, Model model, RedirectAttributes flash) {
        if (result.hasErrors()) {
            model.addAttribute("titulo", "Alta de empresa");
            return "superadmin/empresa_nueva";
        }
        try {
            altaEmpresaService.crearEInvitar(altaEmpresa);
            flash.addFlashAttribute("success", "Empresa creada. Se ha enviado la invitación al administrador indicado.");
            return "redirect:/superadmin/empresas";
        } catch (IllegalArgumentException | IllegalStateException ex) {
            model.addAttribute("titulo", "Alta de empresa");
            model.addAttribute("error", ex.getMessage());
            return "superadmin/empresa_nueva";
        } catch (org.springframework.mail.MailAuthenticationException ex) {
            model.addAttribute("titulo", "Alta de empresa");
            model.addAttribute("error", "El servidor de correo rechazó la autenticación. Revisa MAIL_USER y MAIL_PASS en el servidor.");
            return "superadmin/empresa_nueva";
        } catch (javax.mail.MessagingException | org.springframework.mail.MailException ex) {
            model.addAttribute("titulo", "Alta de empresa");
            model.addAttribute("error", "No se pudo enviar la activación. Revisa la configuración SMTP.");
            return "superadmin/empresa_nueva";
        }
    }

    @PostMapping("/empresas/toggle-status")
    public String toggleStatusEmpresa(@RequestParam("id") Long id,
                                      @RequestParam(required = false) String motivo, RedirectAttributes flash) {
        Empresa empresa = empresaRepository.findById(id).orElse(null);
        if (empresa != null) {
            if (empresa.isActivo() && motivo != null && motivo.length() > 500) {
                flash.addFlashAttribute("error", "El motivo no puede superar 500 caracteres.");
                return "redirect:/superadmin/empresas/" + id;
            }
            empresa.setMotivoDesactivacion(empresa.isActivo()
                    ? (motivo == null || motivo.isBlank() ? "Desactivación manual" : motivo.trim()) : null);
            empresa.setActivo(!empresa.isActivo());
            empresaRepository.save(empresa);
            flash.addFlashAttribute("success", "Estado de la empresa actualizado correctamente.");
        } else {
            flash.addFlashAttribute("error", "No se encontró la empresa.");
        }
        return "redirect:/superadmin/empresas";
    }

    // --- GESTIÓN DE INGRESOS ---
    @GetMapping("/ingresos")
    public String listarIngresos(Model model) {
        model.addAttribute("titulo", "Control de Ingresos por Cliente");
        model.addAttribute("ingresos", ingresoEmpresaRepository.findAll());
        model.addAttribute("empresas", empresaRepository.findAll());
        model.addAttribute("nuevoIngreso", new IngresoEmpresa());
        return "superadmin/ingresos";
    }

    @PostMapping("/ingresos/guardar")
    public String guardarIngreso(@RequestParam("empresaId") Long empresaId, @RequestParam Double importe,
                                 @RequestParam String concepto,
                                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate coberturaHasta,
                                 RedirectAttributes flash) {
        Empresa e = empresaRepository.findById(empresaId).orElse(null);
        if (e != null && importe != null && importe > 0 && coberturaHasta != null) {
            IngresoEmpresa ingreso = new IngresoEmpresa();
            ingreso.setImporte(importe);
            ingreso.setConcepto(concepto);
            ingreso.setCoberturaHasta(coberturaHasta);
            ingreso.setEmpresa(e);
            ingresoEmpresaRepository.save(ingreso);
            if (e.getPagoCubiertoHasta() == null || coberturaHasta.isAfter(e.getPagoCubiertoHasta())) {
                e.setPagoCubiertoHasta(coberturaHasta);
                empresaRepository.save(e);
            }
            flash.addFlashAttribute("success", "Pago registrado correctamente.");
        } else {
            flash.addFlashAttribute("error", "Indica una empresa, un importe positivo y la cobertura del pago.");
        }
        return "redirect:/superadmin/ingresos";
    }

    // --- GESTIÓN DE GASTOS ---
    @GetMapping("/gastos")
    public String listarGastos(Model model) {
        model.addAttribute("titulo", "Control de Gastos (Servidor/Dominio)");
        model.addAttribute("gastos", gastoAppRepository.findAll());
        model.addAttribute("nuevoGasto", new GastoApp());
        return "superadmin/gastos";
    }

    @PostMapping("/gastos/guardar")
    public String guardarGasto(GastoApp gasto, RedirectAttributes flash) {
        gastoAppRepository.save(gasto);
        flash.addFlashAttribute("success", "Gasto registrado correctamente.");
        return "redirect:/superadmin/gastos";
    }

    // --- GESTIÓN DE INCIDENCIAS ---
    @GetMapping("/incidencias")
    public String listarIncidencias(Model model) {
        model.addAttribute("titulo", "Gestión de Incidencias");
        model.addAttribute("incidencias", incidenciaAppRepository.findAll());
        return "superadmin/incidencias";
    }

    @PostMapping("/incidencias/cambiar-estado")
    public String cambiarEstadoIncidencia(@RequestParam Long id, @RequestParam String estado, RedirectAttributes flash) {
        IncidenciaApp inc = incidenciaAppRepository.findById(id).orElse(null);
        if (inc != null && ("PENDIENTE".equals(estado) || "PROCESO".equals(estado) || "CERRADO".equals(estado))) {
            inc.setEstado(estado);
            inc.setActualizadaEn(new Date());
            incidenciaAppRepository.save(inc);
            flash.addFlashAttribute("success", "Estado de incidencia actualizado.");
        } else {
            flash.addFlashAttribute("error", "Incidencia o estado no válido.");
        }
        return "redirect:/superadmin/incidencias";
    }

    @GetMapping("/incidencias/{id}")
    public String detalleIncidencia(@PathVariable Long id, Model model, RedirectAttributes flash) {
        IncidenciaApp incidencia = incidenciaAppRepository.findById(id).orElse(null);
        if (incidencia == null) {
            flash.addFlashAttribute("error", "Incidencia no encontrada.");
            return "redirect:/superadmin/incidencias";
        }
        model.addAttribute("incidencia", incidencia);
        model.addAttribute("titulo", "Incidencia #" + id);
        return "superadmin/incidencia_detalle";
    }

    @PostMapping("/incidencias/{id}")
    public String responderIncidencia(@PathVariable Long id, @RequestParam String estado,
                                      @RequestParam String respuesta, RedirectAttributes flash) {
        IncidenciaApp incidencia = incidenciaAppRepository.findById(id).orElse(null);
        if (incidencia == null || !("PENDIENTE".equals(estado) || "PROCESO".equals(estado) || "CERRADO".equals(estado))
                || respuesta.length() > 4000) {
            flash.addFlashAttribute("error", "Revisa el estado y la respuesta de la incidencia.");
            return "redirect:/superadmin/incidencias/" + id;
        }
        incidencia.setEstado(estado);
        incidencia.setRespuesta(respuesta.trim());
        incidencia.setActualizadaEn(new Date());
        incidenciaAppRepository.save(incidencia);
        flash.addFlashAttribute("success", "Incidencia actualizada.");
        return "redirect:/superadmin/incidencias/" + id;
    }
}
