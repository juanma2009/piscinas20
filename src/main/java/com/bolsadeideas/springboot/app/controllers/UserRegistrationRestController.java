package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.dto.UserCreationDTO;
import com.bolsadeideas.springboot.app.models.service.IRoleService;
import com.bolsadeideas.springboot.app.models.service.PermisosUsuario;
import com.bolsadeideas.springboot.app.models.service.ReglasGestionUsuarios;
import com.bolsadeideas.springboot.app.util.TenantContext;
import com.bolsadeideas.springboot.app.models.service.InvitacionUsuarioService;
import com.bolsadeideas.springboot.app.models.service.InvitacionUsuarioService.Invitacion;
import com.bolsadeideas.springboot.app.models.service.ResultadoEnvio;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * P-145: alta de usuarios de empresa (PENDIENTE de activacion) y su enlace de activacion. Solo ROLE_ADMIN de la
 * empresa (SecurityConfig). Los errores salen siempre como JSON {@code {"message": ...}} (UserApiErrorAdvice).
 * El enlace y el token nunca se registran en el log.
 */
@RestController
@RequestMapping("/api/users")
public class UserRegistrationRestController {

    private final InvitacionUsuarioService invitaciones;
    private final UserRepository usuarios;
    private final IRoleService roleService;
    private final ReglasGestionUsuarios reglas;

    public UserRegistrationRestController(InvitacionUsuarioService invitaciones, UserRepository usuarios,
                                          IRoleService roleService, ReglasGestionUsuarios reglas) {
        this.invitaciones = invitaciones;
        this.usuarios = usuarios;
        this.roleService = roleService;
        this.reglas = reglas;
    }

    /**
     * P-134 fase 2c: un no administrador con Usuarios solo reenvía o copia el enlace de activación de usuarios que
     * puede gestionar (nunca de un Administrador pendiente: el enlace permite poner su contraseña). Si el usuario no
     * es de la empresa actual no se hace nada aquí: el servicio responde 404.
     */
    private void exigirGestionarPendiente(Long id) {
        if (PermisosUsuario.esAdministrador()) {
            return;
        }
        Long empresaId = TenantContext.getCurrentTenant();
        if (empresaId == null) {
            throw new AccessDeniedException("Empresa no identificada");
        }
        usuarios.findByIdAndEmpresaId(id, empresaId).ifPresent(u -> reglas.exigirGestionar(u, false));
    }

    @PostMapping("/crear-pendiente")
    public ResponseEntity<Map<String, Object>> createUserPending(@RequestBody UserCreationDTO dto, Authentication authentication) {
        if (authentication == null) {
            throw new AccessDeniedException("Sin sesión");
        }
        if (!PermisosUsuario.esAdministrador()) {
            // P-134 fase 2c: un no administrador no da roles con permisos que él no tiene (400 con el motivo).
            reglas.comprobarRolesAsignables(roleService.validarAsignables(dto == null ? null : dto.getRoles()), false);
        }
        // 1) Se guarda (y se confirma) el usuario con su token; 2) despues se intenta el envio, que nunca lanza.
        Invitacion invitacion = invitaciones.crearPendiente(dto, authentication.getName());
        ResultadoEnvio envio = invitaciones.enviarActivacion(invitacion);

        Map<String, Object> body = new LinkedHashMap<>();
        if (envio.enviado()) {
            body.put("message", "Usuario creado. Se ha enviado el email de activación.");
            body.put("emailEnviado", true);
        } else {
            body.put("message", "Usuario creado, pero el email no se pudo enviar");
            body.put("emailEnviado", false);
            body.put("motivo", envio.motivo());
        }
        body.put("userId", invitacion.userId());
        return ResponseEntity.ok(body);
    }

    @PostMapping("/{id}/reenviar-activacion")
    public ResponseEntity<Map<String, Object>> reenviarActivacion(@PathVariable Long id) {
        exigirGestionarPendiente(id);
        Invitacion invitacion = invitaciones.regenerarToken(id);
        ResultadoEnvio envio = invitaciones.enviarActivacion(invitacion);

        Map<String, Object> body = new LinkedHashMap<>();
        if (envio.enviado()) {
            body.put("message", "Enlace de activación reenviado.");
            body.put("emailEnviado", true);
        } else {
            body.put("message", "Se ha generado un enlace nuevo, pero el email no se pudo enviar");
            body.put("emailEnviado", false);
            body.put("motivo", envio.motivo());
        }
        return ResponseEntity.ok(body);
    }

    @PostMapping("/{id}/enlace-activacion")
    public ResponseEntity<Map<String, Object>> enlaceActivacion(@PathVariable Long id) {
        exigirGestionarPendiente(id);
        Invitacion invitacion = invitaciones.regenerarToken(id);

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("enlace", invitaciones.enlace(invitacion.tokenPlano()));
        body.put("caduca", invitacion.caduca().atZone(ZoneId.systemDefault()).toOffsetDateTime()
                .format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        body.put("message", "Enlace generado. Caduca en 24 horas. El enlace enviado antes por email ya no sirve.");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
