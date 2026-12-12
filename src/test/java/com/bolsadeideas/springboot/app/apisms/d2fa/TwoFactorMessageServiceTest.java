package com.bolsadeideas.springboot.app.apisms.d2fa;

import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.CorreoService;
import com.bolsadeideas.springboot.app.models.service.ResultadoEnvio;
import com.bolsadeideas.springboot.app.models.service.TipoCorreo;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.util.ReflectionTestUtils;

import javax.mail.MessagingException;
import java.time.Clock;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** P-145 1b: el código 2FA sale por CorreoService (tipo CODIGO_2FA, empresa del usuario). */
class TwoFactorMessageServiceTest {

    private final CorreoService correo = mock(CorreoService.class);
    private final TwoFactorMessageService mensajes = new TwoFactorMessageService();

    TwoFactorMessageServiceTest() {
        ReflectionTestUtils.setField(mensajes, "correoService", correo);
    }

    @Test
    void enviaPorCorreoServiceConLaEmpresa() throws Exception {
        when(correo.enviar(any(), any(), anyString(), anyString(), anyString())).thenReturn(ResultadoEnvio.ok());
        mensajes.sendVerificationCode(4L, "ana@x.es", "123456");
        verify(correo).enviar(eq(TipoCorreo.CODIGO_2FA), eq(4L), eq("ana@x.es"), anyString(), contains("123456"));
    }

    @Test
    void siNoSeEnviaLanzaMessagingExceptionConElMotivoSinElCodigo() {
        when(correo.enviar(any(), any(), anyString(), anyString(), anyString()))
                .thenReturn(ResultadoEnvio.fallo("El correo de la plataforma no está configurado."));
        MessagingException ex = assertThrows(MessagingException.class,
                () -> mensajes.sendVerificationCode(4L, "ana@x.es", "123456"));
        assertFalse(ex.getMessage().contains("123456"));
    }

    @Test
    void laVerificacionPasaLaEmpresaDelUsuario() throws Exception {
        TwoFactorMessageService mock = mock(TwoFactorMessageService.class);
        when(mock.generateVerificationCode()).thenReturn("111111");
        TwoFactorVerificationService servicio = new TwoFactorVerificationService(mock, mock(ApplicationEventPublisher.class),
                10, 5, 3, Clock.systemUTC());
        Empresa empresa = new Empresa();
        empresa.setId(4L);
        User u = new User();
        u.setUsername("ana");
        u.setEmail("ana@x.es");
        u.setTwoFactorEnabled(true);
        u.setEmpresa(empresa);
        servicio.emitir(new MockHttpSession(), u);
        verify(mock).sendVerificationCode(4L, "ana@x.es", "111111");
    }
}
