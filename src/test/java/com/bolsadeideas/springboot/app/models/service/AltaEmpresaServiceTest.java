package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.*;
import com.bolsadeideas.springboot.app.models.dto.AltaEmpresaDTO;
import com.bolsadeideas.springboot.app.models.entity.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AltaEmpresaServiceTest {

    private EmpresaRepository empresas;
    private UserRepository usuarios;
    private RoleRepository roles;
    private ActivationTokenRepository tokens;
    private CorreoService correo;
    private AltaEmpresaService servicio;

    @BeforeEach
    void preparar() {
        empresas = mock(EmpresaRepository.class);
        usuarios = mock(UserRepository.class);
        roles = mock(RoleRepository.class);
        tokens = mock(ActivationTokenRepository.class);
        correo = mock(CorreoService.class);
        when(empresas.findByNombre("Taller Uno")).thenReturn(Optional.empty());
        when(empresas.save(any(Empresa.class))).thenAnswer(inv -> { Empresa e = inv.getArgument(0); e.setId(5L); return e; });
        when(usuarios.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        Role admin = new Role();
        admin.setNombre("ROLE_ADMIN");
        when(roles.findByNombre("ROLE_ADMIN")).thenReturn(admin);
        servicio = new AltaEmpresaService(empresas, usuarios, roles, tokens, mock(PasswordEncoder.class), correo, "https://app.test/");
    }

    private static AltaEmpresaDTO dto() {
        AltaEmpresaDTO dto = new AltaEmpresaDTO();
        dto.setNombre("Taller Uno"); dto.setNombreFiscal("Taller Uno SL"); dto.setNif("B12345678");
        dto.setDireccion("Calle Mayor 1"); dto.setEmail("admin@example.test");
        dto.setAdministradorNombre("Ana"); dto.setAdministradorUsername("ana_admin");
        dto.setTipoContrato("SUSCRIPCION");
        dto.setInicioContrato(LocalDate.of(2026, 11, 1));
        dto.setVencimientoContrato(LocalDate.of(2027, 11, 1));
        dto.setImporteContrato(new BigDecimal("120.00"));
        return dto;
    }

    @Test
    void creaEmpresaYAdministradorPendienteSinEnviarHastaElCommit() {
        AltaEmpresaService.AltaCreada alta = servicio.crear(dto());

        ArgumentCaptor<User> usuario = ArgumentCaptor.forClass(User.class);
        verify(usuarios).save(usuario.capture());
        assertFalse(usuario.getValue().isActive());
        assertEquals(UserStatus.PENDIENTE_ACTIVACION, usuario.getValue().getStatus());
        assertEquals("Taller Uno", usuario.getValue().getEmpresa().getNombre());
        assertTrue(usuario.getValue().getRoles().stream().anyMatch(role -> "ROLE_ADMIN".equals(role.getNombre())));
        verify(tokens).save(any(ActivationToken.class));
        verifyNoInteractions(correo);
        assertEquals(5L, alta.empresaId());
        assertFalse(alta.toString().contains(alta.tokenPlano()), "toString no debe exponer el token");
    }

    @Test
    void enviaLaInvitacionComoEnvioDePlataformaConElEnlace() {
        when(correo.enviar(any(), any(), anyString(), anyString(), anyString())).thenReturn(ResultadoEnvio.ok());
        AltaEmpresaService.AltaCreada alta = servicio.crear(dto());

        ResultadoEnvio r = servicio.enviarInvitacion(alta);

        assertTrue(r.enviado());
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(correo).enviar(eq(TipoCorreo.ALTA_EMPRESA), isNull(), eq("admin@example.test"), eq(ActivacionEmail.ASUNTO), html.capture());
        assertTrue(html.getValue().contains("https://app.test/activar-cuenta?token=" + alta.tokenPlano()));
    }

    /** P-145 1b (P4 provisional): sin correo configurado o si falla, la empresa y su admin quedan creados PENDIENTE. */
    @Test
    void siElEmailFallaLaEmpresaYSuAdminQuedanCreadosPendientes() {
        when(correo.enviar(any(), any(), anyString(), anyString(), anyString()))
                .thenReturn(ResultadoEnvio.fallo(CorreoService.MOTIVO_SIN_CONFIGURAR_GENERAL));

        AltaEmpresaService.AltaCreada alta = assertDoesNotThrow(() -> servicio.crear(dto()));
        ResultadoEnvio r = assertDoesNotThrow(() -> servicio.enviarInvitacion(alta));

        assertFalse(r.enviado());
        assertEquals(CorreoService.MOTIVO_SIN_CONFIGURAR_GENERAL, r.motivo());
        verify(empresas).save(any(Empresa.class));
        verify(usuarios).save(any(User.class));
        verify(tokens).save(any(ActivationToken.class));
    }

    @Test
    void datosNoValidosNoGuardanNada() {
        AltaEmpresaDTO dto = dto();
        dto.setTipoContrato("OTRO");
        assertThrows(IllegalArgumentException.class, () -> servicio.crear(dto));
        verify(empresas, never()).save(any(Empresa.class));
        verify(usuarios, never()).save(any(User.class));
        verifyNoInteractions(correo);
    }

    @Test
    void usuarioPendienteNoSeActivaAlPersistir() {
        User usuario = new User();
        usuario.setActive(false);
        usuario.prePersist();
        assertFalse(usuario.isActive());
    }
}
