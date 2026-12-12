package com.bolsadeideas.springboot.app.models.dto.tiendaonline;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Fila "metal admitido" del formulario de joya. {@code nombre} solo sirve para mostrar. */
@Getter
@Setter
@NoArgsConstructor
public class MetalAdmitidoForm {
    private Long metalId;
    private String nombre;
    private boolean admite;
    private BigDecimal suplemento = BigDecimal.ZERO;

    public MetalAdmitidoForm(Long metalId, String nombre, boolean admite, BigDecimal suplemento) {
        this.metalId = metalId;
        this.nombre = nombre;
        this.admite = admite;
        this.suplemento = suplemento;
    }
}
