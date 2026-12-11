package com.bolsadeideas.springboot.app.models.service;

/** P-145: el usuario no existe o es de otra empresa (se responde 404 sin distinguir ambos casos). */
public class UsuarioNoEncontradoException extends RuntimeException {
    public UsuarioNoEncontradoException() {
        super("El usuario no existe");
    }
}
