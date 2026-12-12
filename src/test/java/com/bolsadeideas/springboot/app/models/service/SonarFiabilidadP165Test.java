package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.CorreoEnvio;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** P-165: arreglos de fiabilidad señalados por SonarCloud en código de #159. */
class SonarFiabilidadP165Test {

    @Test
    void adjuntoComparaElContenidoDelArray() {
        CorreoService.Adjunto a = new CorreoService.Adjunto("g.zip", new byte[]{1, 2, 3}, "application/zip");
        CorreoService.Adjunto b = new CorreoService.Adjunto("g.zip", new byte[]{1, 2, 3}, "application/zip");
        CorreoService.Adjunto c = new CorreoService.Adjunto("g.zip", new byte[]{9}, "application/zip");
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
        assertNotEquals(a, c);
        assertEquals("Adjunto[g.zip]", a.toString());
    }

    @Test
    void limpiarErrorOcultaContrasenaEnMayusculasConEnie() {
        String limpio = CorreoEnvio.limpiarError("Fallo SMTP CONTRASEÑA=secreto123 rechazada");
        assertFalse(limpio.contains("secreto123"), limpio);
        assertTrue(limpio.contains("[oculto]"), limpio);
    }

    @Test
    void limpiarErrorSigueOcultandoTokenYUrl() {
        String limpio = CorreoEnvio.limpiarError("token=abc https://x.es/activar?t=1");
        assertFalse(limpio.contains("abc"), limpio);
        assertFalse(limpio.contains("https://"), limpio);
    }
}
