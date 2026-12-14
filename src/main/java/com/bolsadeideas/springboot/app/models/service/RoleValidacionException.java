package com.bolsadeideas.springboot.app.models.service;

/**
 * P-134: error de negocio al gestionar o asignar roles (código repetido, rol del sistema, rol en uso,
 * rol no asignable...). El mensaje es para el usuario. Extiende {@link IllegalArgumentException} para que
 * el alta de usuarios ({@code UserApiErrorAdvice}) lo siga traduciendo a 400 sin cambios.
 */
public class RoleValidacionException extends IllegalArgumentException {
    public RoleValidacionException(String message) {
        super(message);
    }
}
