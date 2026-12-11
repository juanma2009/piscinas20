package com.bolsadeideas.springboot.app.models.service.tiendaonline;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/** Joya inexistente o de otra empresa (se responde 404 en ambos casos). */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class TiendaJoyaNoEncontradaException extends RuntimeException {
    public TiendaJoyaNoEncontradaException(Long id) {
        super("Joya no encontrada: " + id);
    }
}
