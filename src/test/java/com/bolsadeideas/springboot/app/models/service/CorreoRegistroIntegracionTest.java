package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.CorreoEnvioRepository;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.entity.CorreoEnvio;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.ResultadoCorreo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.mail.Session;
import javax.mail.internet.MimeMessage;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * P-145 1b: CorreoService guarda una fila por intento (ENVIADO, ERROR, SIN_CONFIGURAR) en H2, con el destino
 * enmascarado y sin token, enlace ni contraseña; cada empresa solo ve los suyos. Sin SMTP real (JavaMailSender mock).
 * Sin transacción de test: el registro usa REQUIRES_NEW y debe quedar confirmado por sí mismo.
 */
@DataJpaTest
@Import(CorreoRegistroService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class CorreoRegistroIntegracionTest {

    private static final String CLAVE = "clave-smtp-integracion";
    private static final String TOKEN = "tokenIntegracion987";

    @Autowired CorreoRegistroService registro;
    @Autowired CorreoEnvioRepository envios;
    @Autowired EmpresaRepository empresas;
    @MockBean IUploadFileService uploadFileService;

    private JavaMailSender mailSender;

    @BeforeEach
    void preparar() {
        envios.deleteAll();
        mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenAnswer(i -> new MimeMessage((Session) null));
    }

    private Empresa empresa(String nombre) {
        Empresa e = new Empresa();
        e.setNombre(nombre);
        e.setEmail("info@" + nombre.toLowerCase().replace(" ", "") + ".es");
        return empresas.save(e);
    }

    private CorreoService servicio(String from) {
        return new CorreoService(mailSender, registro, empresas, "smtp.test", "login", CLAVE, from, "Taller Joyería");
    }

    @Test
    void guardaEnviadoErrorYSinConfigurarSinDatosSensiblesYAisladoPorEmpresa() {
        Empresa a = empresa("Taller Reg A");
        Empresa b = empresa("Taller Reg B");
        String html = "<a href='https://app.test/activar-cuenta?token=" + TOKEN + "'>x</a>";

        assertTrue(servicio("no-reply@t.es").enviar(TipoCorreo.ACTIVACION, a.getId(), "juan@gmail.com", "A", html).enviado());
        doThrow(new MailSendException("550 juan@gmail.com token=" + TOKEN + " pass " + CLAVE))
                .when(mailSender).send(any(MimeMessage.class));
        assertFalse(servicio("no-reply@t.es").enviar(TipoCorreo.CITA, a.getId(), "juan@gmail.com", "A", html).enviado());
        assertFalse(servicio("").enviar(TipoCorreo.GESTOR, b.getId(), "gestor@b.es", "B", html).enviado());
        assertFalse(servicio("").enviar(TipoCorreo.ALTA_EMPRESA, null, "admin@nueva.es", "P", html).enviado());

        List<CorreoEnvio> deA = envios.findByEmpresaId(a.getId(), PageRequest.of(0, 10)).getContent();
        assertEquals(2, deA.size());
        assertTrue(deA.stream().anyMatch(c -> c.getResultado() == ResultadoCorreo.ENVIADO && c.getTipo() == TipoCorreo.ACTIVACION));
        CorreoEnvio error = deA.stream().filter(c -> c.getResultado() == ResultadoCorreo.ERROR).findFirst().orElseThrow();
        assertEquals(TipoCorreo.CITA, error.getTipo());
        assertEquals("MailSendException", error.getError());

        List<CorreoEnvio> deB = envios.findByEmpresaId(b.getId(), PageRequest.of(0, 10)).getContent();
        assertEquals(1, deB.size());
        assertEquals(ResultadoCorreo.SIN_CONFIGURAR, deB.get(0).getResultado());
        assertEquals("g***@b.es", deB.get(0).getDestinatario());

        assertEquals(1, envios.findDePlataforma(PageRequest.of(0, 10)).getTotalElements());

        for (CorreoEnvio c : envios.findAll()) {
            String fila = c.getDestinatario() + " " + c.getError();
            assertFalse(fila.contains(TOKEN));
            assertFalse(fila.contains(CLAVE));
            assertFalse(fila.contains("activar-cuenta"));
            assertFalse(fila.contains("juan@gmail.com"));
        }
    }
}
