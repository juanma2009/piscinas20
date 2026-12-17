package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.ActivationTokenRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.dto.UserCreationDTO;
import com.bolsadeideas.springboot.app.models.entity.ActivationToken;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Role;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.entity.UserStatus;
import com.bolsadeideas.springboot.app.util.SecurityUtils;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** P-145: regenerar el token reutiliza la fila, aisla por empresa y valida el alta antes de guardar. */
class InvitacionUsuarioServiceTest {

    private UserRepository usuarios;
    private IRoleService roleService;
    private ActivationTokenRepository tokens;
    private CorreoService correo;
    private InvitacionUsuarioService servicio;

    @BeforeEach
    void preparar() {
        usuarios = mock(UserRepository.class);
        roleService = mock(IRoleService.class);
        tokens = mock(ActivationTokenRepository.class);
        correo = mock(CorreoService.class);
        PasswordEncoder passwords = mock(PasswordEncoder.class);
        when(passwords.encode(anyString())).thenReturn("hash");
        when(tokens.save(any(ActivationToken.class))).thenAnswer(i -> i.getArgument(0));
        servicio = new InvitacionUsuarioService(usuarios, tokens, passwords, correo, roleService, "https://app.test/");
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    private static User pendiente(Long id, Long empresaId) {
        Empresa e = new Empresa();
        e.setId(empresaId);
        User u = new User();
        u.setId(id);
        u.setUsername("u" + id);
        u.setEmail("ana@example.test");
        u.setNombre("Ana");
        u.setEmpresa(e);
        u.setActive(false);
        u.setStatus(UserStatus.PENDIENTE_ACTIVACION);
        return u;
    }

    @Test
    void regenerarReutilizaLaFilaExistenteConHashNuevo() {
        TenantContext.setCurrentTenant(1L);
        User u = pendiente(5L, 1L);
        when(usuarios.findByIdAndEmpresaId(5L, 1L)).thenReturn(Optional.of(u));
        ActivationToken existente = new ActivationToken("hash-viejo", u, LocalDateTime.now().minusHours(1));
        existente.setId(33L);
        existente.setUsed(true);
        when(tokens.findByUserId(5L)).thenReturn(Optional.of(existente));

        InvitacionUsuarioService.Invitacion inv = servicio.regenerarToken(5L);

        ArgumentCaptor<ActivationToken> captor = ArgumentCaptor.forClass(ActivationToken.class);
        verify(tokens).save(captor.capture());
        ActivationToken guardado = captor.getValue();
        assertEquals(33L, guardado.getId());
        assertNotEquals("hash-viejo", guardado.getTokenHash());
        assertEquals(SecurityUtils.hashToken(inv.tokenPlano()), guardado.getTokenHash());
        assertFalse(guardado.isUsed());
        assertTrue(guardado.getExpiryDate().isAfter(LocalDateTime.now().plusHours(23)));
        assertEquals("https://app.test/activar-cuenta?token=" + inv.tokenPlano(), servicio.enlace(inv.tokenPlano()));
        assertFalse(inv.toString().contains(inv.tokenPlano()));
    }

    @Test
    void regenerarCreaLaFilaSiNoHabia() {
        TenantContext.setCurrentTenant(1L);
        User u = pendiente(5L, 1L);
        when(usuarios.findByIdAndEmpresaId(5L, 1L)).thenReturn(Optional.of(u));
        when(tokens.findByUserId(5L)).thenReturn(Optional.empty());

        servicio.regenerarToken(5L);

        ArgumentCaptor<ActivationToken> captor = ArgumentCaptor.forClass(ActivationToken.class);
        verify(tokens).save(captor.capture());
        assertNull(captor.getValue().getId());
        assertSame(u, captor.getValue().getUser());
    }

    @Test
    void regenerarUsaLaEmpresaDelTenantYNoVeOtras() {
        TenantContext.setCurrentTenant(2L);
        when(usuarios.findByIdAndEmpresaId(5L, 2L)).thenReturn(Optional.empty());

        assertThrows(UsuarioNoEncontradoException.class, () -> servicio.regenerarToken(5L));
        verify(usuarios).findByIdAndEmpresaId(5L, 2L);
        verify(tokens, never()).save(any());
        verifyNoInteractions(correo);
    }

    @Test
    void regenerarRechazaUsuarioActivo() {
        TenantContext.setCurrentTenant(1L);
        User u = pendiente(5L, 1L);
        u.setStatus(UserStatus.ACTIVO);
        u.setActive(true);
        when(usuarios.findByIdAndEmpresaId(5L, 1L)).thenReturn(Optional.of(u));

        assertThrows(UsuarioNoPendienteException.class, () -> servicio.regenerarToken(5L));
        verify(tokens, never()).save(any());
    }

    @Test
    void altaConEmailInvalidoNoGuardaNada() {
        User admin = pendiente(1L, 1L);
        when(usuarios.findByUsername("admin")).thenReturn(admin);
        UserCreationDTO dto = new UserCreationDTO();
        dto.setUsername("nuevo");
        dto.setEmail("no-es-un-email");

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> servicio.crearPendiente(dto, "admin"));
        assertTrue(ex.getMessage().contains("email válido"));
        verify(usuarios, never()).save(any());
        verify(tokens, never()).save(any());
    }

