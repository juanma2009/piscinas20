package com.bolsadeideas.springboot.app.controllers;

import ch.qos.logback.classic.Level;
import com.bolsadeideas.springboot.app.models.entity.Albaran;
import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.bolsadeideas.springboot.app.models.service.AlbaranServiceImpl;
import com.bolsadeideas.springboot.app.models.service.IClienteService;
import com.bolsadeideas.springboot.app.models.service.IUploadFileService;
import com.bolsadeideas.springboot.app.util.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.support.SimpleSessionStatus;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** P-116: AlbaranController registra los errores y avisa al usuario en lugar de tragárselos. */
class AlbaranControllerErroresTest {

    private IClienteService clientes;
    private AlbaranServiceImpl albaranService;
    private IUploadFileService upload;
    private AlbaranController controller;

    @BeforeEach
    void preparar() {
        clientes = mock(IClienteService.class);
        albaranService = mock(AlbaranServiceImpl.class);
        upload = mock(IUploadFileService.class);
        when(clientes.findProductoById(1L)).thenReturn(new Producto());
        controller = new AlbaranController();
        ReflectionTestUtils.setField(controller, "clienteService", clientes);
        ReflectionTestUtils.setField(controller, "albaranService", albaranService);
        ReflectionTestUtils.setField(controller, "uploadFileService", upload);
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    private Albaran albaranDeCliente5() {
        Cliente cliente = new Cliente();
        cliente.setId(5L);
        Albaran albaran = new Albaran();
        albaran.setCliente(cliente);
        albaran.setNumeroAlbaran("A-1");
        return albaran;
    }

    private BindingResult sinErrores() {
        BindingResult result = mock(BindingResult.class);
        when(result.hasErrors()).thenReturn(false);
        return result;
    }

    private MockMultipartFile foto() {
        return new MockMultipartFile("file", "foto.jpg", "image/jpeg", new byte[]{1, 2, 3});
    }

    @Test
    void fallaLaCopiaDeLaFotoRegistraErrorYAvisaAlUsuario() throws Exception {
        when(upload.copy(any())).thenThrow(new IOException("disco lleno"));
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String vista;
        boolean hayError;
        try (LogCaptura log = new LogCaptura(AlbaranController.class)) {
            vista = controller.guardar(albaranDeCliente5(), sinErrores(), new ExtendedModelMap(),
                    new Long[]{1L}, new Integer[]{1}, flash, new SimpleSessionStatus(), foto());
            hayError = log.hayEventoConTraza(Level.ERROR);
        }

        assertEquals("redirect:/albaranes/form/5", vista);
        Object error = flash.getFlashAttributes().get("error");
        assertNotNull(error);
        assertTrue(error.toString().contains("No se pudo guardar el archivo adjunto"));
        assertFalse(flash.getFlashAttributes().containsKey("info"));
        verify(albaranService).save(argThat(a -> a.getFoto() == null));
        assertTrue(hayError, "Debe registrarse un ERROR con la excepción");
    }

    @Test
    void copiaCorrectaMantieneElComportamiento() throws Exception {
        when(upload.copy(any())).thenReturn("x.jpg");
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String vista = controller.guardar(albaranDeCliente5(), sinErrores(), new ExtendedModelMap(),
                new Long[]{1L}, new Integer[]{1}, flash, new SimpleSessionStatus(), foto());

        assertEquals("redirect:/albaranes/form/5", vista);
        assertEquals("Has subido correctamente 'x.jpg'", flash.getFlashAttributes().get("info"));
        assertTrue(flash.getFlashAttributes().containsKey("success"));
        assertFalse(flash.getFlashAttributes().containsKey("error"));
        verify(albaranService).save(argThat(a -> "x.jpg".equals(a.getFoto())));
    }

    @Test
    void informeConErrorDevuelve500ConMensaje() throws Exception {
        when(clientes.generateJasperPrints("Ana", "ARREGLO")).thenThrow(new RuntimeException("fallo jasper"));

        ResponseEntity<?> respuesta;
        boolean hayError;
        try (LogCaptura log = new LogCaptura(AlbaranController.class)) {
            respuesta = controller.generateReport(mock(HttpServletResponse.class), "Ana", "ARREGLO");
            hayError = log.hayEventoConTraza(Level.ERROR);
        }

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, respuesta.getStatusCode());
        assertEquals("No se pudo generar el informe de albaranes.", respuesta.getBody());
        MediaType tipo = respuesta.getHeaders().getContentType();
        assertNotNull(tipo);
        assertEquals("text", tipo.getType());
        assertEquals("plain", tipo.getSubtype());
        assertEquals(StandardCharsets.UTF_8, tipo.getCharset());
        assertTrue(hayError, "Debe registrarse un ERROR con la excepción");
    }

    @Test
    void verFotoMalformadaDevuelve500YRegistra() throws Exception {
        when(upload.load("mala.jpg")).thenThrow(new MalformedURLException("url mala"));

        ResponseEntity<?> respuesta;
        boolean hayError;
        try (LogCaptura log = new LogCaptura(AlbaranController.class)) {
            respuesta = controller.verFoto("mala.jpg");
            hayError = log.hayEventoConTraza(Level.ERROR);
        }

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, respuesta.getStatusCode());
        assertTrue(hayError, "Debe registrarse un ERROR con la excepción");
    }
}
