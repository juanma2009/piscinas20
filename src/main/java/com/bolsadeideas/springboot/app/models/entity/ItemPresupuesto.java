package com.bolsadeideas.springboot.app.models.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.*;
import java.io.Serializable;
import java.math.BigDecimal;

/**
 * Línea de un presupuesto (P-117, S4). Siempre referencia un producto del catálogo
 * de la empresa y guarda el snapshot del concepto y del precio unitario sin IVA.
 * El {@code importe} lo calcula el servicio.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "presupuestos_items",
        indexes = @Index(name = "ix_presupuestos_items_presupuesto", columnList = "presupuesto_id"))
public class ItemPresupuesto implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "presupuesto_id", nullable = false)
    private Presupuesto presupuesto;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    @Column(name = "orden", nullable = false)
    private Integer orden;

    /** Snapshot del nombre del producto al añadir la línea. */
    @Column(name = "concepto", length = 500, nullable = false)
    private String concepto;

    @Column(name = "cantidad", precision = 12, scale = 3, nullable = false)
    private BigDecimal cantidad;

    /** Precio unitario sin IVA (snapshot, editable). */
    @Column(name = "precio_unitario", precision = 12, scale = 2, nullable = false)
    private BigDecimal precioUnitario;

    /** Porcentaje de descuento 0–100. */
    @Column(name = "descuento", precision = 5, scale = 2, nullable = false)
    private BigDecimal descuento = BigDecimal.ZERO;

    @Column(name = "importe", precision = 12, scale = 2, nullable = false)
    private BigDecimal importe = BigDecimal.ZERO;
}
