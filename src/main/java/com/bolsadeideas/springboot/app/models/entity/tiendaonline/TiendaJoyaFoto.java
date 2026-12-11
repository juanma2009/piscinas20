package com.bolsadeideas.springboot.app.models.entity.tiendaonline;

import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.util.TenantContext;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Filter;

import javax.persistence.*;
import java.time.LocalDateTime;

/** Foto de una joya en Cloudinary. El {@code publicId} no se expone al navegador. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "tienda_joya_fotos",
        indexes = @Index(name = "ix_tienda_joya_fotos_joya", columnList = "joya_id"))
@Filter(name = "tenantFilter", condition = "empresa_id = :tenantId")
public class TiendaJoyaFoto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "joya_id", nullable = false)
    private TiendaJoya joya;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "empresa_id", nullable = false)
    private Empresa empresa;

    @Column(nullable = false, length = 500)
    private String url;

    @JsonIgnore
    @Column(name = "public_id", nullable = false, length = 255)
    private String publicId;

    @Column(nullable = false)
    private boolean principal;

    @Column(nullable = false)
    private int orden;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        createdAt = LocalDateTime.now();
        if (empresa == null && TenantContext.getCurrentTenant() != null) {
            Empresa e = new Empresa();
            e.setId(TenantContext.getCurrentTenant());
            empresa = e;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TiendaJoyaFoto)) return false;
        return id != null && id.equals(((TiendaJoyaFoto) o).id);
    }

    @Override
    public int hashCode() { return getClass().hashCode(); }
}
