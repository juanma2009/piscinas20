package com.bolsadeideas.springboot.app.models.dao.configuracion;

import com.bolsadeideas.springboot.app.models.entity.configuracion.Metal;
import com.bolsadeideas.springboot.app.models.entity.configuracion.Subgrupo;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SubgrupoDao extends PagingAndSortingRepository<Subgrupo, Long> {
    java.util.List<Subgrupo> findByEmpresaId(Long empresaId);
    java.util.Optional<Subgrupo> findByIdAndEmpresaId(Long id, Long empresaId);


}
