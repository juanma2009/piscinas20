package com.bolsadeideas.springboot.app.models.service.tiendaonline;

import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoya;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoyaMetal;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Precio orientativo de una joya segun los metales elegidos (P-118, N1). */
@Service
public class PrecioJoyaService {

    public BigDecimal calcular(TiendaJoya joya, Long metalPrincipalId, Long segundoMetalId) {
        if (joya == null || metalPrincipalId == null) {
            throw new IllegalArgumentException("Falta el metal principal");
        }
        TiendaJoyaMetal principal = admitido(joya, metalPrincipalId);
        BigDecimal total = nz(joya.getPrecioBase());
        if (segundoMetalId == null) {
            return redondear(total.add(nz(principal.getSuplemento())));
        }
        if (!joya.isAdmiteDosMetales()) {
            throw new IllegalArgumentException("La joya no admite dos metales");
        }
        if (segundoMetalId.equals(metalPrincipalId)) {
            throw new IllegalArgumentException("El segundo metal debe ser distinto del principal");
        }
        TiendaJoyaMetal segundo = admitido(joya, segundoMetalId);
        BigDecimal mayor = nz(principal.getSuplemento()).max(nz(segundo.getSuplemento()));
        return redondear(total.add(mayor).add(nz(joya.getSuplementoDosMetales())));
    }

    /** "Desde X": precio base mas el menor suplemento de los metales admitidos. */
    public BigDecimal precioDesde(TiendaJoya joya) {
        BigDecimal menor = joya.getMetales().stream()
                .map(m -> nz(m.getSuplemento()))
                .min(BigDecimal::compareTo)
                .orElse(BigDecimal.ZERO);
        return redondear(nz(joya.getPrecioBase()).add(menor));
    }

    private TiendaJoyaMetal admitido(TiendaJoya joya, Long metalId) {
        return joya.getMetales().stream()
                .filter(m -> m.getMetal() != null && metalId.equals(m.getMetal().getId()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Metal no admitido en la joya: " + metalId));
    }

    private static BigDecimal nz(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }

    private static BigDecimal redondear(BigDecimal v) { return v.setScale(2, RoundingMode.HALF_UP); }
}
