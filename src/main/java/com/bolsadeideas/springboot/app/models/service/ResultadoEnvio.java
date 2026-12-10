package com.bolsadeideas.springboot.app.models.service;

/**
 * P-145: resultado de un intento de envio de correo. {@code motivo} es un texto para el administrador
 * (sin datos tecnicos sensibles) y solo viene relleno si {@code enviado} es false.
 */
public record ResultadoEnvio(boolean enviado, String motivo) {

    public static ResultadoEnvio ok() {
        return new ResultadoEnvio(true, null);
    }

    public static ResultadoEnvio fallo(String motivo) {
        return new ResultadoEnvio(false, motivo);
    }
}
