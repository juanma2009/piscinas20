package com.bolsadeideas.springboot.app.models.service.auditoria;

/** Códigos de motivo de un fallo (columna {@code auditoria_eventos.motivo}). Nunca el mensaje de la excepción. */
public enum MotivoAuditoria {
    CREDENCIALES("Usuario o contraseña incorrectos"),
    USUARIO_DESACTIVADO("Usuario desactivado"),
    CUENTA_BLOQUEADA("Cuenta bloqueada"),
    CUENTA_CADUCADA("Cuenta caducada"),
    CODIGO_INCORRECTO("Código incorrecto"),
    OTRO("Otro motivo");

    private final String texto;

    MotivoAuditoria(String texto) {
        this.texto = texto;
    }

    public String getTexto() {
        return texto;
    }

    /** Texto legible de un código guardado (el propio código si no se reconoce, nulo si es nulo). */
    public static String textoDe(String codigo) {
        if (codigo == null) {
            return null;
        }
        for (MotivoAuditoria m : values()) {
            if (m.name().equals(codigo)) {
                return m.texto;
            }
        }
        return codigo;
    }
}
