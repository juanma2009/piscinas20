package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dao.*;
import com.bolsadeideas.springboot.app.models.entity.*;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailAuthenticationException;
import javax.mail.MessagingException;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipInputStream;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GestorPdfExportTest {
    @Test
    void generaPdfRealYLoIncluyeEnElCorreoAntesDeMarcarEnviada() throws Exception {
        verificarEnvio(false);
    }

    @Test
    void falloDeCorreoMantieneLaFacturaPendiente() throws Exception {
        verificarEnvio("smtp");
    }

    @Test
    void rechazoDeGmailDaAvisoSinContabilizar() throws Exception {
        verificarEnvio("auth");
    }

    private void verificarEnvio(boolean fallaCorreo) throws Exception {
        verificarEnvio(fallaCorreo ? "smtp" : "ninguno");
    }

    private void verificarEnvio(String fallo) throws Exception {
        GestorRepository gestores = mock(GestorRepository.class);
        IFacturaDao facturas = mock(IFacturaDao.class);
        EmailService correo = mock(EmailService.class);
        Empresa empresa = new Empresa();
        empresa.setId(1L);
        Gestor gestor = new Gestor();
        gestor.setId(2L);
        gestor.setActivo(true);
        gestor.setNombre("Gestoría Azul");
        gestor.setEmpresa(empresa);
        gestor.setEmail("gestor@example.test");
        Factura factura = new Factura();
        factura.setId(42L);
        factura.setItems(List.of());
        factura.setEmpresa(empresa);
        factura.setDfechaFactura("2026-11-04");
        factura.setEnviadoagestor("NO");
        when(gestores.findByEmpresaId(1L)).thenReturn(Optional.of(gestor));
        when(facturas.findById(42L)).thenReturn(Optional.of(factura));
        doAnswer(invocacion -> {
            assertEquals("NO", factura.getEnviadoagestor());
            byte[] adjunto = invocacion.getArgument(3);
            try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(adjunto))) {
                assertEquals("ventas/factura-42.pdf", zip.getNextEntry().getName());
                byte[] pdf = zip.readAllBytes();
                assertTrue(pdf.length > 100);
                assertEquals("%PDF-", new String(pdf, 0, 5, StandardCharsets.US_ASCII));
            }
            if ("smtp".equals(fallo)) throw new MessagingException("Fallo SMTP simulado");
            if ("auth".equals(fallo)) throw new MailAuthenticationException("534 WebLoginRequired");
            return null;
        }).when(correo).enviarDocumentacionGestor(eq("gestor@example.test"), anyString(), anyString(), any(byte[].class), anyString());
        GestorService servicio = new GestorService(gestores, mock(EmpresaRepository.class),
                mock(EnvioGestorRepository.class), facturas, mock(GastoTallerRepository.class),
                mock(CompraInventarioRepository.class), correo, new FacturaPdfService());
        assertTrue(servicio.coincideDestinatario(1L, 2L, "Gestoría Azul", "gestor@example.test"));
        assertFalse(servicio.coincideDestinatario(1L, 2L, "Gestoría Azul", "otro@example.test"));
        if (!"ninguno".equals(fallo)) {
            IllegalStateException error = assertThrows(IllegalStateException.class, () -> servicio.enviarFacturas(1L, List.of(42L)));
            if ("auth".equals(fallo)) assertTrue(error.getMessage().contains("MAIL_PASS"));
            assertEquals("NO", factura.getEnviadoagestor());
            verify(facturas, never()).save(any());
        } else {
            servicio.enviarFacturas(1L, List.of(42L));
            assertEquals("SI", factura.getEnviadoagestor());
            verify(facturas).save(factura);
        }
        verify(correo).enviarDocumentacionGestor(eq("gestor@example.test"), anyString(), anyString(), any(byte[].class), anyString());
    }
}
