package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.Empresa;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import javax.persistence.LockModeType;

import java.util.Optional;
import java.time.LocalDate;

public interface EmpresaRepository extends CrudRepository<Empresa, Long> {
    Optional<Empresa> findByNombre(String nombre);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Empresa e where e.id = ?1")
    Optional<Empresa> bloquearParaNumeracion(Long id);

    @Query("select case when count(e) > 0 then true else false end from Empresa e " +
            "where e.id = ?1 and e.activo = true " +
            "and (e.inicioContrato is null or e.inicioContrato <= ?2) " +
            "and (e.vencimientoContrato is null or e.vencimientoContrato >= ?2) " +
            "and (e.pagoCubiertoHasta is null or e.pagoCubiertoHasta >= ?2)")
    boolean permiteAcceso(Long id, LocalDate hoy);
}
