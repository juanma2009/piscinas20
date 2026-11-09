package com.bolsadeideas.springboot.app.models.service.configuracion;

import com.bolsadeideas.springboot.app.models.dao.configuracion.SubgrupoDao;
import com.bolsadeideas.springboot.app.models.entity.configuracion.Subgrupo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

@Service
public class SubgrupoService implements SubGrupoRepository {



    @Autowired
    private SubgrupoDao repository;


    @Override
    public Optional<Subgrupo> findById(Long id) {
        // This method should return an Optional of Subgrupo entity by its ID
        // You can use the repository to fetch the entity from the database
        return repository.findByIdAndEmpresaId(id, com.bolsadeideas.springboot.app.util.TenantContext.requireTenant());
    }

    @Override
    public void deleteById(Long id) {
        // This method should delete the Subgrupo entity by its ID
        // You can use the repository to delete the entity
        findById(id).ifPresent(repository::delete);
        // No need to return anything as the method is void

    }

    @Override
    public Subgrupo save(Subgrupo subgrupo) {
        // This method should save the Subgrupo entity to the database
        // You can use the repository to save the entity
        if (subgrupo.getId() != null && findById(subgrupo.getId()).isEmpty()) throw new org.springframework.security.access.AccessDeniedException("Subgrupo ajeno");
        com.bolsadeideas.springboot.app.models.entity.Empresa empresa = new com.bolsadeideas.springboot.app.models.entity.Empresa();
        empresa.setId(com.bolsadeideas.springboot.app.util.TenantContext.requireTenant());
        subgrupo.setEmpresa(empresa);
        return repository.save(subgrupo);
    }

    @Override
    public List<Subgrupo> findAll() {
        // This method should return a list of all Subgrupo entities
        // You can use the repository to fetch all records from the database
        // and return them as a list
         List<Subgrupo> subgrupos = repository.findByEmpresaId(com.bolsadeideas.springboot.app.util.TenantContext.requireTenant());
         if (subgrupos != null && !subgrupos.isEmpty()) {
             return subgrupos;
         }
        return Collections.emptyList();
    }

    @Override
    public Optional<Subgrupo> actualizar(Long id, Subgrupo subgrupo) {
        return findById(id).map(existing -> {
            existing.setNombre(subgrupo.getNombre());
            existing.setDescription(subgrupo.getDescription());
            return repository.save(existing);
        });
    }


}

