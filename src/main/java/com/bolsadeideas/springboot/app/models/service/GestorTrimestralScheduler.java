package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.time.LocalDate;

@Component
public class GestorTrimestralScheduler {
    private static final Logger log=LoggerFactory.getLogger(GestorTrimestralScheduler.class);
    private final EmpresaRepository empresas; private final GestorService gestor;
    public GestorTrimestralScheduler(EmpresaRepository empresas, GestorService gestor){this.empresas=empresas;this.gestor=gestor;}
    @Scheduled(cron = "0 15 7 * * *")
    public void revisarCierres(){ for(Empresa e:empresas.findAll()) if(e.isActivo()) try { gestor.enviarTrimestre(e.getId(), LocalDate.now()); } catch(Exception ex){ log.warn("No se envió documentación automática de empresa {}: {}",e.getId(),ex.getMessage()); } }
}
