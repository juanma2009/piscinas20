package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.Cita;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** P-145 1b: citas y gestor salen por CorreoService con la empresa correcta y sin romper la acción principal. */
class EmailServiceTest {

    private final CorreoService correo = mock(CorreoService.class);
    private final EmailService email = new EmailService(correo);

    private static Cita cita(String emailCliente) {
        Empresa empresa = new Empresa();
        empresa.setId(9L);
        Cliente cliente = new Cliente();
        cliente.setNombre("<b>Luis</b>");
        cliente.setApellido("Pérez");
        cliente.setEmail(emailCliente);
        Cita cita = new Cita();
        cita.setEmpresa(empresa);
        cita.setCliente(cliente);
        cita.setFechaCita(LocalDateTime.of(2026, 12, 20, 10, 30));
        cita.setObservacion("<script>x</script>");
        return cita;
    }

    @Test
    void citaSalePorCorreoServiceConLaEmpresaDeLaCitaYTextoEscapado() {
        when(correo.enviar(any(), any(), anyString(), anyString(), anyString())).thenReturn(ResultadoEnvio.ok());
        ResultadoEnvio r = email.enviarNotificacionCita(cita("luis@cliente.es"));
        assertTrue(r.enviado());
        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(correo).enviar(eq(TipoCorreo.CITA), eq(9L), eq("luis@cliente.es"), anyString(), html.capture());
        assertFalse(html.getValue().contains("<script>"));
        assertFalse(html.getValue().contains("<b>Luis"));
        assertTrue(html.getValue().contains("20/12/2026 10:30"));
    }

    @Test
    void citaConFalloDevuelveElMotivoSinLanzar() {
        when(correo.enviar(any(), any(), anyString(), anyString(), anyString()))
                .thenReturn(ResultadoEnvio.fallo(CorreoService.MOTIVO_ENVIO));
        ResultadoEnvio r = assertDoesNotThrow(() -> email.enviarNotificacionCita(cita("luis@cliente.es")));
        assertFalse(r.enviado());
        assertEquals(CorreoService.MOTIVO_ENVIO, r.motivo());
    }

    @Test
    void clienteSinEmailNoIntentaNiRegistra() {
        assertNull(email.enviarNotificacionCita(cita(" ")));
        verifyNoInteractions(correo);
    }

    @Test
    void gestorSalePorCorreoServiceConAdjuntoYLanzaConMotivoSiFalla() {
        byte[] zip = {1, 2};
        when(correo.enviar(eq(TipoCorreo.GESTOR), eq(3L), eq("g@gestoria.es"), anyString(), anyString(), eq(false), any()))
                .thenReturn(ResultadoEnvio.ok());
        assertDoesNotThrow(() -> email.enviarDocumentacionGestor(3L, "g@gestoria.es", "Doc", "texto", zip, "d.zip"));
        ArgumentCaptor<CorreoService.Adjunto> adjunto = ArgumentCaptor.forClass(CorreoService.Adjunto.class);
        verify(correo).enviar(eq(TipoCorreo.GESTOR), eq(3L), eq("g@gestoria.es"), eq("Doc"), eq("texto"), eq(false), adjunto.capture());
        assertEquals("d.zip", adjunto.getValue().nombre());
        assertArrayEquals(zip, adjunto.getValue().datos());

        when(correo.enviar(eq(TipoCorreo.GESTOR), eq(3L), eq("g@gestoria.es"), anyString(), anyString(), eq(false), any()))
                .thenReturn(ResultadoEnvio.fallo(CorreoService.MOTIVO_AUTENTICACION));
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> email.enviarDocumentacionGestor(3L, "g@gestoria.es", "Doc", "texto", zip, "d.zip"));
        assertTrue(ex.getMessage().startsWith(CorreoService.MOTIVO_AUTENTICACION));
        assertFalse(ex.getMessage().contains("Gmail"));
    }
}
