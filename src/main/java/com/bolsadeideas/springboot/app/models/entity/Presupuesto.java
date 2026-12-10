package com.bolsadeideas.springboot.app.models.entity;

import com.bolsadeideas.springboot.app.util.TenantContext;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Filter;

import javax.persistence.*;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Presupuesto de una empresa a uno de sus clientes (P-117).
 *
 * <p>Los importes ({@code baseImponible}, {@code cuotaIva}, {@code cuotaRetencion},
 * {@code total}) los calcula y guarda el servicio; aquí no hay getters que los recalculen.
 * El {@code @FilterDef} de {@code tenantFilter} está declarado en {@link Factura}.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "presupuestos",
        uniqueConstraints = @UniqueConstraint(name = "uk_presupuestos_empresa_ejercicio_numero",
                columnNames = {"empresa_id", "ejercicio", "numero_serie"}),
        indexes = {
                @Index(name = "ix_presupuestos_empresa_fecha", columnList = "empresa_id, fecha_emision"),
                @Index(name = "ix_presupuestos_empresa_cliente", columnList = "empresa_id, cliente_id"),
                @Index(name = "ix_presupuestos_empresa_estado", columnList = "empresa_id, estado")
        })
@Filter(name = "tenantFilter", condition = "empresa_id = :tenantId")
public class Presupuesto implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false)
    private Empresa empresa;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "cliente_id", nullable = false)
    private Cliente cliente;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_id")
    private Pedido pedido;

    /** Número visible, formato {@code PR-AAAA-NNNNNN}. No cambia nunca. */
    @Column(name = "numero", length = 20, nullable = false)
    private String numero;

    /** Año de la fecha de emisión con el que se asignó el número. */
    @Column(name = "ejercicio", nullable = false)
    private Integer ejercicio;

    /** Correlativo dentro de (empresa, ejercicio). */
    @Column(name = "numero_serie", nullable = false)
    private Integer numeroSerie;

    @Column(name = "fecha_emision", nullable = false)
    private LocalDate fechaEmision;

    @Column(name = "fecha_validez", nullable = false)
    private LocalDate fechaValidez;

    /** Estado guardado. Nunca {@link EstadoPresupuesto#CADUCADO}. */
    @Enumerated(EnumType.STRING)
    @Column(name = "estado", length = 20, nullable = false)
    private EstadoPresupuesto estado = EstadoPresupuesto.BORRADOR;

    @Column(name = "concepto", length = 255)
    private String concepto;

    @Column(name = "observaciones", length = 2000)
    private String observaciones;

    @Column(name = "condiciones", length = 2000)
    private String condiciones;

    @Column(name = "iva_porcentaje", precision = 5, scale = 2, nullable = false)
    private BigDecimal ivaPorcentaje;

    /** Porcentaje de retención IRPF; null = sin retención (solo clientes empresa, S5). */
    @Column(name = "retencion_irpf", precision = 5, scale = 2)
    private BigDecimal retencionIrpf;

    @Column(name = "cuota_retencion", precision = 12, scale = 2, nullable = false)
    private BigDecimal cuotaRetencion = BigDecimal.ZERO;

    @Column(name = "base_imponible", precision = 12, scale = 2, nullable = false)
    private BigDecimal baseImponible = BigDecimal.ZERO;

    @Column(name = "cuota_iva", precision = 12, scale = 2, nullable = false)
    private BigDecimal cuotaIva = BigDecimal.ZERO;

    @Column(name = "total", precision = 12, scale = 2, nullable = false)
    private BigDecimal total = BigDecimal.ZERO;

    @Column(name = "creado_por", length = 100)
    private String creadoPor;

    @Column(name = "create_at")
    private LocalDateTime createAt;

    @Column(name = "update_at")
    private LocalDateTime updateAt;

    /** Reservado para las fases 2 y 3 (envío por email o SMS). */
    @Column(name = "fecha_envio")
    private LocalDateTime fechaEnvio;

    /** Se rellena al pasar a ACEPTADO o RECHAZADO. */
    @Column(name = "fecha_respuesta")
    private LocalDateTime fechaRespuesta;

    @OneToMany(mappedBy = "presupuesto", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orden")
    private List<ItemPresupuesto> items = new ArrayList<>();

    @PrePersist
    public void prePersist() {
        LocalDateTime ahora = LocalDateTime.now();
        createAt = ahora;
        updateAt = ahora;
        if (this.empresa == null && TenantContext.getCurrentTenant() != null) {
            Empresa e = new Empresa();
            e.setId(TenantContext.getCurrentTenant());
            this.empresa = e;
        }
        comprobarEstadoPersistible();
    }

    @PreUpdate
    public void preUpdate() {
        updateAt = LocalDateTime.now();
        comprobarEstadoPersistible();
    }

    private void comprobarEstadoPersistible() {
        if (estado != null && !estado.esPersistible()) {
            throw new IllegalStateException("El estado " + estado + " no se guarda: se calcula al leer");
        }
    }

    /** Añade la línea, fija la relación inversa y, si no tiene orden, la pone al final. */
    public void addItem(ItemPresupuesto item) {
        item.setPresupuesto(this);
        if (item.getOrden() == null) {
            item.setOrden(items.size() + 1);
        }
        items.add(item);
    }

    /** Vacía las líneas (con orphanRemoval se borran al guardar). */
    public void clearItems() {
        for (ItemPresupuesto item : items) {
            item.setPresupuesto(null);
        }
        items.clear();
    }

    /** S1: caducado si está en BORRADOR o ENVIADO y la validez es anterior a hoy. */
    @Transient
    public boolean isCaducado() {
        return isCaducado(LocalDate.now());
    }

    @Transient
    public boolean isCaducado(LocalDate hoy) {
        return (estado == EstadoPresupuesto.BORRADOR || estado == EstadoPresupuesto.ENVIADO)
                && fechaValidez != null && fechaValidez.isBefore(hoy);
    }

    /** Estado a mostrar: CADUCADO si corresponde, si no el guardado. */
    @Transient
    public EstadoPresupuesto getEstadoVisible() {
        return isCaducado() ? EstadoPresupuesto.CADUCADO : estado;
    }
}
