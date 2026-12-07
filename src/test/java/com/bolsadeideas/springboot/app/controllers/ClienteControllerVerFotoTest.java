package com.bolsadeideas.springboot.app.controllers;

import ch.qos.logback.classic.Level;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.MalformedURLException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** P-116: verFoto de ClienteController y FacturaController ya no da NPE y registra el error. */
class ClienteControllerVerFotoTest {

    @Test
    void urlMalformadaDevuelve500SinNpeYRegistraError() throws Exception {
        IUploadFileService upload = mock(IUploadFileService.class);
        when(upload.load("mala.jpg")).thenThrow(new MalformedURLException("url mala"));
        ClienteController controller = new ClienteController();
        ReflectionTestUtils.setField(controller, "uploadFileService", upload);

        ResponseEntity<Resource> respuesta;
        boolean hayError;
        try (LogCaptura log = new LogCaptura(ClienteController.class)) {
            respuesta = assertDoesNotThrow(() -> controller.verFoto("mala.jpg"));
            hayError = log.hayEventoConTraza(Level.ERROR);
        }

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, respuesta.getStatusCode());
        assertTrue(hayError, "Debe registrarse un ERROR con la excepción");
    }

    @Test
    void ficheroCorrectoDevuelve200ComoHoy() throws Exception {
        IUploadFileService upload = mock(IUploadFileService.class);
        Resource recurso = mock(Resource.class);
        when(recurso.getFilename()).thenReturn("a.jpg");
        when(upload.load("a.jpg")).thenReturn(recurso);
        ClienteController controller = new ClienteController();
        ReflectionTestUtils.setField(controller, "uploadFileService", upload);

        ResponseEntity<Resource> respuesta = controller.verFoto("a.jpg");

        assertEquals(HttpStatus.OK, respuesta.getStatusCode());
        assertEquals("attachment; filename=\"a.jpg\"", respuesta.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION));
        assertSame(recurso, respuesta.getBody());
    }

    @Test
    void facturaUrlMalformadaDevuelve500SinNpeYRegistraError() throws Exception {
        IUploadFileService upload = mock(IUploadFileService.class);
        when(upload.load("mala.jpg")).thenThrow(new MalformedURLException("url mala"));
        FacturaController controller = new FacturaController();
        ReflectionTestUtils.setField(controller, "uploadFileService", upload);

        ResponseEntity<Resource> respuesta;
        boolean hayError;
        try (LogCaptura log = new LogCaptura(FacturaController.class)) {
            respuesta = assertDoesNotThrow(() -> controller.verFoto("mala.jpg"));
            hayError = log.hayEventoConTraza(Level.ERROR);
        }

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, respuesta.getStatusCode());
        assertTrue(hayError, "Debe registrarse un ERROR con la excepción");
    }
}
