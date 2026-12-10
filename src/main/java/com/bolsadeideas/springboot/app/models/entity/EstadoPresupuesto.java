package com.bolsadeideas.springboot.app.models.entity;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Estados de un presupuesto (P-117, supuesto S1).
 *
 * <p>{@link #CADUCADO} nunca se guarda en base de datos: se calcula al leer
 * (estado {@code BORRADOR} o {@code ENVIADO} con la fecha de validez ya pasada)
 * y solo se usa para filtrar y mostrar. {@code CONVERTIDO} llegará en la fase 4.
 */
public enum EstadoPresupuesto {
    BORRADOR("Borrador"),
    ENVIADO("Enviado"),
    ACEPTADO("Aceptado"),
    RECHAZADO("Rechazado"),
    CADUCADO("Caducado");

    private final String etiqueta;

    EstadoPresupuesto(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }

    /**
     * Transiciones manuales permitidas (S1):
     * BORRADOR → ENVIADO, ACEPTADO o RECHAZADO; ENVIADO → ACEPTADO o RECHAZADO;
     * ACEPTADO o RECHAZADO → BORRADOR ("Reabrir"). CADUCADO no es origen ni destino.
     */
    public boolean puedePasarA(EstadoPresupuesto destino) {
        return destino != null && destinosPermitidos().contains(destino);
    }

    /** Destinos válidos desde este estado guardado (para pintar solo los botones permitidos). */
    public Set<EstadoPresupuesto> destinosPermitidos() {
        switch (this) {
            case BORRADOR:
                return Collections.unmodifiableSet(EnumSet.of(ENVIADO, ACEPTADO, RECHAZADO));
            case ENVIADO:
                return Collections.unmodifiableSet(EnumSet.of(ACEPTADO, RECHAZADO));
            case ACEPTADO:
            case RECHAZADO:
                return Collections.unmodifiableSet(EnumSet.of(BORRADOR));
            default:
                return Collections.emptySet();
        }
    }

    /** S3: solo se editan los presupuestos en BORRADOR o ENVIADO. */
    public boolean permiteEdicion() {
        return this == BORRADOR || this == ENVIADO;
    }

    /** Estados que se pueden guardar en la columna {@code presupuestos.estado}. */
    public boolean esPersistible() {
        return this != CADUCADO;
    }
}
