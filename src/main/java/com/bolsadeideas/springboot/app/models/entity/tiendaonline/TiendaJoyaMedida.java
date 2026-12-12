package com.bolsadeideas.springboot.app.models.entity.tiendaonline;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import javax.persistence.*;

/** Valor de medida (talla, longitud...) que el cliente puede elegir. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "tienda_joya_medidas",
        uniqueConstraints = @UniqueConstraint(name = "uk_tienda_joya_medida", columnNames = {"joya_id", "valor"}))
public class TiendaJoyaMedida {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "joya_id", nullable = false)
    private TiendaJoya joya;

    @Column(nullable = false, length = 20)
    private String valor;

    @Column(nullable = false)
    private int orden;

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof TiendaJoyaMedida)) return false;
        return id != null && id.equals(((TiendaJoyaMedida) o).id);
    }

    @Override
    public int hashCode() { return getClass().hashCode(); }
}
