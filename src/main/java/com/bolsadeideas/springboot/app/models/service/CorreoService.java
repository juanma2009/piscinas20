package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.ResultadoCorreo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeMessage;
import javax.mail.util.ByteArrayDataSource;
import java.util.regex.Pattern;

/**
 * P-145: unico punto de envio de correo de la plataforma (activacion, alta de empresa, citas, gestor y 2FA).
 *
 * <p>{@link #enviar} nunca lanza excepcion: devuelve un {@link ResultadoEnvio} con un motivo legible para el
 * administrador, deja una linea de log por intento (destinatario enmascarado, sin token, enlace ni contrasena) y
 * guarda una fila en {@code correo_envios} (1b) mediante {@link CorreoRegistroService}; si guardar el registro
 * falla, se escribe un aviso en el log y el envio sigue su curso.</p>
 *
 * <p>Remitente (1b): direccion {@code MAIL_FROM} siempre; si el correo es de una empresa, nombre visible
 * "&lt;empresa&gt; (vía &lt;MAIL_FROM_NAME&gt;)" y {@code Reply-To} con el email de la empresa si es valido. Sin
 * empresa (o sin nombre/email) se usa solo el de la plataforma.</p>
 */
@Service
public class CorreoService {

    private static final Logger log = LoggerFactory.getLogger(CorreoService.class);
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    static final String MOTIVO_SIN_CONFIGURAR = "El correo de la plataforma no está configurado. "
            + "Usa «Copiar enlace de activación» y envíaselo al usuario.";
    static final String MOTIVO_SIN_CONFIGURAR_GENERAL = "El correo de la plataforma no está configurado.";
    static final String MOTIVO_AUTENTICACION = "El servidor de correo rechazó el usuario o la contraseña de envío.";
    static final String MOTIVO_ENVIO = "No se pudo conectar con el servidor de correo o rechazó el envío.";
    static final String MOTIVO_SIN_DESTINO = "El usuario no tiene un email al que enviar el mensaje.";

