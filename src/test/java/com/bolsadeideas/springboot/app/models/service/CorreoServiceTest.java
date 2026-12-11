package com.bolsadeideas.springboot.app.models.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;

import javax.mail.Session;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** P-145: CorreoService nunca lanza, usa MAIL_FROM como remitente y registra una linea sin datos sensibles. */
class CorreoServiceTest {

    private static final String CLAVE = "clave-smtp-de-prueba";
    private static final String TOKEN = "tokenSecretoDePrueba123";
    private static final String HTML = "<a href='https://app.test/activar-cuenta?token=" + TOKEN + "'>x</a>";

    private JavaMailSender mailSender;
    private Logger logger;
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void preparar() {
        mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
        logger = (Logger) LoggerFactory.getLogger(CorreoService.class);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void limpiar() {
        logger.detachAppender(appender);
    }

    private CorreoService configurado() {
        return new CorreoService(mailSender, "smtp.test", "login-tecnico", CLAVE, "no-reply@taller.test", "Taller Joyería");
    }

    private List<String> lineasCorreo() {
        return appender.list.stream().map(ILoggingEvent::getFormattedMessage)
                .filter(m -> m.startsWith("Correo tipo=")).collect(Collectors.toList());
    }

    private void comprobarLogSinSecretos() {
        appender.list.forEach(e -> {
            String m = e.getFormattedMessage();
            assertFalse(m.contains(TOKEN), "el log no debe contener el token");
            assertFalse(m.contains("activar-cuenta"), "el log no debe contener el enlace");
            assertFalse(m.contains(CLAVE), "el log no debe contener la contrasena SMTP");
            assertFalse(m.contains("juan@gmail.com"), "el log no debe contener el email completo");
        });
    }

    @Test
    void envioCorrectoUsaMailFromConNombreVisibleYRegistraEnviado() throws Exception {
        ResultadoEnvio r = configurado().enviar(TipoCorreo.ACTIVACION, 7L, "juan@gmail.com", "Asunto", HTML);

        assertTrue(r.enviado());
        assertNull(r.motivo());
        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());
        InternetAddress from = (InternetAddress) captor.getValue().getFrom()[0];
        assertEquals("no-reply@taller.test", from.getAddress());
        assertEquals("Taller Joyería", from.getPersonal());

        List<String> lineas = lineasCorreo();
        assertEquals(1, lineas.size());
        assertEquals("Correo tipo=ACTIVACION empresaId=7 destino=j***@gmail.com resultado=ENVIADO", lineas.get(0));
        comprobarLogSinSecretos();
    }

    @Test
    void fallaAutenticacionDevuelveMotivoSinLanzar() {
        doThrow(new MailAuthenticationException("535 auth failed for login-tecnico")).when(mailSender).send(any(MimeMessage.class));

        ResultadoEnvio r = assertDoesNotThrow(() ->
                configurado().enviar(TipoCorreo.ACTIVACION, 7L, "juan@gmail.com", "Asunto", HTML));

        assertFalse(r.enviado());
        assertEquals(CorreoService.MOTIVO_AUTENTICACION, r.motivo());
        List<String> lineas = lineasCorreo();
        assertEquals(1, lineas.size());
        assertTrue(lineas.get(0).contains("resultado=ERROR error=MailAuthenticationException"), lineas.get(0));
        assertTrue(appender.list.stream().noneMatch(e -> e.getFormattedMessage().contains("535")));
        comprobarLogSinSecretos();
    }

    @Test
    void fallaEnvioDevuelveMotivoDeConexionSinLanzar() {
        doThrow(new MailSendException("connection refused")).when(mailSender).send(any(MimeMessage.class));

        ResultadoEnvio r = assertDoesNotThrow(() ->
                configurado().enviar(TipoCorreo.ACTIVACION, 7L, "juan@gmail.com", "Asunto", HTML));

        assertFalse(r.enviado());
        assertEquals(CorreoService.MOTIVO_ENVIO, r.motivo());
        assertTrue(lineasCorreo().get(0).contains("error=MailSendException"));
        comprobarLogSinSecretos();
    }

    @Test
    void sinConfiguracionNoIntentaEnviar() {
        CorreoService sinFrom = new CorreoService(mailSender, "smtp.test", "login-tecnico", CLAVE, "", "Taller Joyería");
        assertFalse(sinFrom.estaConfigurado());

        ResultadoEnvio r = sinFrom.enviar(TipoCorreo.ACTIVACION, 7L, "juan@gmail.com", "Asunto", HTML);

        assertFalse(r.enviado());
        assertEquals(CorreoService.MOTIVO_SIN_CONFIGURAR, r.motivo());
        verify(mailSender, never()).send(any(MimeMessage.class));
        assertEquals("Correo tipo=ACTIVACION empresaId=7 destino=j***@gmail.com resultado=SIN_CONFIGURAR error=-",
                lineasCorreo().get(0));
        comprobarLogSinSecretos();
    }

    @Test
    void avisoAlArrancarSinConfiguracionSinValores() {
        CorreoService sinNada = new CorreoService(mailSender, "", "", CLAVE, "", null);
        sinNada.avisarSiNoEstaConfigurado();
        assertTrue(appender.list.stream().anyMatch(e -> e.getLevel() == Level.WARN
                && e.getFormattedMessage().equals("Correo de la plataforma sin configurar: faltan MAIL_HOST/MAIL_USER/MAIL_PASS/MAIL_FROM")));
        comprobarLogSinSecretos();
    }

    @Test
    void enmascaraElEmail() {
        assertEquals("j***@gmail.com", CorreoService.enmascarar("juan@gmail.com"));
        assertEquals("-", CorreoService.enmascarar(null));
        assertEquals("***", CorreoService.enmascarar("sinarroba"));
    }
}
