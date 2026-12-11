package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.AuditoriaEvento;
import com.bolsadeideas.springboot.app.models.entity.CategoriaAuditoria;
import com.bolsadeideas.springboot.app.models.entity.SeccionAuditoria;
import com.bolsadeideas.springboot.app.models.entity.TipoEventoAuditoria;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.criteria.Predicate;
import javax.persistence.criteria.Root;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Filtros de la pantalla de auditoría (P-120, spec D10). Todos los filtros son opcionales salvo la
 * empresa en {@link #filtrarEmpresa}. Fechas: {@code desde} inclusive, {@code hasta} exclusive (el
 * servicio convierte los días de {@code Europe/Madrid} a instantes UTC).
 */
public final class AuditoriaSpecs {

    /** Orden del listado: más recientes primero. */
    public static final Sort ORDEN = Sort.by(Sort.Order.desc("fecha"), Sort.Order.desc("id"));

    private AuditoriaSpecs() {
    }

    /**
     * Eventos de un taller. El primer predicado es siempre {@code empresa_id = empresaId}.
     *
     * @param empresaId obligatorio (de {@code TenantContext.requireTenant()}, nunca de la petición)
     * @throws IllegalArgumentException si {@code empresaId} es nulo
     */
    public static Specification<AuditoriaEvento> filtrarEmpresa(Long empresaId, Long usuarioId, Instant desde,
                                                                Instant hasta, CategoriaAuditoria categoria,
                                                                TipoEventoAuditoria tipo, SeccionAuditoria seccion) {
        if (empresaId == null) {
            throw new IllegalArgumentException("empresaId es obligatorio");
        }
        return (root, query, cb) -> {
            List<Predicate> predicados = new ArrayList<>();
            predicados.add(cb.equal(root.get("empresaId"), empresaId));
            comunes(root, cb, usuarioId, desde, hasta, categoria, tipo, seccion, predicados);
            return cb.and(predicados.toArray(new Predicate[0]));
        };
    }

    /**
     * Eventos de todos los talleres (solo superadministrador).
     *
     * @param empresaId  opcional; si se indica, solo esa empresa
     * @param sinEmpresa si es {@code true}, solo eventos sin empresa (superadministradores y fallos de
     *                   usuarios inexistentes); tiene prioridad sobre {@code empresaId}
     */
    public static Specification<AuditoriaEvento> filtrarGlobal(Long empresaId, boolean sinEmpresa, Long usuarioId,
                                                               Instant desde, Instant hasta,
                                                               CategoriaAuditoria categoria,
                                                               TipoEventoAuditoria tipo, SeccionAuditoria seccion) {
        return (root, query, cb) -> {
            List<Predicate> predicados = new ArrayList<>();
            if (sinEmpresa) {
                predicados.add(cb.isNull(root.get("empresaId")));
            } else if (empresaId != null) {
                predicados.add(cb.equal(root.get("empresaId"), empresaId));
            }
            comunes(root, cb, usuarioId, desde, hasta, categoria, tipo, seccion, predicados);
            return cb.and(predicados.toArray(new Predicate[0]));
        };
    }

    private static void comunes(Root<AuditoriaEvento> root, CriteriaBuilder cb, Long usuarioId, Instant desde,
                                Instant hasta, CategoriaAuditoria categoria, TipoEventoAuditoria tipo,
                                SeccionAuditoria seccion, List<Predicate> predicados) {
        if (usuarioId != null) {
            predicados.add(cb.equal(root.get("usuarioId"), usuarioId));
        }
        if (desde != null) {
            predicados.add(cb.greaterThanOrEqualTo(root.<Instant>get("fecha"), desde));
        }
        if (hasta != null) {
            predicados.add(cb.lessThan(root.<Instant>get("fecha"), hasta));
        }
        if (categoria != null) {
            predicados.add(cb.equal(root.get("categoria"), categoria));
        }
        if (tipo != null) {
            predicados.add(cb.equal(root.get("tipo"), tipo));
        }
        if (seccion != null) {
            predicados.add(cb.equal(root.get("seccion"), seccion));
        }
    }
}
