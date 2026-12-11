package com.bolsadeideas.springboot.app.util;

import org.junit.jupiter.api.Test;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Calendar;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

class FechaVistaTest {

    @Test
    void nuloYVacioDevuelvenNulo() {
        assertNull(FechaVista.dmy(null));
        assertNull(FechaVista.dmy(""));
        assertNull(FechaVista.dmy("   "));
    }

    @Test
    void cadenasIso() {
        assertEquals("22/09/2026", FechaVista.dmy("2026-09-22"));
        assertEquals("22/09/2026", FechaVista.dmy("2026-09-22 00:00:00.0"));
        assertEquals("22/09/2026", FechaVista.dmy("2026-09-22T10:15:30"));
    }

    @Test
    void cadenaYaEnDmySeQuedaIgual() {
        assertEquals("05/11/2026", FechaVista.dmy("05/11/2026"));
    }

    @Test
    void tiposFecha() {
        assertEquals("22/09/2026", FechaVista.dmy(java.sql.Date.valueOf("2026-09-22")));
        assertEquals("22/09/2026", FechaVista.dmy(LocalDate.of(2026, 9, 22)));
        assertEquals("22/09/2026", FechaVista.dmy(LocalDateTime.of(2026, 9, 22, 23, 59)));
    }

    @Test
    void formatoDeDateToString() {
        Calendar cal = Calendar.getInstance();
        cal.set(2026, Calendar.NOVEMBER, 5, 12, 0, 0);
        Date fecha = cal.getTime();
        assertEquals(new SimpleDateFormat("dd/MM/yyyy").format(fecha), FechaVista.dmy(fecha.toString()));
        assertEquals("05/11/2026", FechaVista.dmy(fecha.toString()));
    }

    @Test
    void valorDesconocidoSeDevuelveSinExcepcion() {
        assertEquals("basura", assertDoesNotThrow(() -> FechaVista.dmy("basura")));
        assertEquals("2026-13-45", FechaVista.dmy("2026-13-45"));
    }
}
