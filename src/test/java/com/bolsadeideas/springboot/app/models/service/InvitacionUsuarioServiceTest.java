package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.ActivationTokenRepository;
import com.bolsadeideas.springboot.app.models.dao.RoleRepository;
import com.bolsadeideas.springboot.app.models.dao.UserRepository;
import com.bolsadeideas.springboot.app.models.dto.UserCreationDTO;
import com.bolsadeideas.springboot.app.models.entity.ActivationToken;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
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
    private RoleRepository roles;
    private ActivationTokenRepository tokens;
    private CorreoService correo;
    private InvitacionUsuarioService servicio;

    @BeforeEach
    void preparar() {
        usuarios = mock(UserRepository.class);
        roles = mock(RoleRepository.class);
        tokens = mock(ActivationTokenRepository.class);
        correo = mock(CorreoService.class);
        PasswordEncoder passwords = mock(PasswordEncoder.class);
        when(passwords.encode(anyString())).thenReturn("hash");
        when(tokens.save(any(ActivationToken.class))).thenAnswer(i -> i.getArgument(0));
        servicio = new InvitacionUsuarioService(usuarios, roles, tokens, passwords, correo, "https://app.test/");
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
}
