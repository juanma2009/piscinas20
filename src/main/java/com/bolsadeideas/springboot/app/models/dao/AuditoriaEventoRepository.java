package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.AuditoriaEvento;
import com.bolsadeideas.springboot.app.models.entity.EntidadAuditoria;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Log de auditoría (P-120, spec D1): solo inserción y consultas.
 * <p>
 * Extiende {@link Repository} (no {@code CrudRepository}/{@code JpaRepository}) a propósito: no existen
 * métodos {@code delete*} ni {@code update*}. La purga de F3 es la única vía de borrado (SQL nativo con
 * {@code JdbcTemplate}) y el trigger de V1019 lo limita a filas de 90 días o más.
 * <p>
 * Consultas paginadas con filtros: {@code findAll(AuditoriaSpecs.filtrarEmpresa(...), pageable)} para un
 * taller (empresa obligatoria) y {@code findAll(AuditoriaSpecs.filtrarGlobal(...), pageable)} para el
 * superadministrador, con {@link AuditoriaSpecs#ORDEN} en el {@code Pageable}.
 * No añadir aquí métodos de borrado ni de modificación: {@code AuditoriaEventoJpaTest} lo comprueba.
 */
public interface AuditoriaEventoRepository extends Repository<AuditoriaEvento, Long>, JpaSpecificationExecutor<AuditoriaEvento> {

    /** Inserta un evento. Llamarlo con un evento ya guardado no lo modifica ({@code @Immutable}). */
    AuditoriaEvento save(AuditoriaEvento evento);

    /** Un evento de la empresa indicada (vacío si es de otra empresa o no existe). */
    Optional<AuditoriaEvento> findByIdAndEmpresaId(Long id, Long empresaId);

    /**
     * Historial de un registro dentro de una empresa (para #119), más recientes primero.
     * {@code empresaId} es obligatorio: con {@code null} no devuelve nada.
     */
    @Query("select e from AuditoriaEvento e where e.empresaId = :empresaId and e.entidad = :entidad "
            + "and e.entidadId = :entidadId order by e.fecha desc, e.id desc")
    List<AuditoriaEvento> historial(@Param("empresaId") Long empresaId,
                                    @Param("entidad") EntidadAuditoria entidad,
                                    @Param("entidadId") String entidadId);
}
