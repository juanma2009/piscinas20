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

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.ResultadoCorreo;
import org.springframework.dao.DataAccessResourceFailureException;

import javax.mail.Address;
import javax.mail.Multipart;
import javax.mail.Part;
import javax.mail.Session;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/** P-145: CorreoService nunca lanza, usa MAIL_FROM como remitente y registra una linea sin datos sensibles. */
class CorreoServiceTest {

    private static final String CLAVE = "clave-smtp-de-prueba";
    private static final String TOKEN = "tokenSecretoDePrueba123";
    private static final String HTML = "<a href='https://app.test/activar-cuenta?token=" + TOKEN + "'>x</a>";

    private JavaMailSender mailSender;
    private CorreoRegistroService registro;
    private EmpresaRepository empresas;
    private Logger logger;
    private ListAppender<ILoggingEvent> appender;

    @BeforeEach
    void preparar() {
        mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
        registro = mock(CorreoRegistroService.class);
        empresas = mock(EmpresaRepository.class);
        when(empresas.findById(any())).thenReturn(Optional.empty());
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
        return new CorreoService(mailSender, registro, empresas, "smtp.test", "login-tecnico", CLAVE, "no-reply@taller.test", "Taller Joyería");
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
        CorreoService sinFrom = new CorreoService(mailSender, registro, empresas, "smtp.test", "login-tecnico", CLAVE, "", "Taller Joyería");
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
        CorreoService sinNada = new CorreoService(mailSender, registro, empresas, "", "", CLAVE, "", null);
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

    // ---- P-145 1b: registro en BD, remitente y Reply-To por empresa ----

    private Empresa empresa(Long id, String nombre, String email) {
        Empresa e = new Empresa();
        e.setId(id);
        e.setNombre(nombre);
        e.setEmail(email);
        when(empresas.findById(id)).thenReturn(Optional.of(e));
        return e;
    }

    private MimeMessage enviado() {
        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());
        return captor.getValue();
    }

    @Test
    void registraUnaFilaEnviadoConElDestinoEnClaroParaQueLaEntidadLoEnmascare() {
        configurado().enviar(TipoCorreo.CITA, 7L, "juan@gmail.com", "Asunto", HTML);
        verify(registro, times(1)).registrar(7L, TipoCorreo.CITA, "juan@gmail.com", ResultadoCorreo.ENVIADO, null);
    }

    @Test
    void registraErrorSoloConNombresDeClaseSinMensajeDelServidor() {
        doThrow(new MailSendException("550 rechazado juan@gmail.com token=" + TOKEN + " " + CLAVE))
                .when(mailSender).send(any(MimeMessage.class));
        configurado().enviar(TipoCorreo.GESTOR, 7L, "juan@gmail.com", "Asunto", HTML);
        ArgumentCaptor<String> error = ArgumentCaptor.forClass(String.class);
        verify(registro).registrar(eq(7L), eq(TipoCorreo.GESTOR), eq("juan@gmail.com"), eq(ResultadoCorreo.ERROR), error.capture());
        assertEquals("MailSendException", error.getValue());
        assertFalse(error.getValue().contains(TOKEN));
        assertFalse(error.getValue().contains(CLAVE));
        assertFalse(error.getValue().contains("550"));
    }

