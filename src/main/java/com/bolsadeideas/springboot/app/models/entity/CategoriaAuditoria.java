package com.bolsadeideas.springboot.app.models.entity;

/** Categoría de un evento de auditoría (P-120, columna {@code auditoria_eventos.categoria}). */
public enum CategoriaAuditoria {
    ACCESO("Acceso"),
    ACCION("Acción"),
    NAVEGACION("Navegación");

    private final String texto;

    CategoriaAuditoria(String texto) {
        this.texto = texto;
    }

    public String getTexto() {
        return texto;
    }
}
