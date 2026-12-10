package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.EstadoPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.criteria.Predicate;
import javax.persistence.criteria.Root;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Filtros del listado de presupuestos (P-117). El primer predicado es siempre
 * {@code empresa.id = empresaId}; sin empresa no se construye la especificación.
 */
public final class PresupuestoSpecs {

    /** Orden del listado: fecha de emisión descendente y número descendente. */
    public static final Sort ORDEN_LISTADO = Sort.by(Sort.Order.desc("fechaEmision"), Sort.Order.desc("numeroSerie"));

    private static final List<EstadoPresupuesto> VIVOS = Arrays.asList(EstadoPresupuesto.BORRADOR, EstadoPresupuesto.ENVIADO);

    private PresupuestoSpecs() {
    }

    /**
     * @param empresaId obligatorio
     * @param clienteId opcional
     * @param estado    opcional. {@code CADUCADO}: BORRADOR/ENVIADO con validez &lt; hoy.
     *                  {@code BORRADOR}/{@code ENVIADO}: ese estado y no caducado.
     *                  {@code ACEPTADO}/{@code RECHAZADO}: ese estado.
     * @param desde     opcional, fecha de emisión mínima (inclusive)
     * @param hasta     opcional, fecha de emisión máxima (inclusive)
     * @param numero    opcional, texto contenido en el número (sin distinguir mayúsculas)
     * @param hoy       fecha de referencia para calcular la caducidad
     */
    public static Specification<Presupuesto> filtrar(Long empresaId, Long clienteId, EstadoPresupuesto estado,
                                                     LocalDate desde, LocalDate hasta, String numero, LocalDate hoy) {
        if (empresaId == null) {
            throw new IllegalArgumentException("empresaId es obligatorio");
        }
        final LocalDate referencia = hoy != null ? hoy : LocalDate.now();
        return (root, query, cb) -> {
            List<Predicate> predicados = new ArrayList<>();
            predicados.add(cb.equal(root.get("empresa").get("id"), empresaId));
            if (clienteId != null) {
                predicados.add(cb.equal(root.get("cliente").get("id"), clienteId));
            }
            if (estado != null) {
                predicadosEstado(root, cb, estado, referencia, predicados);
            }
            predicadosFechaYNumero(root, cb, desde, hasta, numero, predicados);
            return cb.and(predicados.toArray(new Predicate[0]));
        };
    }

    private static void predicadosEstado(Root<Presupuesto> root, CriteriaBuilder cb, EstadoPresupuesto estado,
                                         LocalDate referencia, List<Predicate> predicados) {
        switch (estado) {
            case CADUCADO:
                predicados.add(root.get("estado").in(VIVOS));
                predicados.add(cb.lessThan(root.get("fechaValidez"), referencia));
                break;
            case BORRADOR:
            case ENVIADO:
                predicados.add(cb.equal(root.get("estado"), estado));
                predicados.add(cb.greaterThanOrEqualTo(root.get("fechaValidez"), referencia));
                break;
            default:
                predicados.add(cb.equal(root.get("estado"), estado));
        }
    }

    private static void predicadosFechaYNumero(Root<Presupuesto> root, CriteriaBuilder cb, LocalDate desde,
                                               LocalDate hasta, String numero, List<Predicate> predicados) {
        if (desde != null) {
            predicados.add(cb.greaterThanOrEqualTo(root.get("fechaEmision"), desde));
        }
        if (hasta != null) {
            predicados.add(cb.lessThanOrEqualTo(root.get("fechaEmision"), hasta));
        }
        if (numero != null && !numero.trim().isEmpty()) {
            String patron = "%" + escaparLike(numero.trim().toUpperCase(Locale.ROOT)) + "%";
            predicados.add(cb.like(cb.upper(root.get("numero")), patron, '\\'));
        }
    }

    private static String escaparLike(String texto) {
        return texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
