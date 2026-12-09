package com.bolsadeideas.springboot.app.models.dto;

import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import lombok.Getter;

/**
 * Resultado de {@code PresupuestoService.guardar}: el presupuesto guardado y, si se ha
 * editado uno ya {@code ENVIADO} (S3), el aviso de volver a enviarlo.
 */
@Getter
public class PresupuestoGuardado {
    private final Presupuesto presupuesto;
    private final boolean alta;
    /** null si no hay aviso. */
    private final String aviso;

    public PresupuestoGuardado(Presupuesto presupuesto, boolean alta, String aviso) {
        this.presupuesto = presupuesto;
        this.alta = alta;
        this.aviso = aviso;
    }
}