    /** Fichero adjunto opcional (p. ej. el ZIP del gestor). */
    public record Adjunto(String nombre, byte[] datos, String tipoMime) {
        /** Compara el contenido del array, no su referencia (SonarCloud java:S6218). */
        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Adjunto)) return false;
            Adjunto otro = (Adjunto) o;
            return java.util.Objects.equals(nombre, otro.nombre) && java.util.Arrays.equals(datos, otro.datos)
                    && java.util.Objects.equals(tipoMime, otro.tipoMime);
        }

        @Override
        public int hashCode() {
            return 31 * java.util.Objects.hash(nombre, tipoMime) + java.util.Arrays.hashCode(datos);
        }

        @Override
        public String toString() {
            return "Adjunto[" + nombre + "]";
        }
    }

    private final JavaMailSender mailSender;
    private final CorreoRegistroService registro;
    private final EmpresaRepository empresas;
    private final String host;
    private final String usuarioSmtp;
    private final String claveSmtp;
    private final String remitente;
    private final String nombreRemitente;

    public CorreoService(JavaMailSender mailSender,
                         CorreoRegistroService registro,
                         EmpresaRepository empresas,
                         @Value("${spring.mail.host:}") String host,
                         @Value("${spring.mail.username:}") String usuarioSmtp,
                         @Value("${spring.mail.password:}") String claveSmtp,
                         @Value("${app.mail.from:}") String remitente,
                         @Value("${app.mail.from-name:Taller Joyería}") String nombreRemitente) {
        this.mailSender = mailSender;
        this.registro = registro;
        this.empresas = empresas;
        this.host = host;
        this.usuarioSmtp = usuarioSmtp;
        this.claveSmtp = claveSmtp;
        this.remitente = remitente;
        this.nombreRemitente = (nombreRemitente == null || nombreRemitente.isBlank()) ? "Taller Joyería" : nombreRemitente;
    }

    @PostConstruct
    void avisarSiNoEstaConfigurado() {
        if (!estaConfigurado()) {
            log.warn("Correo de la plataforma sin configurar: faltan MAIL_HOST/MAIL_USER/MAIL_PASS/MAIL_FROM");
        }
    }

    public boolean estaConfigurado() {
        return tieneValor(host) && tieneValor(usuarioSmtp) && tieneValor(claveSmtp) && tieneValor(remitente);
    }

    /** Envia un correo HTML sin adjuntos. Nunca lanza. */
    public ResultadoEnvio enviar(TipoCorreo tipo, Long empresaId, String destino, String asunto, String html) {
        return enviar(tipo, empresaId, destino, asunto, html, true, null);
    }

    /**
     * Envia un correo (HTML o texto plano, con adjunto opcional). Nunca lanza: cualquier fallo se traduce en
     * {@code enviado=false} y un motivo para el usuario.
     */
    public ResultadoEnvio enviar(TipoCorreo tipo, Long empresaId, String destino, String asunto, String cuerpo,
                                 boolean html, Adjunto adjunto) {
        String destinoLog = enmascarar(destino);
        if (!estaConfigurado()) {
            log.warn("Correo tipo={} empresaId={} destino={} resultado=SIN_CONFIGURAR error=-", tipo, empresaId, destinoLog);
            registrar(empresaId, tipo, destino, ResultadoCorreo.SIN_CONFIGURAR, null);
            return ResultadoEnvio.fallo(tipo == TipoCorreo.ACTIVACION ? MOTIVO_SIN_CONFIGURAR : MOTIVO_SIN_CONFIGURAR_GENERAL);
        }
        if (!tieneValor(destino)) {
            log.warn("Correo tipo={} empresaId={} destino={} resultado=ERROR error=SinDestinatario", tipo, empresaId, destinoLog);
            registrar(empresaId, tipo, destino, ResultadoCorreo.ERROR, "SinDestinatario");
            return ResultadoEnvio.fallo(MOTIVO_SIN_DESTINO);
        }
        try {
            MimeMessage mensaje = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mensaje, true, "UTF-8");
            Empresa empresa = empresaDe(empresaId);
            helper.setFrom(new InternetAddress(remitente.trim(), nombreVisible(empresa), "UTF-8"));
            String responderA = empresa == null ? null : emailValido(empresa.getEmail());
            if (responderA != null) {
                helper.setReplyTo(new InternetAddress(responderA, empresa.getNombre(), "UTF-8"));
            }
            helper.setTo(destino.trim());
            helper.setSubject(asunto);
            helper.setText(cuerpo == null ? "" : cuerpo, html);
            if (adjunto != null) {
                helper.addAttachment(adjunto.nombre(), new ByteArrayDataSource(adjunto.datos(), adjunto.tipoMime()));
            }
            mailSender.send(mensaje);
            log.info("Correo tipo={} empresaId={} destino={} resultado=ENVIADO", tipo, empresaId, destinoLog);
            registrar(empresaId, tipo, destino, ResultadoCorreo.ENVIADO, null);
            return ResultadoEnvio.ok();
        } catch (MailAuthenticationException e) {
            registrarError(tipo, empresaId, destino, destinoLog, e);
            return ResultadoEnvio.fallo(MOTIVO_AUTENTICACION);
        } catch (Exception e) {
            // MailSendException, MessagingException, timeouts, direcciones mal formadas...: nunca se propaga.
            registrarError(tipo, empresaId, destino, destinoLog, e);
            return ResultadoEnvio.fallo(MOTIVO_ENVIO);
        }
    }

    /** "Taller Uno (vía Taller Joyería)" si hay empresa con nombre; si no, el nombre de la plataforma. */
    String nombreVisible(Empresa empresa) {
        if (empresa == null || !tieneValor(empresa.getNombre())) {
            return nombreRemitente;
        }
        return empresa.getNombre().trim() + " (vía " + nombreRemitente + ")";
    }

    /** La empresa del envio, o null (plataforma). Un fallo al leerla no impide enviar: se usa la plataforma. */
    private Empresa empresaDe(Long empresaId) {
        if (empresaId == null || empresas == null) {
            return null;
        }
        try {
            return empresas.findById(empresaId).orElse(null);
        } catch (RuntimeException e) {
            log.warn("No se pudo leer la empresa {} para el remitente del correo: {}", empresaId, e.getClass().getSimpleName());
            return null;
        }
    }

    private static String emailValido(String email) {
        if (!tieneValor(email)) {
            return null;
        }
        String limpio = email.trim();
        return EMAIL.matcher(limpio).matches() ? limpio : null;
    }

    /**
     * Solo se registran los nombres de clase de la excepcion y de su causa raiz: el mensaje de JavaMail puede
     * incluir direcciones o respuestas del servidor y no debe acabar en el log, en BD ni en la respuesta al usuario.
     */
    private void registrarError(TipoCorreo tipo, Long empresaId, String destino, String destinoLog, Exception e) {
        String clase = e.getClass().getSimpleName();
        String causa = causaRaiz(e).getClass().getSimpleName();
        log.warn("Correo tipo={} empresaId={} destino={} resultado=ERROR error={} causa={}",
                tipo, empresaId, destinoLog, clase, causa);
        registrar(empresaId, tipo, destino, ResultadoCorreo.ERROR, clase.equals(causa) ? clase : clase + " (causa " + causa + ")");
    }

    /** Guarda el intento en BD. Nunca lanza: si el registro falla, el envio ya hecho (o no) no cambia. */
    private void registrar(Long empresaId, TipoCorreo tipo, String destino, ResultadoCorreo resultado, String error) {
        if (registro == null) {
            return;
        }
        try {
            registro.registrar(empresaId, tipo, destino, resultado, error);
        } catch (RuntimeException e) {
            log.warn("No se pudo guardar el registro del correo tipo={} empresaId={}: {}", tipo, empresaId,
                    e.getClass().getSimpleName());
        }
    }

    private static Throwable causaRaiz(Throwable e) {
        Throwable actual = e;
        while (actual.getCause() != null && actual.getCause() != actual) {
            actual = actual.getCause();
        }
        return actual;
    }

    /** {@code juan@gmail.com} -> {@code j***@gmail.com}. Nunca devuelve la direccion completa. */
    static String enmascarar(String email) {
        if (!tieneValor(email)) {
            return "-";
        }
        String limpio = email.trim();
        int arroba = limpio.lastIndexOf('@');
        if (arroba <= 0 || arroba == limpio.length() - 1) {
            return "***";
        }
        return limpio.charAt(0) + "***@" + limpio.substring(arroba + 1);
    }

    private static boolean tieneValor(String valor) {
        return valor != null && !valor.isBlank();
    }
}
