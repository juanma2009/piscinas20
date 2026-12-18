package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.ActivationTokenRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.dto.UserCreationDTO;
import com.bolsadeideas.springboot.app.models.entity.ActivationToken;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.entity.UserStatus;
import com.bolsadeideas.springboot.app.util.SecurityUtils;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * P-145: alta de usuarios de empresa como PENDIENTE_ACTIVACION y gestion de su enlace de activacion.
 *
 * <p>Guardar ({@link #crearPendiente}, {@link #regenerarToken}) y enviar ({@link #enviarActivacion}) van por
 * separado: el envio se hace despues del commit, asi un fallo del correo nunca deshace el alta.</p>
 */
@Service
public class InvitacionUsuarioService {

    static final int HORAS_VALIDEZ = 24;
    static final String USUARIO_REPETIDO = "El nombre de usuario ya está registrado en el sistema.";
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final UserRepository usuarios;
    private final ActivationTokenRepository tokens;
    private final PasswordEncoder passwords;
    private final CorreoService correo;
    private final IRoleService roleService;
    private final String baseUrl;

    public InvitacionUsuarioService(UserRepository usuarios, ActivationTokenRepository tokens,
                                    PasswordEncoder passwords, CorreoService correo, IRoleService roleService,
                                    @Value("${app.base-url:http://localhost:8080}") String baseUrl) {
        this.usuarios = usuarios;
        this.roleService = roleService;
        this.tokens = tokens;
        this.passwords = passwords;
        this.correo = correo;
        this.baseUrl = baseUrl;
    }

    /**
     * Datos de un enlace de activacion recien generado. Contiene el token en claro: no se registra en el log ni
     * se guarda (en BD solo queda el hash).
     */
    public record Invitacion(Long userId, Long empresaId, String email, String nombre, String tokenPlano,
                             LocalDateTime caduca) {
        @Override
        public String toString() {
            return "Invitacion[userId=" + userId + ", empresaId=" + empresaId + "]";
        }
    }

    /**
     * Valida y guarda el usuario PENDIENTE en la empresa del administrador autenticado, con su token. No envia nada.
     *
     * @throws IllegalArgumentException con un texto para el administrador si los datos no son validos (no se guarda nada)
     */
    @Transactional(rollbackFor = Exception.class)
    public Invitacion crearPendiente(UserCreationDTO dto, String usernameAdmin) {
        User admin = usernameAdmin == null ? null : usuarios.findByUsername(usernameAdmin);
        if (admin == null || admin.getEmpresa() == null) {
            throw new IllegalArgumentException("El administrador no tiene una empresa asignada.");
        }
        if (dto == null || dto.getUsername() == null || dto.getUsername().isBlank()) {
            throw new IllegalArgumentException("Indica el nombre de usuario.");
        }
        String username = dto.getUsername().trim();
        if (username.length() > 30) {
            throw new IllegalArgumentException("El nombre de usuario no puede tener más de 30 caracteres.");
        }
        if (usuarios.existsByUsername(username)) {
            throw new IllegalArgumentException(USUARIO_REPETIDO);
        }
        String email = dto.getEmail() == null ? "" : dto.getEmail().trim();
        if (email.isEmpty() || !EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException("Indica un email válido: se usa para enviar el enlace de activación.");
        }
        // P-134: cualquier rol activo salvo ROLE_SUPER_ADMIN (RoleValidacionException es IllegalArgumentException).
        Set<Role> rolesElegidos = roleService.validarAsignables(dto.getRoles());
        roleService.comprobarCambioAdministrador(Set.of(), rolesElegidos, esAdministrador(admin));

        User nuevo = new User();
        nuevo.setUsername(username);
        nuevo.setEmpresa(admin.getEmpresa());
        nuevo.setEmail(email);
        nuevo.setNombre(dto.getNombre());
        nuevo.setApellido(dto.getApellido());
        nuevo.setPuesto(dto.getPuesto());
        nuevo.setTwoFactorEnabled(dto.isTwoFactorEnabled());
        nuevo.setStatus(UserStatus.PENDIENTE_ACTIVACION);
        nuevo.setActive(false);
        // Contrasena aleatoria inutilizable: la real la pone el usuario al activar la cuenta.
        nuevo.setPassword(passwords.encode(UUID.randomUUID().toString()));
        rolesElegidos.forEach(nuevo::addRole);
        User guardado;
        try {
            // existsByUsername pasa por el tenantFilter y no ve los usuarios de otras empresas; el nombre de usuario
            // es unico en toda la plataforma, asi que la restriccion de BD es la comprobacion definitiva.
            guardado = usuarios.saveAndFlush(nuevo);
        } catch (DataIntegrityViolationException e) {
            throw new IllegalArgumentException(USUARIO_REPETIDO, e);
        }

        String tokenPlano = SecurityUtils.generateSecureToken();
        LocalDateTime caduca = caducidad();
        tokens.save(new ActivationToken(SecurityUtils.hashToken(tokenPlano), guardado, caduca));
        return new Invitacion(guardado.getId(), admin.getEmpresa().getId(), guardado.getEmail(), guardado.getNombre(),
                tokenPlano, caduca);
    }

    /** Envia el email de activacion. Llamar fuera de la transaccion (despues del commit). Nunca lanza. */
    public ResultadoEnvio enviarActivacion(Invitacion invitacion) {
        String html = ActivacionEmail.html(invitacion.nombre(), enlace(invitacion.tokenPlano()));
        return correo.enviar(TipoCorreo.ACTIVACION, invitacion.empresaId(), invitacion.email(), ActivacionEmail.ASUNTO, html);
    }

    /**
     * Genera un token nuevo para un usuario PENDIENTE de la empresa actual (TenantContext) y anula el anterior,
     * reutilizando su fila de {@code activation_tokens}.
     *
     * @throws UsuarioNoEncontradoException si no existe o es de otra empresa
     * @throws UsuarioNoPendienteException  si ya no esta pendiente de activacion
     */
    @Transactional(rollbackFor = Exception.class)
    public Invitacion regenerarToken(Long userId) {
        Long empresaId = TenantContext.requireTenant();
        User usuario = usuarios.findByIdAndEmpresaId(userId, empresaId).orElseThrow(UsuarioNoEncontradoException::new);
        if (usuario.getStatus() != UserStatus.PENDIENTE_ACTIVACION) {
            throw new UsuarioNoPendienteException();
        }
        return nuevoToken(usuario, empresaId);
    }

    /**
     * Enlace generado por el superadministrador para un administrador de empresa. {@code restablecer} es true si el
     * administrador ya tenia la cuenta activa (el enlace sirve para poner una contraseña nueva).
     */
    public record AccesoAdministrador(Invitacion invitacion, boolean restablecer) {
    }

    /**
     * Superadministrador: enlace nuevo para que un administrador de la empresa ponga su contraseña. Si esta pendiente
     * es su enlace de activacion; si ya estaba activo sirve para poner una contraseña nueva (la actual sigue valiendo
     * hasta que la cambie). No usa TenantContext: lo llama la instancia superadmin, que no tiene empresa.
     *
     * @throws UsuarioNoEncontradoException si no existe, es de otra empresa o no es administrador
     * @throws IllegalStateException        con un texto para el superadministrador si esta desactivado o no tiene email
     */
    @Transactional(rollbackFor = Exception.class)
    public AccesoAdministrador regenerarTokenAdministrador(Long empresaId, Long userId) {
        User usuario = usuarios.findByIdWithEmpresa(userId)
                .filter(u -> u.getEmpresa() != null && u.getEmpresa().getId().equals(empresaId) && esAdministrador(u))
                .orElseThrow(UsuarioNoEncontradoException::new);
        boolean pendiente = usuario.getStatus() == UserStatus.PENDIENTE_ACTIVACION;
        // La pagina de activacion deja el usuario activo: no se envia a quien el superadministrador ha desactivado.
        if (!pendiente && (!usuario.isActive() || usuario.getStatus() == UserStatus.BLOQUEADO)) {
            throw new IllegalStateException("El administrador tiene el acceso desactivado. Actívalo antes de enviarle la contraseña.");
        }
        String email = usuario.getEmail() == null ? "" : usuario.getEmail().trim();
        if (!EMAIL.matcher(email).matches()) {
            throw new IllegalStateException("El administrador no tiene un correo válido. Corrígelo en «Editar datos» y vuelve a intentarlo.");
        }
        return new AccesoAdministrador(nuevoToken(usuario, empresaId), !pendiente);
    }

    /** Envia el enlace de {@link #regenerarTokenAdministrador}. Llamar despues del commit. Nunca lanza. */
    public ResultadoEnvio enviarAccesoAdministrador(AccesoAdministrador acceso) {
        Invitacion invitacion = acceso.invitacion();
        if (!acceso.restablecer()) {
            return enviarActivacion(invitacion);
        }
        String html = ActivacionEmail.htmlRestablecer(invitacion.nombre(), enlace(invitacion.tokenPlano()));
        return correo.enviar(TipoCorreo.RESTABLECER_CONTRASENA, invitacion.empresaId(), invitacion.email(),
                ActivacionEmail.ASUNTO_RESTABLECER, html);
    }

    /** Genera un token nuevo para el usuario y anula el anterior, reutilizando su fila de {@code activation_tokens}. */
    private Invitacion nuevoToken(User usuario, Long empresaId) {
        String tokenPlano = SecurityUtils.generateSecureToken();
        LocalDateTime caduca = caducidad();
        ActivationToken token = tokens.findByUserId(usuario.getId()).orElseGet(ActivationToken::new);
        token.setUser(usuario);
        token.setTokenHash(SecurityUtils.hashToken(tokenPlano));
        token.setExpiryDate(caduca);
        token.setUsed(false);
        tokens.save(token);
        return new Invitacion(usuario.getId(), empresaId, usuario.getEmail(), usuario.getNombre(), tokenPlano, caduca);
    }

    /** Administrador activo (para la regla "solo un Administrador da o quita Administrador"). */
    private static boolean esAdministrador(User user) {
        return user.getRoles() != null
                && user.getRoles().stream().anyMatch(r -> Role.ADMIN.equals(r.getNombre()) && r.isEstado());
    }

    public String enlace(String tokenPlano) {
        return ActivacionEmail.enlace(baseUrl, tokenPlano);
    }

    private static LocalDateTime caducidad() {
        return LocalDateTime.now().plusHours(HORAS_VALIDEZ).truncatedTo(ChronoUnit.SECONDS);
    }
}
