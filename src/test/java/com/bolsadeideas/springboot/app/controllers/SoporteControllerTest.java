package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.IncidenciaAppRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.IncidenciaApp;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SoporteControllerTest {
    @AfterEach void limpiar() { TenantContext.clear(); }

    @Test void incidenciaQuedaAsociadaALaEmpresaAutenticada() {
        TenantContext.setCurrentTenant(7L);
        EmpresaRepository empresas = mock(EmpresaRepository.class);
        IncidenciaAppRepository incidencias = mock(IncidenciaAppRepository.class);
        Empresa empresa = new Empresa(); empresa.setId(7L);
        when(empresas.findById(7L)).thenReturn(Optional.of(empresa));
        SoporteController controller = new SoporteController(incidencias, empresas);
        assertEquals("redirect:/soporte", controller.crear("Problema de acceso", "No carga el panel", "ALTA", new RedirectAttributesModelMap()));
        ArgumentCaptor<IncidenciaApp> captor = ArgumentCaptor.forClass(IncidenciaApp.class);
        verify(incidencias).save(captor.capture());
        assertEquals(7L, captor.getValue().getEmpresa().getId());
        assertEquals("ALTA", captor.getValue().getPrioridad());
    }
}
