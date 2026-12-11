package com.bolsadeideas.springboot.app.apisms.d2fa;

import org.springframework.context.ApplicationEvent;

/**
 * Evento publicado por {@link TwoFactorVerificationService} en cada paso de la verificación en dos pasos.
 * Punto de extensión: hoy no hay ningún listener; la auditoría (P-120) se suscribirá con un
 * {@code @EventListener} sin tocar el filtro ni el controlador. Nunca contiene el código.
 */
public class TwoFactorEvent extends ApplicationEvent {

    private static final long serialVersionUID = 1L;

    public enum Tipo { ENVIADO, REENVIADO, VERIFICADO, FALLO, BLOQUEO, CADUCADO }

    private final Tipo tipo;
    private final String username;

    public TwoFactorEvent(Object source, Tipo tipo, String username) {
        super(source);
        this.tipo = tipo;
        this.username = username;
    }

    public Tipo getTipo() {
        return tipo;
    }

    public String getUsername() {
        return username;
    }
}
