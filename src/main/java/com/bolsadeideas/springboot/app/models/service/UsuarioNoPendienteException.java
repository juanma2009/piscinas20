package com.bolsadeideas.springboot.app.models.service;

/** P-145: el usuario no esta PENDIENTE_ACTIVACION, asi que no necesita enlace de activacion (409). */
public class UsuarioNoPendienteException extends RuntimeException {
    public UsuarioNoPendienteException() {
        super("El usuario ya está activo; no necesita enlace de activación.");
    }
}
