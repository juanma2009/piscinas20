package com.bolsadeideas.springboot.app.models.entity;

/**
 * Tipos de mensaje que una empresa puede activar/desactivar y personalizar
 * (tabla {@code plantillas_mensaje}). Si una empresa no tiene fila para un tipo,
 * se aplican {@link #isActivoPorDefecto()} y {@link #getTextoPorDefecto()}.
 * P-122 y P-117 añadirán los tipos de WhatsApp.
 */
public enum TipoMensaje {

    SMS_PEDIDO_TERMINADO(Canal.SMS, true,
            "Su pedido: {pedido} ha sido finalizado. Gracias por su confianza, puede pasar a recoger cuando pueda!");

    public enum Canal { SMS, WHATSAPP }

    private final Canal canal;
    private final boolean activoPorDefecto;
    private final String textoPorDefecto;

    TipoMensaje(Canal canal, boolean activoPorDefecto, String textoPorDefecto) {
        this.canal = canal;
        this.activoPorDefecto = activoPorDefecto;
        this.textoPorDefecto = textoPorDefecto;
    }

    public Canal getCanal() {
        return canal;
    }

    public boolean isActivoPorDefecto() {
        return activoPorDefecto;
    }

    public String getTextoPorDefecto() {
        return textoPorDefecto;
    }
}