    @Test
    void enviarActivacionPasaElEnlaceYLaEmpresaAlCorreo() {
        when(correo.enviar(eq(TipoCorreo.ACTIVACION), eq(1L), eq("ana@example.test"), anyString(), anyString()))
                .thenReturn(ResultadoEnvio.ok());
        InvitacionUsuarioService.Invitacion inv = new InvitacionUsuarioService.Invitacion(5L, 1L, "ana@example.test",
                "Ana <b>", "tok123", LocalDateTime.now());

        assertTrue(servicio.enviarActivacion(inv).enviado());
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(correo).enviar(eq(TipoCorreo.ACTIVACION), eq(1L), eq("ana@example.test"), eq(ActivacionEmail.ASUNTO), html.capture());
        assertTrue(html.getValue().contains("https://app.test/activar-cuenta?token=tok123"));
        assertTrue(html.getValue().contains("Ana &lt;b&gt;"));
    }

    // --- Reenviar contraseña desde el superadministrador ---

    private static User administrador(Long id, Long empresaId, UserStatus status, boolean activo) {
        User u = pendiente(id, empresaId);
        u.setStatus(status);
        u.setActive(activo);
        Role admin = new Role();
        admin.setNombre(Role.ADMIN);
        u.addRole(admin);
        return u;
    }

    @Test
    void superadminRegeneraElEnlaceDeUnAdministradorPendienteSinEmpresaEnSesion() {
        User u = administrador(5L, 1L, UserStatus.PENDIENTE_ACTIVACION, false);
        when(usuarios.findByIdWithEmpresa(5L)).thenReturn(Optional.of(u));
        when(tokens.findByUserId(5L)).thenReturn(Optional.empty());

        InvitacionUsuarioService.AccesoAdministrador acceso = servicio.regenerarTokenAdministrador(1L, 5L);

        assertFalse(acceso.restablecer());
        assertEquals(1L, acceso.invitacion().empresaId());
        ArgumentCaptor<ActivationToken> captor = ArgumentCaptor.forClass(ActivationToken.class);
        verify(tokens).save(captor.capture());
        assertEquals(SecurityUtils.hashToken(acceso.invitacion().tokenPlano()), captor.getValue().getTokenHash());
        assertFalse(captor.getValue().isUsed());
        verify(usuarios, never()).findByIdAndEmpresaId(any(), any());
    }

    @Test
    void superadminEnviaContrasenaNuevaAUnAdministradorActivoSinTocarSuCuenta() {
        User u = administrador(5L, 1L, UserStatus.ACTIVO, true);
        when(usuarios.findByIdWithEmpresa(5L)).thenReturn(Optional.of(u));

        InvitacionUsuarioService.AccesoAdministrador acceso = servicio.regenerarTokenAdministrador(1L, 5L);

        assertTrue(acceso.restablecer());
        verify(tokens).save(any(ActivationToken.class));
        assertEquals(UserStatus.ACTIVO, u.getStatus());
        assertTrue(u.isActive());
        verify(usuarios, never()).save(any());
    }

