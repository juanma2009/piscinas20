package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Presupuestos (P-117). Todas las consultas reciben {@code empresaId} y filtran por él
 * de forma explícita. Para el listado con filtros usar
 * {@code findAll(PresupuestoSpecs.filtrar(empresaId, ...), pageable)}.
 * No usar {@code findById}/{@code findAll()} heredados sin empresa.
 */
@Repository
public interface PresupuestoDao extends PagingAndSortingRepository<Presupuesto, Long>,
        JpaSpecificationExecutor<Presupuesto> {

    Optional<Presupuesto> findByIdAndEmpresaId(Long id, Long empresaId);

    /** Presupuesto con cliente, empresa, pedido y líneas cargados (detalle, edición y PDF). */
    @Query("select distinct p from Presupuesto p left join fetch p.cliente left join fetch p.empresa "
            + "left join fetch p.pedido left join fetch p.items where p.id = ?1 and p.empresa.id = ?2")
    Optional<Presupuesto> findDetalle(Long id, Long empresaId);

    /** Último correlativo usado por la empresa en el ejercicio; 0 si no hay ninguno. */
    @Query("select coalesce(max(p.numeroSerie), 0) from Presupuesto p where p.empresa.id = ?1 and p.ejercicio = ?2")
    Integer ultimoNumero(Long empresaId, Integer ejercicio);

    /** Presupuestos de un cliente dentro de la empresa (tabla de la ficha del cliente). */
    Page<Presupuesto> findByEmpresaIdAndClienteId(Long empresaId, Long clienteId, Pageable pageable);
}
