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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.mail.MessagingException;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
public class AltaEmpresaService {
    private final EmpresaRepository empresas;
    private final UserRepository usuarios;
    private final RoleRepository roles;
    private final ActivationTokenRepository tokens;
    private final PasswordEncoder passwords;
    private final EmailService email;

    public AltaEmpresaService(EmpresaRepository empresas, UserRepository usuarios, RoleRepository roles,
                             ActivationTokenRepository tokens, PasswordEncoder passwords, EmailService email) {
        this.empresas = empresas;
        this.usuarios = usuarios;
        this.roles = roles;
        this.tokens = tokens;
        this.passwords = passwords;
        this.email = email;
    }

    @Transactional(rollbackFor = Exception.class)
    public void crearEInvitar(AltaEmpresaDTO dto) throws MessagingException {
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
        email.verificarConfiguracionInvitaciones();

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
        email.enviarEmailActivacion(usuario.getEmail(), usuario.getNombre(), token);
    }
}
