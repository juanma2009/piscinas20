package com.bolsadeideas.springboot.app.models.entity.tiendaonline;

import com.bolsadeideas.springboot.app.models.entity.configuracion.Metal;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.*;
import java.math.BigDecimal;

/** Metal admitido en una joya, con su suplemento de precio. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "tienda_joya_metales",
        uniqueConstraints = @UniqueConstraint(name = "uk_tienda_joya_metal", columnNames = {"joya_id", "metal_id"}))
public class TiendaJoyaMetal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "joya_id", nullable = false)
    private TiendaJoya joya;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "metal_id", nullable = false)
    private Metal metal;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal suplemento = BigDecimal.ZERO;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TiendaJoyaMetal)) return false;
        return id != null && id.equals(((TiendaJoyaMetal) o).id);
    }

    @Override
    public int hashCode() { return getClass().hashCode(); }
}
