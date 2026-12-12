package com.bolsadeideas.springboot.app.models.dao.tiendaonline;

import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoyaMetal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/** Metales admitidos por joya. {@code metal_id} sale de un metal ya comprobado de la empresa. */
@Repository
public interface TiendaJoyaMetalRepository extends JpaRepository<TiendaJoyaMetal, Long> {

    List<TiendaJoyaMetal> findByMetalId(Long metalId);

    @Modifying
    @Query("delete from TiendaJoyaMetal m where m.metal.id = :metalId")
    int deleteByMetalId(@Param("metalId") Long metalId);
}
