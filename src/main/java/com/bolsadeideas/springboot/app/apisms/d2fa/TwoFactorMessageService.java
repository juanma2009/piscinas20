package com.bolsadeideas.springboot.app.apisms.d2fa;

import com.bolsadeideas.springboot.app.models.service.CorreoService;
import com.bolsadeideas.springboot.app.models.service.ResultadoEnvio;
import com.bolsadeideas.springboot.app.models.service.TipoCorreo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.mail.MessagingException;
import java.security.SecureRandom;

@Service
public class TwoFactorMessageService {

    private final SecureRandom random = new SecureRandom();
    @Autowired
    private CorreoService correoService;

    /**
     * Genera un código de verificación de 6 dígitos.
     */
    public String generateVerificationCode() {
        return String.format("%06d", random.nextInt(1_000_000));
    }

    /**
     * Envía el código de verificación al correo del usuario por {@link CorreoService} (P-145 1b: remitente de la
     * empresa y registro del intento, sin el código). El código nunca se escribe en el log ni en el registro.
     *
     * @param empresaId empresa del usuario (null si no tiene: se envía como plataforma)
     * @param email     El correo electrónico del usuario.
     * @param code      El código de verificación.
     * @throws MessagingException si el correo no se pudo enviar (con el motivo para el usuario).
     */
    public void sendVerificationCode(Long empresaId, String email, String code) throws MessagingException {
        ResultadoEnvio resultado = correoService.enviar(TipoCorreo.CODIGO_2FA, empresaId, email,
                "Código de Verificación de Dos Factores",
                "<p>Tu código de verificación es: <strong>" + code + "</strong></p>");
        if (!resultado.enviado()) {
            throw new MessagingException(resultado.motivo());
        }
    }
}
