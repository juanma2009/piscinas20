package com.bolsadeideas.springboot.app.models.dao.tiendaonline;

import com.bolsadeideas.springboot.app.models.entity.tiendaonline.CategoriaJoya;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoya;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Joyas de la Tienda online. Todas las consultas filtran por {@code empresaId}; no usar findById/findAll heredados. */
@Repository
public interface TiendaJoyaRepository extends JpaRepository<TiendaJoya, Long> {

    Optional<TiendaJoya> findByIdAndEmpresaId(Long id, Long empresaId);

    boolean existsByEmpresaIdAndReferenciaIgnoreCase(Long empresaId, String referencia);

    boolean existsByEmpresaIdAndReferenciaIgnoreCaseAndIdNot(Long empresaId, String referencia, Long id);

    /** Filtros opcionales (null = sin filtrar); {@code q} en minusculas, busca en nombre y referencia. */
    @Query(value = "select j from TiendaJoya j where j.empresa.id = :empresaId"
            + " and (:categoria is null or j.categoria = :categoria)"
            + " and (:publicada is null or j.publicada = :publicada)"
            + " and (:q is null or lower(j.nombre) like concat('%', :q, '%')"
            + "      or lower(j.referencia) like concat('%', :q, '%'))",
            countQuery = "select count(j) from TiendaJoya j where j.empresa.id = :empresaId"
            + " and (:categoria is null or j.categoria = :categoria)"
            + " and (:publicada is null or j.publicada = :publicada)"
            + " and (:q is null or lower(j.nombre) like concat('%', :q, '%')"
            + "      or lower(j.referencia) like concat('%', :q, '%'))")
    Page<TiendaJoya> buscar(@Param("empresaId") Long empresaId,
                            @Param("categoria") CategoriaJoya categoria,
                            @Param("publicada") Boolean publicada,
                            @Param("q") String q,
                            Pageable pageable);

    /** Referencias de la empresa que empiezan por el prefijo (p. ej. "AN-") para calcular la siguiente. */
    @Query("select j.referencia from TiendaJoya j where j.empresa.id = :empresaId"
            + " and upper(j.referencia) like concat(upper(:prefijo), '%')")
    List<String> findReferenciasByEmpresaIdAndPrefijo(@Param("empresaId") Long empresaId,
                                                      @Param("prefijo") String prefijo);
}
