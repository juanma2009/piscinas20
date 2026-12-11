package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.CorreoEnvio;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * P-145 1b: registro de envíos de correo. Las consultas de empresa filtran por {@code empresaId} explícito
 * (sale de TenantContext, nunca de la petición), más recientes primero.
 */
@Repository
public interface CorreoEnvioRepository extends JpaRepository<CorreoEnvio, Long> {

    @Query(value = "select c from CorreoEnvio c where c.empresa.id = :empresaId order by c.fecha desc, c.id desc",
            countQuery = "select count(c) from CorreoEnvio c where c.empresa.id = :empresaId")
    Page<CorreoEnvio> findByEmpresaId(@Param("empresaId") Long empresaId, Pageable pageable);

    /** Últimos 50 envíos de la empresa (pantalla de solo lectura de Configuración). */
    List<CorreoEnvio> findTop50ByEmpresaIdOrderByFechaDescIdDesc(Long empresaId);

    /** Envíos de plataforma (sin empresa), solo para superadmin/soporte. */
    @Query(value = "select c from CorreoEnvio c where c.empresa is null order by c.fecha desc, c.id desc",
            countQuery = "select count(c) from CorreoEnvio c where c.empresa is null")
    Page<CorreoEnvio> findDePlataforma(Pageable pageable);
}
