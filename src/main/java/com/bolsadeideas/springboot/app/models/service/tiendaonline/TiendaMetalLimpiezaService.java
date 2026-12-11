package com.bolsadeideas.springboot.app.models.service.tiendaonline;

import com.bolsadeideas.springboot.app.models.dao.tiendaonline.TiendaJoyaMetalRepository;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoya;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoyaMetal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Limpieza al borrar un metal de Configuracion: lo quita de las joyas y pasa a Borrador las publicadas
 * que se quedan sin metales. Depende solo de repositorios (sin ciclos con TiendaJoyaService).
 * El llamador (MetalService) ya ha comprobado que el metal es de la empresa.
 */
@Service
public class TiendaMetalLimpiezaService {

    private final TiendaJoyaMetalRepository metalRepository;

    @PersistenceContext
    private EntityManager em;

    public TiendaMetalLimpiezaService(TiendaJoyaMetalRepository metalRepository) {
        this.metalRepository = metalRepository;
    }

    @Transactional
    public void quitarMetal(Long metalId) {
        Set<TiendaJoya> afectadas = new LinkedHashSet<>();
        for (TiendaJoyaMetal m : metalRepository.findByMetalId(metalId)) {
            afectadas.add(m.getJoya());
        }
        if (afectadas.isEmpty()) {
            return;
        }
        metalRepository.deleteByMetalId(metalId);
        for (TiendaJoya joya : afectadas) {
            em.refresh(joya);
            if (joya.isPublicada() && joya.getMetales().isEmpty()) {
                joya.setPublicada(false);
            }
        }
    }
}
