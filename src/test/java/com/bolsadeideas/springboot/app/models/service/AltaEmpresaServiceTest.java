package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.*;
import com.bolsadeideas.springboot.app.models.dto.AltaEmpresaDTO;
import com.bolsadeideas.springboot.app.models.entity.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.time.LocalDate;
import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AltaEmpresaServiceTest {
    @Test
    void creaEmpresaYAdministradorPendienteConInvitacion() throws Exception {
        EmpresaRepository empresas = mock(EmpresaRepository.class);
        UserRepository usuarios = mock(UserRepository.class);
        RoleRepository roles = mock(RoleRepository.class);
        ActivationTokenRepository tokens = mock(ActivationTokenRepository.class);
        PasswordEncoder passwords = mock(PasswordEncoder.class);
        EmailService email = mock(EmailService.class);
        when(empresas.findByNombre("Taller Uno")).thenReturn(Optional.empty());
        when(empresas.save(any(Empresa.class))).thenAnswer(inv -> inv.getArgument(0));
        when(usuarios.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        Role admin = new Role();
        admin.setNombre("ROLE_ADMIN");
        when(roles.findByNombre("ROLE_ADMIN")).thenReturn(admin);

        AltaEmpresaDTO dto = new AltaEmpresaDTO();
        dto.setNombre("Taller Uno"); dto.setNombreFiscal("Taller Uno SL"); dto.setNif("B12345678");
        dto.setDireccion("Calle Mayor 1"); dto.setEmail("admin@example.test");
        dto.setAdministradorNombre("Ana"); dto.setAdministradorUsername("ana_admin");
        dto.setTipoContrato("SUSCRIPCION");
        dto.setInicioContrato(LocalDate.of(2026, 11, 1));
        dto.setVencimientoContrato(LocalDate.of(2027, 11, 1));
        dto.setImporteContrato(new BigDecimal("120.00"));
        new AltaEmpresaService(empresas, usuarios, roles, tokens, passwords, email).crearEInvitar(dto);

        ArgumentCaptor<User> usuario = ArgumentCaptor.forClass(User.class);
        verify(usuarios).save(usuario.capture());
        assertFalse(usuario.getValue().isActive());
        assertEquals(UserStatus.PENDIENTE_ACTIVACION, usuario.getValue().getStatus());
        assertEquals("Taller Uno", usuario.getValue().getEmpresa().getNombre());
        assertTrue(usuario.getValue().getRoles().stream().anyMatch(role -> "ROLE_ADMIN".equals(role.getNombre())));
        verify(tokens).save(any(ActivationToken.class));
        verify(email).enviarEmailActivacion(eq("admin@example.test"), eq("Ana"), anyString());
    }

    @Test
    void usuarioPendienteNoSeActivaAlPersistir() {
        User usuario = new User();
        usuario.setActive(false);
        usuario.prePersist();
        assertFalse(usuario.isActive());
    }

    @Test
    void sinCorreoConfiguradoNoCreaEmpresaNiAdministrador() {
        EmpresaRepository empresas = mock(EmpresaRepository.class);
        UserRepository usuarios = mock(UserRepository.class);
        RoleRepository roles = mock(RoleRepository.class);
        ActivationTokenRepository tokens = mock(ActivationTokenRepository.class);
        EmailService email = mock(EmailService.class);
        Role admin = new Role();
        admin.setNombre("ROLE_ADMIN");
        when(roles.findByNombre("ROLE_ADMIN")).thenReturn(admin);
        doThrow(new IllegalStateException("Correo no configurado"))
                .when(email).verificarConfiguracionInvitaciones();

        AltaEmpresaDTO dto = new AltaEmpresaDTO();
        dto.setNombre("Taller Uno"); dto.setAdministradorUsername("ana_admin");
        dto.setTipoContrato("SUSCRIPCION");
        dto.setInicioContrato(LocalDate.of(2026, 11, 1));
        dto.setVencimientoContrato(LocalDate.of(2027, 11, 1));
        dto.setImporteContrato(new BigDecimal("120.00"));

        assertThrows(IllegalStateException.class, () ->
                new AltaEmpresaService(empresas, usuarios, roles, tokens, mock(PasswordEncoder.class), email)
                        .crearEInvitar(dto));
        verify(empresas, never()).save(any(Empresa.class));
        verify(usuarios, never()).save(any(User.class));
        verify(tokens, never()).save(any(ActivationToken.class));
    }

    /** P-145: EmailService delega en CorreoService y, si el email no sale, lanza para que el alta se deshaga. */
    @Test
    void emailDeActivacionDelegaEnCorreoServiceYLanzaSiNoSeEnvia() {
        CorreoService correo = mock(CorreoService.class);
        when(correo.estaConfigurado()).thenReturn(true);
        when(correo.enviar(eq(TipoCorreo.ACTIVACION), isNull(), eq("admin@example.test"), anyString(), anyString()))
                .thenReturn(ResultadoEnvio.fallo("El servidor de correo rechazó el usuario o la contraseña de envío."));
        EmailService email = new EmailService();
        org.springframework.test.util.ReflectionTestUtils.setField(email, "correoService", correo);
        org.springframework.test.util.ReflectionTestUtils.setField(email, "appBaseUrl", "https://app.test");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> email.enviarEmailActivacion("admin@example.test", "Ana", "tok"));
        assertEquals("El servidor de correo rechazó el usuario o la contraseña de envío.", ex.getMessage());

        when(correo.enviar(eq(TipoCorreo.ACTIVACION), isNull(), eq("admin@example.test"), anyString(), anyString()))
                .thenReturn(ResultadoEnvio.ok());
        assertDoesNotThrow(() -> email.enviarEmailActivacion("admin@example.test", "Ana", "tok"));

        when(correo.estaConfigurado()).thenReturn(false);
        assertThrows(IllegalStateException.class, email::verificarConfiguracionInvitaciones);
    }
}
