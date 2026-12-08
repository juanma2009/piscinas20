package com.bolsadeideas.springboot.app.models.entity;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.Filter;

import javax.persistence.*;
import java.io.Serializable;
import java.util.Date;

/**
 * Configuración de un tipo de mensaje al cliente para una empresa (P-126).
 * Una fila por empresa y tipo. Si no hay fila, se usan los valores por defecto de {@link TipoMensaje}.
 * {@code texto} nulo significa "usar el texto por defecto".
 */
@Getter
@Setter
@NoArgsConstructor
@ToString(exclude = "empresa")
@EqualsAndHashCode(of = "id")
@Entity
@Table(name = "plantillas_mensaje",
        uniqueConstraints = @UniqueConstraint(name = "uk_plantillas_mensaje_empresa_tipo",
                columnNames = {"empresa_id", "tipo"}),
        indexes = @Index(name = "ix_plantillas_mensaje_empresa", columnList = "empresa_id"))
@Filter(name = "tenantFilter", condition = "empresa_id = :tenantId")
public class PlantillaMensaje implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final int TEXTO_MAX = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false)
    @com.fasterxml.jackson.annotation.JsonIgnore
    private Empresa empresa;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo", nullable = false, length = 50)
    private TipoMensaje tipo;

    @Column(name = "activa", nullable = false)
    private boolean activa;

    @Column(name = "texto", length = TEXTO_MAX)
    private String texto;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "fecha_modificacion")
    private Date fechaModificacion;

    public PlantillaMensaje(Empresa empresa, TipoMensaje tipo, boolean activa) {
        this.empresa = empresa;
        this.tipo = tipo;
        this.activa = activa;
    }

    /** Objeto no persistido con los valores por defecto del tipo (sin empresa asignada). */
    public static PlantillaMensaje porDefecto(TipoMensaje tipo) {
        PlantillaMensaje p = new PlantillaMensaje();
        p.setTipo(tipo);
        p.setActiva(tipo.isActivoPorDefecto());
        return p;
    }

    @PrePersist
    @PreUpdate
    void marcarModificacion() {
        this.fechaModificacion = new Date();
    }
}
