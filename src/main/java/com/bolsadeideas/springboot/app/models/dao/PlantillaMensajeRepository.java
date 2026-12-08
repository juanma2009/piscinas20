package com.bolsadeideas.springboot.app.models.dao;

import com.bolsadeideas.springboot.app.models.entity.PlantillaMensaje;
import com.bolsadeideas.springboot.app.models.entity.TipoMensaje;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Plantillas de mensaje por empresa (P-126). Todas las consultas filtran por empresa:
 * el empresaId debe salir de TenantContext o de la empresa del propio pedido, nunca de la petición.
 */
@Repository
public interface PlantillaMensajeRepository extends JpaRepository<PlantillaMensaje, Long> {

    Optional<PlantillaMensaje> findByEmpresaIdAndTipo(Long empresaId, TipoMensaje tipo);

    List<PlantillaMensaje> findByEmpresaId(Long empresaId);
}
