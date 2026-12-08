package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.PlantillaMensajeRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.PlantillaMensaje;
import com.bolsadeideas.springboot.app.models.entity.TipoMensaje;
import com.bolsadeideas.springboot.app.models.service.PlantillaMensajeService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Unitario: la empresa sale de TenantContext y nunca de la petición. */
class MensajesConfiguracionRestControllerTest {

    private PlantillaMensajeRepository plantillas;
    private EmpresaRepository empresas;
    private MensajesConfiguracionRestController controller;

    @BeforeEach
    void preparar() {
        plantillas = mock(PlantillaMensajeRepository.class);
        empresas = mock(EmpresaRepository.class);
        when(plantillas.findByEmpresaIdAndTipo(any(), any())).thenReturn(Optional.empty());
        when(plantillas.save(any(PlantillaMensaje.class))).thenAnswer(inv -> inv.getArgument(0));
        controller = new MensajesConfiguracionRestController(new PlantillaMensajeService(plantillas, empresas));
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    private static Empresa empresa(Long id) {
        Empresa e = new Empresa();
        e.setId(id);
        return e;
    }

    @Test
    void getSinFilaDevuelveActivadaConTextoPorDefecto() {
        TenantContext.setCurrentTenant(7L);
        ResponseEntity<Map<String, Object>> r = controller.obtener("SMS_PEDIDO_TERMINADO");
        assertEquals(HttpStatus.OK, r.getStatusCode());
        Map<String, Object> json = r.getBody();
        assertEquals("SMS_PEDIDO_TERMINADO", json.get("tipo"));
        assertEquals(true, json.get("activa"));
        assertEquals(TipoMensaje.SMS_PEDIDO_TERMINADO.getTextoPorDefecto(), json.get("texto"));
        assertEquals(TipoMensaje.SMS_PEDIDO_TERMINADO.getTextoPorDefecto(), json.get("textoPorDefecto"));
        assertEquals(false, json.get("personalizado"));
        verify(plantillas).findByEmpresaIdAndTipo(7L, TipoMensaje.SMS_PEDIDO_TERMINADO);
    }

    @Test
    void putCambiaSoloLaPlantillaDeLaEmpresaDelContexto() {
        TenantContext.setCurrentTenant(7L);
        when(empresas.findById(7L)).thenReturn(Optional.of(empresa(7L)));
        ResponseEntity<Map<String, Object>> r =
                controller.guardar("SMS_PEDIDO_TERMINADO", Collections.singletonMap("activa", false));
        assertEquals(HttpStatus.OK, r.getStatusCode());
        assertEquals(false, r.getBody().get("activa"));

        ArgumentCaptor<PlantillaMensaje> captor = ArgumentCaptor.forClass(PlantillaMensaje.class);
        verify(plantillas).save(captor.capture());
        assertEquals(7L, captor.getValue().getEmpresa().getId());
        assertFalse(captor.getValue().isActiva());
        verify(plantillas, never()).findByEmpresaIdAndTipo(eq(8L), any());
        verify(empresas, never()).findById(8L);
    }

    @Test
    void putIgnoraUnEmpresaIdEnElCuerpo() {
        TenantContext.setCurrentTenant(7L);
        when(empresas.findById(7L)).thenReturn(Optional.of(empresa(7L)));
        Map<String, Object> cuerpo = new java.util.HashMap<>();
        cuerpo.put("activa", false);
        cuerpo.put("empresaId", 8L);
        controller.guardar("SMS_PEDIDO_TERMINADO", cuerpo);
        ArgumentCaptor<PlantillaMensaje> captor = ArgumentCaptor.forClass(PlantillaMensaje.class);
        verify(plantillas).save(captor.capture());
        assertEquals(7L, captor.getValue().getEmpresa().getId());
    }

    @Test
    void tipoDesconocidoDevuelve400() {
        TenantContext.setCurrentTenant(7L);
        assertEquals(HttpStatus.BAD_REQUEST, controller.obtener("NO_EXISTE").getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                controller.guardar("NO_EXISTE", Collections.singletonMap("activa", true)).getStatusCode());
        verifyNoInteractions(plantillas);
    }

    @Test
    void putSinActivaDevuelve400() {
        TenantContext.setCurrentTenant(7L);
        assertEquals(HttpStatus.BAD_REQUEST, controller.guardar("SMS_PEDIDO_TERMINADO", null).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST,
                controller.guardar("SMS_PEDIDO_TERMINADO", Collections.singletonMap("activa", "si")).getStatusCode());
        verify(plantillas, never()).save(any());
    }

    @Test
    void sinEmpresaEnElContextoSeDeniega() {
        assertThrows(AccessDeniedException.class, () -> controller.obtener("SMS_PEDIDO_TERMINADO"));
        assertThrows(AccessDeniedException.class,
                () -> controller.guardar("SMS_PEDIDO_TERMINADO", Collections.singletonMap("activa", true)));
        verifyNoInteractions(plantillas);
    }
}