    @Test
    void registraSinConfigurarYUsaMotivoGeneralFueraDeActivacion() {
        CorreoService sinFrom = new CorreoService(mailSender, registro, empresas, "smtp.test", "login-tecnico", CLAVE, "", "Taller Joyería");
        ResultadoEnvio r = sinFrom.enviar(TipoCorreo.CODIGO_2FA, 7L, "juan@gmail.com", "Asunto", "<p>123456</p>");
        assertEquals(CorreoService.MOTIVO_SIN_CONFIGURAR_GENERAL, r.motivo());
        verify(registro).registrar(7L, TipoCorreo.CODIGO_2FA, "juan@gmail.com", ResultadoCorreo.SIN_CONFIGURAR, null);
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void unFalloAlGuardarElRegistroNoRompeElEnvio() {
        doThrow(new DataAccessResourceFailureException("BD caida")).when(registro)
                .registrar(any(), any(), any(), any(), any());
        ResultadoEnvio r = assertDoesNotThrow(() ->
                configurado().enviar(TipoCorreo.ACTIVACION, 7L, "juan@gmail.com", "Asunto", HTML));
        assertTrue(r.enviado());
        verify(mailSender).send(any(MimeMessage.class));
        assertTrue(appender.list.stream().anyMatch(e -> e.getLevel() == Level.WARN
                && e.getFormattedMessage().startsWith("No se pudo guardar el registro del correo")));
        comprobarLogSinSecretos();
    }

    @Test
    void remitenteConNombreDeLaEmpresaYReplyToConSuCorreo() throws Exception {
        empresa(7L, "Taller Uno", "info@tallleruno.es");
        configurado().enviar(TipoCorreo.CITA, 7L, "juan@gmail.com", "Asunto", HTML);

        MimeMessage m = enviado();
        InternetAddress from = (InternetAddress) m.getFrom()[0];
        assertEquals("no-reply@taller.test", from.getAddress());
        assertEquals("Taller Uno (vía Taller Joyería)", from.getPersonal());
        Address[] replyTo = m.getReplyTo();
        assertEquals(1, replyTo.length);
        assertEquals("info@tallleruno.es", ((InternetAddress) replyTo[0]).getAddress());
    }

    @Test
    void cadaEmpresaUsaSuPropioRemitente() throws Exception {
        empresa(1L, "Taller A", "a@taller-a.es");
        empresa(2L, "Taller B", "b@taller-b.es");
        CorreoService servicio = configurado();
        servicio.enviar(TipoCorreo.CITA, 1L, "x@cliente.es", "Asunto", HTML);
        servicio.enviar(TipoCorreo.CITA, 2L, "y@cliente.es", "Asunto", HTML);
        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(2)).send(captor.capture());
        MimeMessage a = captor.getAllValues().get(0);
        MimeMessage b = captor.getAllValues().get(1);
        assertEquals("Taller A (vía Taller Joyería)", ((InternetAddress) a.getFrom()[0]).getPersonal());
        assertEquals("a@taller-a.es", ((InternetAddress) a.getReplyTo()[0]).getAddress());
        assertEquals("Taller B (vía Taller Joyería)", ((InternetAddress) b.getFrom()[0]).getPersonal());
        assertEquals("b@taller-b.es", ((InternetAddress) b.getReplyTo()[0]).getAddress());
    }

    @Test
    void empresaSinCorreoValidoSoloUsaLaPlataformaComoRespuesta() throws Exception {
        empresa(7L, "Taller Uno", "no-es-un-email");
        configurado().enviar(TipoCorreo.CITA, 7L, "juan@gmail.com", "Asunto", HTML);
        MimeMessage m = enviado();
        assertEquals("Taller Uno (vía Taller Joyería)", ((InternetAddress) m.getFrom()[0]).getPersonal());
        // Sin Reply-To propio, responder va al remitente (MAIL_FROM).
        assertEquals("no-reply@taller.test", ((InternetAddress) m.getReplyTo()[0]).getAddress());
    }

    @Test
    void envioDePlataformaUsaSoloElNombreDeLaPlataforma() throws Exception {
        configurado().enviar(TipoCorreo.ALTA_EMPRESA, null, "juan@gmail.com", "Asunto", HTML);
        MimeMessage m = enviado();
        assertEquals("Taller Joyería", ((InternetAddress) m.getFrom()[0]).getPersonal());
        assertEquals("no-reply@taller.test", ((InternetAddress) m.getReplyTo()[0]).getAddress());
        verify(registro).registrar(isNull(), eq(TipoCorreo.ALTA_EMPRESA), anyString(), eq(ResultadoCorreo.ENVIADO), isNull());
    }

    @Test
    void adjuntaElFicheroDelGestor() throws Exception {
        byte[] zip = new byte[]{1, 2, 3};
        configurado().enviar(TipoCorreo.GESTOR, 7L, "gestor@x.es", "Doc", "texto", false,
                new CorreoService.Adjunto("doc.zip", zip, "application/zip"));
        MimeMessage m = enviado();
        Multipart partes = (Multipart) m.getContent();
        boolean hayZip = false;
        for (int i = 0; i < partes.getCount(); i++) {
            hayZip |= Part.ATTACHMENT.equalsIgnoreCase(partes.getBodyPart(i).getDisposition())
                    && "doc.zip".equals(partes.getBodyPart(i).getFileName());
        }
        assertTrue(hayZip);
    }
}
