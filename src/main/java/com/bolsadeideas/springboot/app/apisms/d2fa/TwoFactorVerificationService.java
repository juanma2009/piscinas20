package com.bolsadeideas.springboot.app.apisms.d2fa;

import com.bolsadeideas.springboot.app.models.entity.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import javax.mail.MessagingException;
import javax.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Lógica de la verificación en dos pasos (código por correo).
 * <p>
 * El reto se guarda en la sesión del servidor ({@link TwoFactorChallenge}), ligado al usuario que inicia
 * sesión, con hash y sal del código, caducidad, límite de intentos, límite de reenvíos y uso único.
 * El código nunca se guarda en BD ni en claro.
 * <p>
 * Punto de extensión: cada paso publica un {@link TwoFactorEvent} (sin listener por ahora).
 */
@Service
public class TwoFactorVerificationService {

    /** Atributo de sesión con el reto pendiente. */
    public static final String SESSION_CHALLENGE = "2FA_CHALLENGE";
    /** Atributo de sesión con el username que ha completado la verificación. */
    public static final String SESSION_VERIFIED_USER = "2FA_VERIFIED_USER";

    public enum ResultadoVerificacion { OK, INCORRECTO, CADUCADO, BLOQUEADO, SIN_RETO }

    public enum ResultadoEnvio { ENVIADO, SIN_EMAIL, ERROR_ENVIO, LIMITE_REENVIOS, SIN_RETO }

    private static final Logger log = LoggerFactory.getLogger(TwoFactorVerificationService.class);
    private static final int SALT_BYTES = 16;

    private final TwoFactorMessageService messageService;
    private final ApplicationEventPublisher publisher;
    private final Duration caducidad;
    private final int maxIntentos;
    private final int maxReenvios;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired
    public TwoFactorVerificationService(TwoFactorMessageService messageService,
                                        ApplicationEventPublisher publisher,
                                        @Value("${app.2fa.caducidad-minutos:10}") long caducidadMinutos,
                                        @Value("${app.2fa.max-intentos:5}") int maxIntentos,
                                        @Value("${app.2fa.max-reenvios:3}") int maxReenvios) {
        this(messageService, publisher, caducidadMinutos, maxIntentos, maxReenvios, Clock.systemUTC());
    }

    TwoFactorVerificationService(TwoFactorMessageService messageService, ApplicationEventPublisher publisher,
                                 long caducidadMinutos, int maxIntentos, int maxReenvios, Clock clock) {
        this.messageService = messageService;
        this.publisher = publisher;
        this.caducidad = Duration.ofMinutes(caducidadMinutos);
        this.maxIntentos = maxIntentos;
        this.maxReenvios = maxReenvios;
        this.clock = clock;
    }

    /** Indica si la sesión ha completado la verificación para exactamente este usuario. */
    public boolean estaVerificado(HttpSession session, String username) {
        return session != null && username != null && username.equals(session.getAttribute(SESSION_VERIFIED_USER));
    }

    /** Indica si la sesión tiene un reto pendiente emitido para este usuario. */
    public boolean tieneReto(HttpSession session, String username) {
        return retoDe(session, username) != null;
    }

    /** Genera un código nuevo para el usuario, guarda su hash en la sesión y lo envía por correo. */
    public ResultadoEnvio emitir(HttpSession session, User user) {
        String username = user.getUsername();
        if (user.getEmail() == null || user.getEmail().isBlank()) {
            session.removeAttribute(SESSION_CHALLENGE);
            log.warn("Verificación en dos pasos sin correo de destino para el usuario {}", username);
            return ResultadoEnvio.SIN_EMAIL;
        }
        String code = messageService.generateVerificationCode();
        byte[] salt = nuevaSal();
        TwoFactorChallenge reto = new TwoFactorChallenge(username, salt, hash(salt, code), clock.instant().plus(caducidad));
        session.removeAttribute(SESSION_VERIFIED_USER);
        session.setAttribute(SESSION_CHALLENGE, reto);
        if (!enviar(user, code)) {
            session.removeAttribute(SESSION_CHALLENGE);
            return ResultadoEnvio.ERROR_ENVIO;
        }
        publicar(TwoFactorEvent.Tipo.ENVIADO, username);
        return ResultadoEnvio.ENVIADO;
    }

