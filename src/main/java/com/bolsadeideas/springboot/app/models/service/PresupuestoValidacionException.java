package com.bolsadeideas.springboot.app.models.service;

import java.util.Collections;
import java.util.List;

/** Errores de validación del formulario de presupuesto (criterio 5 de P-117). No se guarda nada. */
public class PresupuestoValidacionException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final List<String> errores;

    public PresupuestoValidacionException(List<String> errores) {
        super(String.join(" ", errores));
        this.errores = Collections.unmodifiableList(errores);
    }

    public List<String> getErrores() {
        return errores;
    }
}
