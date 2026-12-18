package com.bolsadeideas.springboot.app.models.service;

/**
 * P-145: tipos de correo que salen por {@link CorreoService}. Se guardan por nombre en {@code correo_envios.tipo}
 * (VARCHAR(30)): no renombrar valores existentes.
 */
public enum TipoCorreo {
    ACTIVACION("Activación de usuario"),
    ALTA_EMPRESA("Alta de empresa"),
    CITA("Confirmación de cita"),
    GESTOR("Documentación al gestor"),
    CODIGO_2FA("Código de verificación"),
    RESTABLECER_CONTRASENA("Nueva contraseña");

    private final String etiqueta;

    TipoCorreo(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    /** Texto para mostrar al administrador en la lista de envíos. */
    public String getEtiqueta() {
        return etiqueta;
    }
}
