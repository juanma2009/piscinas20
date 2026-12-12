package com.bolsadeideas.springboot.app.models.entity.tiendaonline;

import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.util.TenantContext;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Filter;

import javax.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Joya del catalogo de la Tienda online (P-118). Separada del inventario. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "tienda_joyas",
        uniqueConstraints = @UniqueConstraint(name = "uk_tienda_joyas_empresa_referencia",
                columnNames = {"empresa_id", "referencia"}),
        indexes = @Index(name = "ix_tienda_joyas_empresa_publicada_orden",
                columnList = "empresa_id, publicada, orden"))
@Filter(name = "tenantFilter", condition = "empresa_id = :tenantId")
public class TiendaJoya {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false)
    private Empresa empresa;

    @Column(nullable = false, length = 30)
    private String referencia;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(length = 2000)
    private String descripcion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CategoriaJoya categoria;

    @Column(name = "precio_base", nullable = false, precision = 12, scale = 2)
    private BigDecimal precioBase = BigDecimal.ZERO;

    @Column(name = "admite_dos_metales", nullable = false)
    private boolean admiteDosMetales;

    @Column(name = "suplemento_dos_metales", nullable = false, precision = 12, scale = 2)
    private BigDecimal suplementoDosMetales = BigDecimal.ZERO;

    @Column(name = "medida_etiqueta", length = 30)
    private String medidaEtiqueta;

    @Column(name = "medida_obligatoria", nullable = false)
    private boolean medidaObligatoria;

    @Column(nullable = false)
    private boolean publicada;

    @Column(nullable = false)
    private int orden;

    /** Lo rellena F2 (publicar desde un pedido). */
    @Column(name = "pedido_origen_id")
    private Long pedidoOrigenId;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @OneToMany(mappedBy = "joya", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("id")
    private List<TiendaJoyaMetal> metales = new ArrayList<>();

    @OneToMany(mappedBy = "joya", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("orden")
    private List<TiendaJoyaMedida> medidas = new ArrayList<>();

    @OneToMany(mappedBy = "joya", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("orden")
    private List<TiendaJoyaFoto> fotos = new ArrayList<>();

    @PrePersist
    public void prePersist() {
        LocalDateTime ahora = LocalDateTime.now();
        createdAt = ahora;
        updatedAt = ahora;
        if (empresa == null && TenantContext.getCurrentTenant() != null) {
            Empresa e = new Empresa();
            e.setId(TenantContext.getCurrentTenant());
            empresa = e;
        }
    }

    @PreUpdate
    public void preUpdate() {
        updatedAt = LocalDateTime.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TiendaJoya)) return false;
        TiendaJoya otra = (TiendaJoya) o;
        return id != null && id.equals(otra.id);
    }

    @Override
    public int hashCode() { return getClass().hashCode(); }
}
