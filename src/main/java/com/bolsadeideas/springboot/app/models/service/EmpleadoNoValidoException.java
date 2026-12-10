package com.bolsadeideas.springboot.app.models.service;

/** P-115: el joyero recibido en el formulario de pedido no se puede asignar. El mensaje es para el usuario. */
public class EmpleadoNoValidoException extends RuntimeException {
    public EmpleadoNoValidoException(String mensaje) {
        super(mensaje);
    }
}