    @Test
    void superadminNoEnviaAUnAdministradorDesactivadoNiBloqueado() {
        User desactivado = administrador(5L, 1L, UserStatus.ACTIVO, false);
        when(usuarios.findByIdWithEmpresa(5L)).thenReturn(Optional.of(desactivado));
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> servicio.regenerarTokenAdministrador(1L, 5L));
        assertTrue(ex.getMessage().contains("desactivado"));

        User bloqueado = administrador(6L, 1L, UserStatus.BLOQUEADO, true);
        when(usuarios.findByIdWithEmpresa(6L)).thenReturn(Optional.of(bloqueado));
        assertThrows(IllegalStateException.class, () -> servicio.regenerarTokenAdministrador(1L, 6L));

        verify(tokens, never()).save(any());
    }

    @Test
    void superadminSoloVeAdministradoresDeEsaEmpresa() {
        User deOtraEmpresa = administrador(5L, 2L, UserStatus.ACTIVO, true);
        when(usuarios.findByIdWithEmpresa(5L)).thenReturn(Optional.of(deOtraEmpresa));
        assertThrows(UsuarioNoEncontradoException.class, () -> servicio.regenerarTokenAdministrador(1L, 5L));

        User noAdministrador = pendiente(6L, 1L);
        when(usuarios.findByIdWithEmpresa(6L)).thenReturn(Optional.of(noAdministrador));
        assertThrows(UsuarioNoEncontradoException.class, () -> servicio.regenerarTokenAdministrador(1L, 6L));

        when(usuarios.findByIdWithEmpresa(7L)).thenReturn(Optional.empty());
        assertThrows(UsuarioNoEncontradoException.class, () -> servicio.regenerarTokenAdministrador(1L, 7L));

        verify(tokens, never()).save(any());
    }

    @Test
    void superadminNoGeneraEnlaceSiElAdministradorNoTieneCorreo() {
        User u = administrador(5L, 1L, UserStatus.ACTIVO, true);
        u.setEmail(" ");
        when(usuarios.findByIdWithEmpresa(5L)).thenReturn(Optional.of(u));

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> servicio.regenerarTokenAdministrador(1L, 5L));
        assertTrue(ex.getMessage().contains("correo válido"));
        verify(tokens, never()).save(any());
    }

    @Test
    void enviarContrasenaNuevaUsaSuTipoAsuntoYEnlace() {
        when(correo.enviar(any(), any(), anyString(), anyString(), anyString())).thenReturn(ResultadoEnvio.ok());
        InvitacionUsuarioService.Invitacion inv = new InvitacionUsuarioService.Invitacion(5L, 1L, "ana@example.test",
                "Ana", "tok123", LocalDateTime.now());

        assertTrue(servicio.enviarAccesoAdministrador(new InvitacionUsuarioService.AccesoAdministrador(inv, true)).enviado());

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(correo).enviar(eq(TipoCorreo.RESTABLECER_CONTRASENA), eq(1L), eq("ana@example.test"),
                eq(ActivacionEmail.ASUNTO_RESTABLECER), html.capture());
        assertTrue(html.getValue().contains("https://app.test/activar-cuenta?token=tok123"));
        assertTrue(html.getValue().contains("contraseña actual sigue funcionando"));
    }

    @Test
    void enviarAccesoDeUnPendienteEsElCorreoDeActivacion() {
        when(correo.enviar(any(), any(), anyString(), anyString(), anyString())).thenReturn(ResultadoEnvio.ok());
        InvitacionUsuarioService.Invitacion inv = new InvitacionUsuarioService.Invitacion(5L, 1L, "ana@example.test",
                "Ana", "tok123", LocalDateTime.now());

        servicio.enviarAccesoAdministrador(new InvitacionUsuarioService.AccesoAdministrador(inv, false));

        verify(correo).enviar(eq(TipoCorreo.ACTIVACION), eq(1L), eq("ana@example.test"), eq(ActivacionEmail.ASUNTO), anyString());
    }
}
