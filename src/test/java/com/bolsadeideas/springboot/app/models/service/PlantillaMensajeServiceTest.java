package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.PlantillaMensajeRepository;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.PlantillaMensaje;
import com.bolsadeideas.springboot.app.models.entity.TipoMensaje;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PlantillaMensajeServiceTest {

    private final PlantillaMensajeRepository plantillas = mock(PlantillaMensajeRepository.class);
    private final EmpresaRepository empresas = mock(EmpresaRepository.class);
    private final PlantillaMensajeService servicio = new PlantillaMensajeService(plantillas, empresas);

    @Test
    void renderizaLosCuatroMarcadores() {
        Map<String, String> valores = new HashMap<>();
        valores.put("cliente", "Ana López");
        valores.put("pedido", "42");
        valores.put("taller", "Joyería Sol SL");
        valores.put("telefonoTaller", "957000000");
        assertEquals("Hola Ana López, pedido 42 listo en Joyería Sol SL (957000000)",
                servicio.renderizar("Hola {cliente}, pedido {pedido} listo en {taller} ({telefonoTaller})", valores));
    }

    @Test
    void valorNuloQuedaVacioYMarcadorDesconocidoSeDejaTalCual() {
        Map<String, String> valores = new HashMap<>();
        valores.put("cliente", null);
        valores.put("pedido", "7");
        assertEquals("Hola , pedido 7 {otro} {taller}",
                servicio.renderizar("Hola {cliente}, pedido {pedido} {otro} {taller}", valores));
        assertEquals("", servicio.renderizar(null, valores));
    }

    @Test
    void valoresConCaracteresEspecialesNoRompenElReemplazo() {
        Map<String, String> valores = new HashMap<>();
        valores.put("taller", "Oro $1 \\ Plata");
        assertEquals("Taller: Oro $1 \\ Plata", servicio.renderizar("Taller: {taller}", valores));
    }

    @Test
    void obtenerSinFilaDevuelveValoresPorDefectoSinGuardar() {
        when(plantillas.findByEmpresaIdAndTipo(5L, TipoMensaje.SMS_PEDIDO_TERMINADO)).thenReturn(Optional.empty());
        PlantillaMensaje p = servicio.obtener(5L, TipoMensaje.SMS_PEDIDO_TERMINADO);
        assertTrue(p.isActiva());
        assertNull(p.getId());
        assertNull(p.getTexto());
        assertEquals(TipoMensaje.SMS_PEDIDO_TERMINADO.getTextoPorDefecto(), servicio.textoEfectivo(p));
        assertFalse(servicio.esPersonalizada(p));
        verify(plantillas, never()).save(any());
    }

    @Test
    void cambiarActivaCreaLaFilaYDespuesLaActualiza() {
        Empresa empresa = new Empresa(); empresa.setId(5L);
        when(empresas.findById(5L)).thenReturn(Optional.of(empresa));
        when(plantillas.save(any(PlantillaMensaje.class))).thenAnswer(inv -> inv.getArgument(0));
        when(plantillas.findByEmpresaIdAndTipo(5L, TipoMensaje.SMS_PEDIDO_TERMINADO)).thenReturn(Optional.empty());

        PlantillaMensaje creada = servicio.cambiarActiva(5L, TipoMensaje.SMS_PEDIDO_TERMINADO, false);
        assertFalse(creada.isActiva());
        assertEquals(5L, creada.getEmpresa().getId());
        assertEquals(TipoMensaje.SMS_PEDIDO_TERMINADO, creada.getTipo());

        when(plantillas.findByEmpresaIdAndTipo(5L, TipoMensaje.SMS_PEDIDO_TERMINADO)).thenReturn(Optional.of(creada));
        PlantillaMensaje actualizada = servicio.cambiarActiva(5L, TipoMensaje.SMS_PEDIDO_TERMINADO, true);
        assertSame(creada, actualizada);
        assertTrue(actualizada.isActiva());
        verify(plantillas, times(2)).save(any(PlantillaMensaje.class));
        verify(empresas, times(1)).findById(5L);
    }

    @Test
    void textoPersonalizadoSeUsaSiNoEstaEnBlanco() {
        PlantillaMensaje p = PlantillaMensaje.porDefecto(TipoMensaje.SMS_PEDIDO_TERMINADO);
        p.setTexto("   ");
        assertEquals(TipoMensaje.SMS_PEDIDO_TERMINADO.getTextoPorDefecto(), servicio.textoEfectivo(p));
        p.setTexto("Hola {cliente}");
        assertEquals("Hola {cliente}", servicio.textoEfectivo(p));
        assertTrue(servicio.esPersonalizada(p));
    }

    @Test
    void cambiarActivaUsaSoloLaEmpresaIndicada() {
        Empresa a = new Empresa(); a.setId(1L);
        when(empresas.findById(1L)).thenReturn(Optional.of(a));
        when(plantillas.findByEmpresaIdAndTipo(1L, TipoMensaje.SMS_PEDIDO_TERMINADO)).thenReturn(Optional.empty());
        when(plantillas.save(any(PlantillaMensaje.class))).thenAnswer(inv -> inv.getArgument(0));
        servicio.cambiarActiva(1L, TipoMensaje.SMS_PEDIDO_TERMINADO, false);
        ArgumentCaptor<PlantillaMensaje> captor = ArgumentCaptor.forClass(PlantillaMensaje.class);
        verify(plantillas).save(captor.capture());
        assertEquals(1L, captor.getValue().getEmpresa().getId());
        verify(plantillas, never()).findByEmpresaIdAndTipo(eq(2L), any());
    }
}
