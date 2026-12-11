package com.bolsadeideas.springboot.app.models.service.tiendaonline;

import java.util.Collections;
import java.util.Map;

/** Errores de formulario detectados en el servidor: campo -> mensaje. */
public class TiendaJoyaValidacionException extends RuntimeException {
    private final Map<String, String> errores;

    public TiendaJoyaValidacionException(Map<String, String> errores) {
        super("Datos de joya no validos: " + errores.keySet());
        this.errores = Collections.unmodifiableMap(errores);
    }

    public Map<String, String> getErrores() { return errores; }
}
