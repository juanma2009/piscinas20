package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.apisms.AppSms;
import com.bolsadeideas.springboot.app.models.dao.EmpresaRepository;
import com.bolsadeideas.springboot.app.models.dao.PlantillaMensajeRepository;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.entity.PlantillaMensaje;
import com.bolsadeideas.springboot.app.models.entity.TipoMensaje;
import com.bolsadeideas.springboot.app.models.service.AvisoPedidoTerminadoService.ResultadoSms;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Infobip simulado: AppSms es un mock, nunca se llama al servicio real. */
class AvisoPedidoTerminadoServiceTest {

    private static final Long EMPRESA = 7L;
    private static final String PENDIENTE = "Pendiente";
    private static final String TEXTO_HOY =
            "Su pedido: 42 ha sido finalizado. Gracias por su confianza, puede pasar a recoger cuando pueda!";

    private AppSms appSms;
    private PlantillaMensajeRepository plantillas;
    private EmpresaRepository empresas;
    private AvisoPedidoTerminadoService servicio;

    @BeforeEach
    void preparar() {
        appSms = mock(AppSms.class);
        plantillas = mock(PlantillaMensajeRepository.class);
        empresas = mock(EmpresaRepository.class);
        Empresa empresa = empresa(EMPRESA);
        empresa.setNombre("Taller Sol");
        empresa.setTelefono("957000000");
        when(empresas.findById(EMPRESA)).thenReturn(Optional.of(empresa));
        when(plantillas.findByEmpresaIdAndTipo(anyLong(), any())).thenReturn(Optional.empty());
        servicio = new AvisoPedidoTerminadoService(appSms, new PlantillaMensajeService(plantillas, empresas), empresas);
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

    private static Pedido pedidoFin(String telefono) {
        Cliente c = new Cliente();
        c.setNombre("Ana");
        c.setApellido("López");
        c.setTelefono(telefono);
        Pedido p = new Pedido();
        p.setNpedido(42L); // sin numeroEmpresa: {pedido} usa npedido (pedidos antiguos)
        p.setEstado("Fin");
        p.setCliente(c);
        p.setEmpresa(empresa(EMPRESA));
        return p;
    }

    private void configurar(boolean activa, String texto) {
        PlantillaMensaje p = new PlantillaMensaje(empresa(EMPRESA), TipoMensaje.SMS_PEDIDO_TERMINADO, activa);
        p.setTexto(texto);
        when(plantillas.findByEmpresaIdAndTipo(EMPRESA, TipoMensaje.SMS_PEDIDO_TERMINADO)).thenReturn(Optional.of(p));
    }

    @Test
    void desactivadaNoLlamaAInfobipNiMarcaEnviado() {
        configurar(false, null);
        Pedido p = pedidoFin("600111222");
        assertEquals(ResultadoSms.DESACTIVADO, servicio.notificarSiProcede(p, PENDIENTE));
        verify(appSms, never()).sendMessage(anyString(), anyString());
        assertFalse(p.getEnviadoSms());
        assertEquals("DESACTIVADO", p.getEstadoEnvioSms());
        assertNull(p.getFechaEnvioSms());
        assertNull(ResultadoSms.DESACTIVADO.getAviso());
        assertEquals("Desactivado", p.getEstadoSmsTexto());
    }

    @Test
    void sinFilaSeEnviaConElTextoDeHoy() {
        when(appSms.sendMessage(anyString(), anyString())).thenReturn(ResponseEntity.ok("{}"));
        Pedido p = pedidoFin("600111222");
        assertEquals(ResultadoSms.ENVIADO, servicio.notificarSiProcede(p, PENDIENTE));
        verify(appSms).sendMessage("600111222", TEXTO_HOY);
    }

    @Test
    void activadaY200QuedaEnviadoYNoDuplica() {
        configurar(true, null);
        when(appSms.sendMessage(anyString(), anyString())).thenReturn(ResponseEntity.ok("{}"));
        Pedido p = pedidoFin("600111222");

        assertEquals(ResultadoSms.ENVIADO, servicio.notificarSiProcede(p, PENDIENTE));
        assertTrue(p.getEnviadoSms());
        assertEquals("ENVIADO", p.getEstadoEnvioSms());
        assertNotNull(p.getFechaEnvioSms());
        assertNull(ResultadoSms.ENVIADO.getAviso());
        assertEquals("Enviado", p.getEstadoSmsTexto());

        // Segundo guardado en "Fin": no se vuelve a enviar
        assertEquals(ResultadoSms.NO_APLICA, servicio.notificarSiProcede(p, "Fin"));
        // Fin -> Pendiente -> Fin con enviadoSms=true: tampoco (criterio 26)
        assertEquals(ResultadoSms.NO_APLICA, servicio.notificarSiProcede(p, PENDIENTE));
        verify(appSms, times(1)).sendMessage(anyString(), anyString());
        assertEquals("ENVIADO", p.getEstadoEnvioSms());
    }

    @Test
    void activadaY500QuedaErrorConAviso() {
        configurar(true, null);
        when(appSms.sendMessage(anyString(), anyString()))
                .thenReturn(ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Error en el envío"));
        Pedido p = pedidoFin("600111222");
        ResultadoSms r = servicio.notificarSiProcede(p, PENDIENTE);
        assertEquals(ResultadoSms.ERROR, r);
        assertEquals("ERROR: 500", p.getEstadoEnvioSms());
        assertFalse(p.getEnviadoSms());
        assertNull(p.getFechaEnvioSms());
        assertEquals("El pedido se ha guardado, pero el SMS no se pudo enviar.", r.getAviso());
        assertEquals("Error", p.getEstadoSmsTexto());
    }

    @Test
    void excepcionAlEnviarQuedaComoError() {
        when(appSms.sendMessage(anyString(), anyString())).thenThrow(new IllegalStateException("caída"));
        Pedido p = pedidoFin("600111222");
        assertEquals(ResultadoSms.ERROR, servicio.notificarSiProcede(p, PENDIENTE));
        assertTrue(p.getEstadoEnvioSms().startsWith("ERROR"));
        assertFalse(p.getEnviadoSms());
    }

    @Test
    void telefonoNuloNoLlamaYDejaSinTelefono() {
        Pedido p = pedidoFin(null);
        ResultadoSms r = servicio.notificarSiProcede(p, PENDIENTE);
        assertEquals(ResultadoSms.SIN_TELEFONO, r);
        assertEquals("SIN_TELEFONO", p.getEstadoEnvioSms());
        assertFalse(p.getEnviadoSms());
        assertEquals("El pedido se ha guardado, pero no se ha enviado el SMS: el cliente no tiene teléfono.", r.getAviso());
        verify(appSms, never()).sendMessage(anyString(), anyString());
        assertEquals("Sin teléfono", p.getEstadoSmsTexto());
    }

    @Test
    void telefonoEnBlancoNoLlamaYDejaSinTelefono() {
        Pedido p = pedidoFin("  ");
        assertEquals(ResultadoSms.SIN_TELEFONO, servicio.notificarSiProcede(p, PENDIENTE));
        assertEquals("SIN_TELEFONO", p.getEstadoEnvioSms());
        verify(appSms, never()).sendMessage(anyString(), anyString());
    }

    @Test
    void pedidoQueNoEstaEnFinNoHaceNada() {
        Pedido p = pedidoFin("600111222");
        p.setEstado("Pendiente");
        assertEquals(ResultadoSms.NO_APLICA, servicio.notificarSiProcede(p, PENDIENTE));
        verifyNoInteractions(appSms);
        assertNull(p.getEstadoEnvioSms());
    }

    @Test
    void enviadoSmsNuloEnFilasAntiguasNoProvocaError() {
        when(appSms.sendMessage(anyString(), anyString())).thenReturn(ResponseEntity.ok("{}"));
        Pedido p = pedidoFin("600111222");
        p.setEnviadoSms(null);
        assertEquals(ResultadoSms.ENVIADO, servicio.notificarSiProcede(p, PENDIENTE));
    }

    @Test
    void usaLaConfiguracionDeLaEmpresaDelPedido() {
        // La empresa 8 lo tiene desactivado; el pedido es de la 7 (sin fila -> activado)
        PlantillaMensaje deOtra = new PlantillaMensaje(empresa(8L), TipoMensaje.SMS_PEDIDO_TERMINADO, false);
        when(plantillas.findByEmpresaIdAndTipo(8L, TipoMensaje.SMS_PEDIDO_TERMINADO)).thenReturn(Optional.of(deOtra));
        when(appSms.sendMessage(anyString(), anyString())).thenReturn(ResponseEntity.ok("{}"));
        TenantContext.setCurrentTenant(EMPRESA);
        Pedido p = pedidoFin("600111222");
        assertEquals(ResultadoSms.ENVIADO, servicio.notificarSiProcede(p, PENDIENTE));
        verify(plantillas).findByEmpresaIdAndTipo(EMPRESA, TipoMensaje.SMS_PEDIDO_TERMINADO);
        verify(plantillas, never()).findByEmpresaIdAndTipo(eq(8L), any());
    }

    @Test
    void tenantDistintoDelDelPedidoNoEnvia() {
        TenantContext.setCurrentTenant(99L);
        Pedido p = pedidoFin("600111222");
        assertEquals(ResultadoSms.NO_APLICA, servicio.notificarSiProcede(p, PENDIENTE));
        verifyNoInteractions(appSms);
        verify(plantillas, never()).findByEmpresaIdAndTipo(anyLong(), any());
        assertNull(p.getEstadoEnvioSms());
    }

    @Test
    void textoPersonalizadoSustituyeMarcadores() {
        configurar(true, "Hola {cliente}, su pedido {pedido} está listo en {taller} ({telefonoTaller})");
        when(appSms.sendMessage(anyString(), anyString())).thenReturn(ResponseEntity.ok("{}"));
        servicio.notificarSiProcede(pedidoFin("600111222"), PENDIENTE);
        verify(appSms).sendMessage("600111222", "Hola Ana López, su pedido 42 está listo en Taller Sol (957000000)");
    }

    @Test
    void estadosAntiguosSeInterpretan() {
        Pedido p = new Pedido();
        assertEquals("No enviado", p.getEstadoSmsTexto());
        p.setEstadoEnvioSms("Error en el envío: 401 UNAUTHORIZED");
        assertEquals("ERROR", p.getEstadoSmsClave());
        p.setEstadoEnvioSms("Mensaje: 200 OK");
        p.setEnviadoSms(true);
        assertEquals("Enviado", p.getEstadoSmsTexto());
        p.setEnviadoSms(false);
        p.setEstadoEnvioSms("DESACTIVADO_CLIENTE");
        assertEquals("DESACTIVADO_CLIENTE", p.getEstadoSmsClave());
        assertEquals("Desactivado por el cliente", p.getEstadoSmsTexto());
        p.setEstadoEnvioSms("DESACTIVADO");
        assertEquals("DESACTIVADO", p.getEstadoSmsClave());
    }

    // ---- Fase 2 ----

    @Test
    void pendienteAFinEnvia() {
        when(appSms.sendMessage(anyString(), anyString())).thenReturn(ResponseEntity.ok("{}"));
        Pedido p = pedidoFin("600111222");
        assertEquals(ResultadoSms.ENVIADO, servicio.notificarSiProcede(p, "Pendiente"));
        verify(appSms).sendMessage(anyString(), anyString());
    }

    @Test
    void estadoAnteriorNuloAFinEnvia() {
        when(appSms.sendMessage(anyString(), anyString())).thenReturn(ResponseEntity.ok("{}"));
        Pedido p = pedidoFin("600111222");
        assertEquals(ResultadoSms.ENVIADO, servicio.notificarSiProcede(p, null));
        verify(appSms).sendMessage(anyString(), anyString());
    }

    @Test
    void finAFinNoEnviaNiTocaLosCamposDelSms() {
        java.util.Date fecha = new java.util.Date(1000L);
        for (String estadoSms : new String[]{"ERROR: 500", "DESACTIVADO", "SIN_TELEFONO", "DESACTIVADO_CLIENTE", null}) {
            Pedido p = pedidoFin("600111222");
            p.setEnviadoSms(false);
            p.setEstadoEnvioSms(estadoSms);
            p.setFechaEnvioSms(fecha);
            ResultadoSms r = servicio.notificarSiProcede(p, "Fin");
            assertEquals(ResultadoSms.NO_APLICA, r, estadoSms);
            assertNull(r.getAviso());
            assertFalse(p.getEnviadoSms());
            assertEquals(estadoSms, p.getEstadoEnvioSms());
            assertSame(fecha, p.getFechaEnvioSms());
        }
        verifyNoInteractions(appSms);
    }

    @Test
    void finEnMinusculasCuentaComoFin() {
        Pedido p = pedidoFin("600111222");
        assertEquals(ResultadoSms.NO_APLICA, servicio.notificarSiProcede(p, "fin"));
        assertEquals(ResultadoSms.NO_APLICA, servicio.notificarSiProcede(p, " FIN "));
        p.setEstado("fin");
        when(appSms.sendMessage(anyString(), anyString())).thenReturn(ResponseEntity.ok("{}"));
        assertEquals(ResultadoSms.ENVIADO, servicio.notificarSiProcede(p, "Pendiente"));
    }

    @Test
    void yaEnviadoYVuelveAEntrarEnFinNoEnvia() {
        Pedido p = pedidoFin("600111222");
        p.setEnviadoSms(true);
        p.setEstadoEnvioSms("ENVIADO");
        assertEquals(ResultadoSms.NO_APLICA, servicio.notificarSiProcede(p, "Pendiente"));
        verifyNoInteractions(appSms);
    }

    @Test
    void noEnviadoYVuelveAEntrarEnFinReintenta() {
        when(appSms.sendMessage(anyString(), anyString())).thenReturn(ResponseEntity.ok("{}"));
        Pedido p = pedidoFin("600111222");
        p.setEstadoEnvioSms("ERROR: 500");
        assertEquals(ResultadoSms.ENVIADO, servicio.notificarSiProcede(p, "Pendiente"));
        assertEquals("ENVIADO", p.getEstadoEnvioSms());
    }

    @Test
    void clienteQueNoQuiereSmsNoRecibeNiGeneraAviso() {
        configurar(true, null);
        Pedido p = pedidoFin("600111222");
        p.getCliente().setNoRecibirSms(true);
        ResultadoSms r = servicio.notificarSiProcede(p, PENDIENTE);
        assertEquals(ResultadoSms.DESACTIVADO_CLIENTE, r);
        assertNull(r.getAviso());
        verify(appSms, never()).sendMessage(anyString(), anyString());
        assertFalse(p.getEnviadoSms());
        assertEquals("DESACTIVADO_CLIENTE", p.getEstadoEnvioSms());
        assertNull(p.getFechaEnvioSms());
        assertEquals("Desactivado por el cliente", p.getEstadoSmsTexto());
    }

    @Test
    void opcionDelTallerDesactivadaPrevaleceSobreLaCasilla() {
        configurar(false, null);
        Pedido p = pedidoFin("600111222");
        p.getCliente().setNoRecibirSms(true);
        assertEquals(ResultadoSms.DESACTIVADO, servicio.notificarSiProcede(p, PENDIENTE));
        assertEquals("DESACTIVADO", p.getEstadoEnvioSms());
        verifyNoInteractions(appSms);
    }

    @Test
    void casillaPrevaleceSobreSinTelefono() {
        Pedido p = pedidoFin(null);
        p.getCliente().setNoRecibirSms(true);
        assertEquals(ResultadoSms.DESACTIVADO_CLIENTE, servicio.notificarSiProcede(p, PENDIENTE));
        assertEquals("DESACTIVADO_CLIENTE", p.getEstadoEnvioSms());
        verifyNoInteractions(appSms);
    }

    @Test
    void marcadorPedidoUsaElNumeroPorEmpresa() {
        configurar(true, "Pedido {pedido} listo");
        when(appSms.sendMessage(anyString(), anyString())).thenReturn(ResponseEntity.ok("{}"));
        Pedido p = pedidoFin("600111222");
        p.setNpedido(9001L);
        p.setNumeroEmpresa(42L);
        servicio.notificarSiProcede(p, PENDIENTE);
        ArgumentCaptor<String> texto = ArgumentCaptor.forClass(String.class);
        verify(appSms).sendMessage(eq("600111222"), texto.capture());
        assertTrue(texto.getValue().contains("42"));
        assertFalse(texto.getValue().contains("9001"));
        assertEquals("Pedido 42 listo", texto.getValue());
    }

    @Test
    void marcadorPedidoSinNumeroPorEmpresaUsaNpedido() {
        configurar(true, "Pedido {pedido} listo");
        when(appSms.sendMessage(anyString(), anyString())).thenReturn(ResponseEntity.ok("{}"));
        Pedido p = pedidoFin("600111222");
        p.setNpedido(9001L);
        p.setNumeroEmpresa(null);
        servicio.notificarSiProcede(p, PENDIENTE);
        verify(appSms).sendMessage("600111222", "Pedido 9001 listo");
    }

    @Test
    void tallerUsaNombreFiscalSiLoTiene() {
        Empresa conFiscal = empresa(EMPRESA);
        conFiscal.setNombre("Taller Sol");
        conFiscal.setNombreFiscal("Joyería Sol SL");
        when(empresas.findById(EMPRESA)).thenReturn(Optional.of(conFiscal));
        configurar(true, "{taller}");
        when(appSms.sendMessage(anyString(), anyString())).thenReturn(ResponseEntity.ok("{}"));
        servicio.notificarSiProcede(pedidoFin("600111222"), PENDIENTE);
        verify(appSms).sendMessage("600111222", "Joyería Sol SL");
    }
}
