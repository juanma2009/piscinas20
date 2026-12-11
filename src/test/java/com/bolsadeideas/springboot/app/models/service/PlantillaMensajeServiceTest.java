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

    // ---- Fase 2: texto editable ----

    private static final TipoMensaje SMS = TipoMensaje.SMS_PEDIDO_TERMINADO;

    private void sinFila(Long empresaId) {
        Empresa e = new Empresa(); e.setId(empresaId);
        when(empresas.findById(empresaId)).thenReturn(Optional.of(e));
        when(plantillas.findByEmpresaIdAndTipo(empresaId, SMS)).thenReturn(Optional.empty());
        when(plantillas.save(any(PlantillaMensaje.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private PlantillaMensaje conFila(Long empresaId, boolean activa, String texto) {
        Empresa e = new Empresa(); e.setId(empresaId);
        PlantillaMensaje p = new PlantillaMensaje(e, SMS, activa);
        p.setTexto(texto);
        when(plantillas.findByEmpresaIdAndTipo(empresaId, SMS)).thenReturn(Optional.of(p));
        when(plantillas.save(any(PlantillaMensaje.class))).thenAnswer(inv -> inv.getArgument(0));
        return p;
    }

    @Test
    void cambiarTextoCreaLaFilaConActivaPorDefecto() {
        sinFila(5L);
        PlantillaMensaje p = servicio.cambiarTexto(5L, SMS, "  Hola {cliente}  ");
        assertEquals("Hola {cliente}", p.getTexto());
        assertEquals(SMS.isActivoPorDefecto(), p.isActiva());
        assertEquals(5L, p.getEmpresa().getId());
        assertTrue(servicio.esPersonalizada(p));
        verify(plantillas).save(p);
    }

    @Test
    void cambiarTextoActualizaSinTocarActiva() {
        PlantillaMensaje fila = conFila(5L, false, null);
        PlantillaMensaje p = servicio.cambiarTexto(5L, SMS, "Nuevo {pedido}");
        assertSame(fila, p);
        assertFalse(p.isActiva());
        assertEquals("Nuevo {pedido}", p.getTexto());
        verify(empresas, never()).findById(any());
    }

    @Test
    void textoVacioEspaciosNuloOLargoSeRechazanSinGuardar() {
        conFila(5L, true, "Anterior");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> servicio.cambiarTexto(5L, SMS, ""));
        assertEquals("El texto del SMS no puede estar vacío", e.getMessage());
        assertThrows(IllegalArgumentException.class, () -> servicio.cambiarTexto(5L, SMS, "   "));
        assertThrows(IllegalArgumentException.class, () -> servicio.cambiarTexto(5L, SMS, null));
        IllegalArgumentException largo = assertThrows(IllegalArgumentException.class,
                () -> servicio.cambiarTexto(5L, SMS, repetir('a', 1001)));
        assertEquals("El texto del SMS no puede superar los 1000 caracteres", largo.getMessage());
        verify(plantillas, never()).save(any());
    }

    @Test
    void textoDeMilCaracteresSeAcepta() {
        conFila(5L, true, null);
        PlantillaMensaje p = servicio.cambiarTexto(5L, SMS, repetir('b', 1000));
        assertEquals(1000, p.getTexto().length());
    }

    @Test
    void textoIgualAlDePorDefectoGuardaNull() {
        PlantillaMensaje fila = conFila(5L, true, "Personalizado");
        servicio.cambiarTexto(5L, SMS, "  " + SMS.getTextoPorDefecto() + "\n");
        assertNull(fila.getTexto());
        assertFalse(servicio.esPersonalizada(fila));
        verify(plantillas).save(fila);
    }

    @Test
    void guardarAplicaActivaYTextoEnUnaSolaEscritura() {
        PlantillaMensaje fila = conFila(5L, true, null);
        servicio.guardar(5L, SMS, false, "x");
        assertFalse(fila.isActiva());
        assertEquals("x", fila.getTexto());
        verify(plantillas, times(1)).save(fila);
    }

    @Test
    void guardarSinActivaNiTextoSeRechaza() {
        assertThrows(IllegalArgumentException.class, () -> servicio.guardar(5L, SMS, null, null));
        verify(plantillas, never()).save(any());
    }

    @Test
    void restaurarTextoDejaNullYConservaActiva() {
        PlantillaMensaje fila = conFila(5L, false, "Personalizado");
        PlantillaMensaje p = servicio.restaurarTexto(5L, SMS);
        assertNull(p.getTexto());
        assertFalse(p.isActiva());
        assertEquals(SMS.getTextoPorDefecto(), servicio.textoEfectivo(p));
        verify(plantillas).save(fila);
    }

    @Test
    void restaurarTextoSinFilaNoCreaNinguna() {
        sinFila(5L);
        PlantillaMensaje p = servicio.restaurarTexto(5L, SMS);
        assertNull(p.getId());
        assertNull(p.getTexto());
        assertTrue(p.isActiva());
        verify(plantillas, never()).save(any());
    }

    @Test
    void renderizaMarcadoresJuntosRepetidosYDesconocidos() {
        Map<String, String> valores = new HashMap<>();
        valores.put("cliente", "Ana");
        valores.put("pedido", "42");
        valores.put("taller", "Sol");
        valores.put("telefonoTaller", "957");
        assertEquals("Ana42Sol957 Ana {nombre} 42",
                servicio.renderizar("{cliente}{pedido}{taller}{telefonoTaller} {cliente} {nombre} {pedido}", valores));
    }

    @Test
    void valoresTallerUsaNombreFiscalONombre() {
        Empresa e = new Empresa();
        e.setNombre("Taller Sol");
        assertEquals("Taller Sol", PlantillaMensajeService.valoresTaller(e).get("taller"));
        assertEquals("", PlantillaMensajeService.valoresTaller(e).get("telefonoTaller"));
        e.setNombreFiscal("  ");
        assertEquals("Taller Sol", PlantillaMensajeService.valoresTaller(e).get("taller"));
        e.setNombreFiscal("Joyería Sol SL");
        e.setTelefono("957000000");
        assertEquals("Joyería Sol SL", PlantillaMensajeService.valoresTaller(e).get("taller"));
        assertEquals("957000000", PlantillaMensajeService.valoresTaller(e).get("telefonoTaller"));
        assertEquals("", PlantillaMensajeService.valoresTaller(null).get("taller"));
        assertEquals(java.util.Arrays.asList("cliente", "pedido", "taller", "telefonoTaller"),
                PlantillaMensajeService.MARCADORES);
    }

    private static String repetir(char c, int n) {
        char[] a = new char[n];
        java.util.Arrays.fill(a, c);
        return new String(a);
    }
}