    /** Sustituye el código pendiente por uno nuevo, respetando el límite de reenvíos. */
    public ResultadoEnvio reenviar(HttpSession session, User user) {
        String username = user.getUsername();
        TwoFactorChallenge reto = retoDe(session, username);
        if (reto == null) {
            return ResultadoEnvio.SIN_RETO;
        }
        if (reto.getResends() >= maxReenvios) {
            return ResultadoEnvio.LIMITE_REENVIOS;
        }
        if (user.getEmail() == null || user.getEmail().isBlank()) {
            return ResultadoEnvio.SIN_EMAIL;
        }
        String code = messageService.generateVerificationCode();
        byte[] salt = nuevaSal();
        reto.renovar(salt, hash(salt, code), clock.instant().plus(caducidad));
        session.setAttribute(SESSION_CHALLENGE, reto);
        if (!enviar(user, code)) {
            return ResultadoEnvio.ERROR_ENVIO;
        }
        publicar(TwoFactorEvent.Tipo.REENVIADO, username);
        return ResultadoEnvio.ENVIADO;
    }

    /**
     * Comprueba el código para el usuario autenticado. Solo se tiene en cuenta el reto emitido para ese usuario
     * en esta sesión. Si acierta, el reto se elimina (uso único) y la sesión queda verificada para ese usuario.
     */
    public ResultadoVerificacion verificar(HttpSession session, String username, String code) {
        TwoFactorChallenge reto = retoDe(session, username);
        if (reto == null) {
            return ResultadoVerificacion.SIN_RETO;
        }
        if (clock.instant().isAfter(reto.getExpiresAt())) {
            session.removeAttribute(SESSION_CHALLENGE);
            publicar(TwoFactorEvent.Tipo.CADUCADO, username);
            return ResultadoVerificacion.CADUCADO;
        }
        if (reto.getAttempts() >= maxIntentos) {
            session.removeAttribute(SESSION_CHALLENGE);
            publicar(TwoFactorEvent.Tipo.BLOQUEO, username);
            return ResultadoVerificacion.BLOQUEADO;
        }
        String normalizado = code == null ? "" : code.trim();
        if (!normalizado.isEmpty() && MessageDigest.isEqual(reto.getCodeHash(), hash(reto.getSalt(), normalizado))) {
            session.removeAttribute(SESSION_CHALLENGE);
            session.setAttribute(SESSION_VERIFIED_USER, username);
            publicar(TwoFactorEvent.Tipo.VERIFICADO, username);
            return ResultadoVerificacion.OK;
        }
        reto.registrarIntentoFallido();
        session.setAttribute(SESSION_CHALLENGE, reto);
        publicar(TwoFactorEvent.Tipo.FALLO, username);
        if (reto.getAttempts() >= maxIntentos) {
            session.removeAttribute(SESSION_CHALLENGE);
            publicar(TwoFactorEvent.Tipo.BLOQUEO, username);
            return ResultadoVerificacion.BLOQUEADO;
        }
        return ResultadoVerificacion.INCORRECTO;
    }

    public int intentosRestantes(HttpSession session, String username) {
        TwoFactorChallenge reto = retoDe(session, username);
        return reto == null ? 0 : Math.max(0, maxIntentos - reto.getAttempts());
    }

    public int reenviosRestantes(HttpSession session, String username) {
        TwoFactorChallenge reto = retoDe(session, username);
        return reto == null ? 0 : Math.max(0, maxReenvios - reto.getResends());
    }

    public long getCaducidadMinutos() {
        return caducidad.toMinutes();
    }

    /** Elimina cualquier estado de verificación de la sesión. */
    public void limpiar(HttpSession session) {
        if (session != null) {
            session.removeAttribute(SESSION_CHALLENGE);
            session.removeAttribute(SESSION_VERIFIED_USER);
        }
    }

    private TwoFactorChallenge retoDe(HttpSession session, String username) {
        if (session == null || username == null) {
            return null;
        }
        Object valor = session.getAttribute(SESSION_CHALLENGE);
        if (valor instanceof TwoFactorChallenge && username.equals(((TwoFactorChallenge) valor).getUsername())) {
            return (TwoFactorChallenge) valor;
        }
        return null;
    }

    private boolean enviar(User user, String code) {
        try {
            messageService.sendVerificationCode(user.getEmpresa() != null ? user.getEmpresa().getId() : null, user.getEmail(), code);
            return true;
        } catch (MessagingException | RuntimeException e) {
            log.error("No se pudo enviar el código de verificación al usuario {}: {}", user.getUsername(), e.getMessage());
            return false;
        }
    }

    private void publicar(TwoFactorEvent.Tipo tipo, String username) {
        if (publisher != null) {
            publisher.publishEvent(new TwoFactorEvent(this, tipo, username));
        }
    }

    private byte[] nuevaSal() {
        byte[] salt = new byte[SALT_BYTES];
        secureRandom.nextBytes(salt);
        return salt;
    }

    static byte[] hash(byte[] salt, String code) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update(salt);
            return digest.digest(code.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
