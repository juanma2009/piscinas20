package com.bolsadeideas.springboot.app.apisms.d2fa;

import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService.ResultadoEnvio;
import com.bolsadeideas.springboot.app.apisms.d2fa.TwoFactorVerificationService.ResultadoVerificacion;
import com.bolsadeideas.springboot.app.models.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockHttpSession;

import javax.mail.MessagingException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class TwoFactorVerificationServiceTest {

    /** Reloj manipulable para probar la caducidad. */
    static class RelojMovil extends Clock {
        Instant ahora = Instant.parse("2026-01-01T10:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return ahora; }
        void avanzar(Duration d) { ahora = ahora.plus(d); }
    }

    private TwoFactorMessageService mensajes;
    private ApplicationEventPublisher publisher;
    private RelojMovil reloj;
    private TwoFactorVerificationService servicio;
    private MockHttpSession sesion;

    @BeforeEach
    void preparar() {
        mensajes = mock(TwoFactorMessageService.class);
        publisher = mock(ApplicationEventPublisher.class);
        reloj = new RelojMovil();
        servicio = new TwoFactorVerificationService(mensajes, publisher, 10, 5, 3, reloj);
        sesion = new MockHttpSession();
        when(mensajes.generateVerificationCode()).thenReturn("111111", "222222", "333333", "444444", "555555");
    }

    private static User usuario(String username, String email) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(email);
        u.setTwoFactorEnabled(true);
        return u;
    }

    @Test
    void codigoCorrectoVerificaYSoloSirveUnaVez() throws Exception {
        assertEquals(ResultadoEnvio.ENVIADO, servicio.emitir(sesion, usuario("ana", "ana@x.es")));
        verify(mensajes).sendVerificationCode(null, "ana@x.es", "111111");

        assertEquals(ResultadoVerificacion.OK, servicio.verificar(sesion, "ana", "111111"));
        assertTrue(servicio.estaVerificado(sesion, "ana"));
        assertFalse(servicio.tieneReto(sesion, "ana"));
        assertEquals(ResultadoVerificacion.SIN_RETO, servicio.verificar(sesion, "ana", "111111"));
    }

    @Test
    void elRetoSoloValeParaElUsuarioQueLoRecibio() {
        servicio.emitir(sesion, usuario("ana", "ana@x.es"));
        assertEquals(ResultadoVerificacion.SIN_RETO, servicio.verificar(sesion, "beto", "111111"));
        assertFalse(servicio.estaVerificado(sesion, "beto"));
        assertFalse(servicio.estaVerificado(sesion, "ana"));
        assertTrue(servicio.tieneReto(sesion, "ana"));
    }

    @Test
    void codigoCaducadoSeRechaza() {
        servicio.emitir(sesion, usuario("ana", "ana@x.es"));
        reloj.avanzar(Duration.ofMinutes(10).plusSeconds(1));
        assertEquals(ResultadoVerificacion.CADUCADO, servicio.verificar(sesion, "ana", "111111"));
        assertFalse(servicio.estaVerificado(sesion, "ana"));
        assertFalse(servicio.tieneReto(sesion, "ana"));
    }

    @Test
    void codigoDentroDelPlazoSeAcepta() {
        servicio.emitir(sesion, usuario("ana", "ana@x.es"));
        reloj.avanzar(Duration.ofMinutes(9));
        assertEquals(ResultadoVerificacion.OK, servicio.verificar(sesion, "ana", "111111"));
    }

    @Test
    void trasCincoFallosSeBloqueaInclusoConElCodigoCorrecto() {
        servicio.emitir(sesion, usuario("ana", "ana@x.es"));
        for (int i = 0; i < 4; i++) {
            assertEquals(ResultadoVerificacion.INCORRECTO, servicio.verificar(sesion, "ana", "000000"));
        }
        assertEquals(1, servicio.intentosRestantes(sesion, "ana"));
        assertEquals(ResultadoVerificacion.BLOQUEADO, servicio.verificar(sesion, "ana", "000000"));
        assertNotEquals(ResultadoVerificacion.OK, servicio.verificar(sesion, "ana", "111111"));
        assertFalse(servicio.estaVerificado(sesion, "ana"));
    }

    @Test
    void codigoVacioONuloCuentaComoIncorrectoSinExcepcion() {
        servicio.emitir(sesion, usuario("ana", "ana@x.es"));
        assertEquals(ResultadoVerificacion.INCORRECTO, servicio.verificar(sesion, "ana", null));
        assertEquals(ResultadoVerificacion.INCORRECTO, servicio.verificar(sesion, "ana", "  "));
        assertEquals(ResultadoVerificacion.SIN_RETO, servicio.verificar(new MockHttpSession(), "ana", null));
    }

    @Test
    void laSesionSoloGuardaHashYSalNoElCodigo() {
        User ana = usuario("ana", "ana@x.es");
        servicio.emitir(sesion, ana);
        TwoFactorChallenge reto = (TwoFactorChallenge) sesion.getAttribute(TwoFactorVerificationService.SESSION_CHALLENGE);
        assertNotNull(reto);
        assertFalse(Arrays.equals("111111".getBytes(StandardCharsets.UTF_8), reto.getCodeHash()));
        assertEquals(32, reto.getCodeHash().length);
        assertEquals(16, reto.getSalt().length);
        for (String nombre : Collections.list(sesion.getAttributeNames())) {
            assertNotEquals("111111", sesion.getAttribute(nombre));
        }
        assertNull(ana.getSecret());
    }

    @Test
    void reenvioSustituyeElCodigoYRespetaElLimite() {
        User ana = usuario("ana", "ana@x.es");
        servicio.emitir(sesion, ana);
        servicio.verificar(sesion, "ana", "000000");
        assertEquals(ResultadoEnvio.ENVIADO, servicio.reenviar(sesion, ana));
        assertEquals(5, servicio.intentosRestantes(sesion, "ana"));
        assertEquals(ResultadoEnvio.ENVIADO, servicio.reenviar(sesion, ana));
        assertEquals(ResultadoEnvio.ENVIADO, servicio.reenviar(sesion, ana));
        assertEquals(ResultadoEnvio.LIMITE_REENVIOS, servicio.reenviar(sesion, ana));
        assertEquals(0, servicio.reenviosRestantes(sesion, "ana"));

        assertEquals(ResultadoVerificacion.INCORRECTO, servicio.verificar(sesion, "ana", "111111"));
        assertEquals(ResultadoVerificacion.OK, servicio.verificar(sesion, "ana", "444444"));
    }

    @Test
    void reenvioSinRetoPrevioNoEnvia() throws Exception {
        assertEquals(ResultadoEnvio.SIN_RETO, servicio.reenviar(sesion, usuario("ana", "ana@x.es")));
        verify(mensajes, never()).sendVerificationCode(any(), anyString(), anyString());
    }

    @Test
    void usuarioSinCorreoNoRecibeReto() throws Exception {
        assertEquals(ResultadoEnvio.SIN_EMAIL, servicio.emitir(sesion, usuario("ana", null)));
        assertFalse(servicio.tieneReto(sesion, "ana"));
        verify(mensajes, never()).sendVerificationCode(any(), any(), any());
    }

    @Test
    void errorDeEnvioNoDejaRetoPendiente() throws Exception {
        doThrow(new MessagingException("smtp")).when(mensajes).sendVerificationCode(any(), anyString(), anyString());
        assertEquals(ResultadoEnvio.ERROR_ENVIO, servicio.emitir(sesion, usuario("ana", "ana@x.es")));
        assertFalse(servicio.tieneReto(sesion, "ana"));
    }

    @Test
    void publicaEventosSinIncluirElCodigo() {
        servicio.emitir(sesion, usuario("ana", "ana@x.es"));
        servicio.verificar(sesion, "ana", "000000");
        servicio.verificar(sesion, "ana", "111111");
        ArgumentCaptor<TwoFactorEvent> eventos = ArgumentCaptor.forClass(TwoFactorEvent.class);
        verify(publisher, times(3)).publishEvent(eventos.capture());
        List<TwoFactorEvent> lista = eventos.getAllValues();
        assertEquals(TwoFactorEvent.Tipo.ENVIADO, lista.get(0).getTipo());
        assertEquals(TwoFactorEvent.Tipo.FALLO, lista.get(1).getTipo());
        assertEquals(TwoFactorEvent.Tipo.VERIFICADO, lista.get(2).getTipo());
        assertEquals("ana", lista.get(2).getUsername());
    }

    @Test
    void elGeneradorDaSeisDigitos() {
        TwoFactorMessageService real = new TwoFactorMessageService();
        for (int i = 0; i < 200; i++) {
            assertTrue(real.generateVerificationCode().matches("\\d{6}"));
        }
    }
}
