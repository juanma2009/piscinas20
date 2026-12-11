package com.bolsadeideas.springboot.app.models.service.auditoria;

/** Opción del desplegable de usuarios del filtro: id y texto "Nombre visible (usuario)". */
public final class OpcionUsuario {

    private final Long id;
    private final String texto;

    public OpcionUsuario(Long id, String texto) {
        this.id = id;
        this.texto = texto;
    }

    public Long getId() {
        return id;
    }

    public String getTexto() {
        return texto;
    }
}
