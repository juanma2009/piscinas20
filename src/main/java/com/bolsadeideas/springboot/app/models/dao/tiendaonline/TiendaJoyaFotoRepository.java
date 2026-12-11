package com.bolsadeideas.springboot.app.models.dao.tiendaonline;

import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoyaFoto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Fotos de joyas. Siempre se llega desde una joya ya comprobada de la empresa (o con {@code empresaId} explicito). */
@Repository
public interface TiendaJoyaFotoRepository extends JpaRepository<TiendaJoyaFoto, Long> {

    long countByJoyaId(Long joyaId);

    Optional<TiendaJoyaFoto> findByIdAndJoyaId(Long id, Long joyaId);

    Optional<TiendaJoyaFoto> findByIdAndJoyaIdAndEmpresaId(Long id, Long joyaId, Long empresaId);

    List<TiendaJoyaFoto> findByJoyaIdAndEmpresaIdOrderByOrdenAsc(Long joyaId, Long empresaId);
}
