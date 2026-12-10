package com.bolsadeideas.springboot.app.models.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Cabecera del formulario {@code POST /presupuestos/form} (P-117). Sustituye al enlace directo
 * de la entidad {@code Presupuesto} (regla Sonar S4684): solo lleva los campos editables y los
 * ids de cliente y pedido, con los mismos nombres de parámetro del formulario. Las líneas llegan
 * aparte como {@link LineaPresupuestoForm}. El servicio vuelve a cargar cada id filtrando por empresa.
 */
@Getter
@Setter
@NoArgsConstructor
public class PresupuestoForm {

    /** Solo en edición (campo oculto). */
    private Long id;
    private Long clienteId;
    /** Opcional. */
    private Long pedidoId;
    private LocalDate fechaEmision;
    private LocalDate fechaValidez;
    private BigDecimal ivaPorcentaje;
    /** Vacío = sin retención. */
    private BigDecimal retencionIrpf;
    private String concepto;
    private String observaciones;
    private String condiciones;
}
