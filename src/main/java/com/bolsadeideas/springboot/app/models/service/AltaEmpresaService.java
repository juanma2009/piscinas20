package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.ActivationTokenRepository;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.dto.AltaEmpresaDTO;
import com.bolsadeideas.springboot.app.models.entity.ActivationToken;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.entity.UserStatus;
import com.bolsadeideas.springboot.app.util.SecurityUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Alta de empresa desde superadmin. P-145 1b (decisión provisional P4): se guarda la empresa y su administrador
 * PENDIENTE en una transacción ({@link #crear}) y el email de invitación se envía después del commit
 * ({@link #enviarInvitacion}); si el email falla, la empresa y el administrador quedan creados y el controlador avisa.
 */
@Service
public class AltaEmpresaService {

    /** Datos de la empresa recién creada. Lleva el token en claro: no se registra en el log ni se guarda. */
    public record AltaCreada(Long empresaId, Long adminId, String email, String nombre, String tokenPlano) {
        @Override
        public String toString() {
            return "AltaCreada[empresaId=" + empresaId + ", adminId=" + adminId + "]";
        }
    }

    private final EmpresaRepository empresas;
    private final UserRepository usuarios;
    private final RoleRepository roles;
    private final ActivationTokenRepository tokens;
    private final PasswordEncoder passwords;
    private final CorreoService correo;
    private final String baseUrl;

    public AltaEmpresaService(EmpresaRepository empresas, UserRepository usuarios, RoleRepository roles,
                             ActivationTokenRepository tokens, PasswordEncoder passwords, CorreoService correo,
                             @Value("${app.base-url:http://localhost:8080}") String baseUrl) {
        this.empresas = empresas;
        this.usuarios = usuarios;
        this.roles = roles;
        this.tokens = tokens;
        this.passwords = passwords;
        this.correo = correo;
        this.baseUrl = baseUrl;
    }

    @Transactional(rollbackFor = Exception.class)
    public AltaCreada crear(AltaEmpresaDTO dto) {
        if (!("SUSCRIPCION".equals(dto.getTipoContrato()) || "COMPRA_TEMPORAL".equals(dto.getTipoContrato()))
                || dto.getInicioContrato() == null || dto.getVencimientoContrato() == null
                || dto.getVencimientoContrato().isBefore(dto.getInicioContrato())
                || dto.getImporteContrato() == null || dto.getImporteContrato().signum() < 0) {
            throw new IllegalArgumentException("Indica un contrato válido con fecha de inicio, vencimiento e importe.");
        }
        if (empresas.findByNombre(dto.getNombre().trim()).isPresent()) throw new IllegalArgumentException("Ya existe una empresa con ese nombre.");
        if (usuarios.existsByUsername(dto.getAdministradorUsername().trim())) throw new IllegalArgumentException("El usuario de acceso ya existe.");
        Role admin = roles.findByNombre("ROLE_ADMIN");
        if (admin == null) throw new IllegalStateException("Falta configurar el rol ROLE_ADMIN.");

        Empresa empresa = new Empresa();
        empresa.setNombre(dto.getNombre().trim());
        empresa.setNombreFiscal(dto.getNombreFiscal().trim());
        empresa.setCif(dto.getNif().trim());
        empresa.setDireccion(dto.getDireccion().trim());
        empresa.setCodigoPostal(dto.getCodigoPostal());
        empresa.setCiudad(dto.getCiudad());
        empresa.setProvincia(dto.getProvincia());
        empresa.setTelefono(dto.getTelefono());
        empresa.setEmail(dto.getEmail().trim());
        empresa.setActivo(true);
        empresa.setTipoContrato(dto.getTipoContrato());
        empresa.setInicioContrato(dto.getInicioContrato());
        empresa.setVencimientoContrato(dto.getVencimientoContrato());
        empresa.setImporteContrato(dto.getImporteContrato());
        empresa = empresas.save(empresa);

        User usuario = new User();
        usuario.setEmpresa(empresa);
        usuario.setUsername(dto.getAdministradorUsername().trim());
        usuario.setNombre(dto.getAdministradorNombre().trim());
        usuario.setTelefono(dto.getAdministradorTelefono());
        usuario.setEmail(dto.getEmail().trim());
        usuario.setPassword(passwords.encode(UUID.randomUUID().toString()));
        usuario.setActive(false);
        usuario.setStatus(UserStatus.PENDIENTE_ACTIVACION);
        usuario.addRole(admin);
        usuario = usuarios.save(usuario);

        String token = SecurityUtils.generateSecureToken();
        tokens.save(new ActivationToken(SecurityUtils.hashToken(token), usuario, LocalDateTime.now().plusHours(24)));
        return new AltaCreada(empresa.getId(), usuario.getId(), usuario.getEmail(), usuario.getNombre(), token);
    }

    /**
     * Envía la invitación al administrador de la empresa nueva. Llamar después del commit de {@link #crear}.
     * Es un envío de plataforma (sin empresa en el registro ni remitente de empresa). Nunca lanza.
     */
    public ResultadoEnvio enviarInvitacion(AltaCreada alta) {
        String html = ActivacionEmail.html(alta.nombre(), ActivacionEmail.enlace(baseUrl, alta.tokenPlano()));
        return correo.enviar(TipoCorreo.ALTA_EMPRESA, null, alta.email(), ActivacionEmail.ASUNTO, html);
    }
}
