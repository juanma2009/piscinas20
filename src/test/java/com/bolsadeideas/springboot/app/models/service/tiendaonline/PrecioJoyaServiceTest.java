package com.bolsadeideas.springboot.app.models.service.tiendaonline;

import com.bolsadeideas.springboot.app.models.entity.configuracion.Metal;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoya;
import com.bolsadeideas.springboot.app.models.entity.tiendaonline.TiendaJoyaMetal;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class PrecioJoyaServiceTest {

    private final PrecioJoyaService service = new PrecioJoyaService();

    private TiendaJoya joya(String base, boolean dos, String supDos) {
        TiendaJoya j = new TiendaJoya();
        j.setPrecioBase(new BigDecimal(base));
        j.setAdmiteDosMetales(dos);
        j.setSuplementoDosMetales(new BigDecimal(supDos));
        return j;
    }

    private void metal(TiendaJoya j, long id, String sup) {
        Metal m = new Metal();
        m.setId(id);
        TiendaJoyaMetal tm = new TiendaJoyaMetal();
        tm.setJoya(j);
        tm.setMetal(m);
        tm.setSuplemento(new BigDecimal(sup));
        j.getMetales().add(tm);
    }

    @Test
    void unMetalSumaSuSuplemento() {
        TiendaJoya j = joya("400.00", false, "0");
        metal(j, 1, "150");
        assertEquals(new BigDecimal("550.00"), service.calcular(j, 1L, null));
    }

    @Test
    void dosMetalesUsaElMayorSuplementoMasElDeCombinar() {
        TiendaJoya j = joya("400", true, "60");
        metal(j, 1, "150");
        metal(j, 2, "120");
        assertEquals(new BigDecimal("610.00"), service.calcular(j, 1L, 2L));
        assertEquals(new BigDecimal("610.00"), service.calcular(j, 2L, 1L));
    }

    @Test
    void combinacionesNoValidasLanzanExcepcion() {
        TiendaJoya j = joya("400", true, "60");
        metal(j, 1, "150");
        metal(j, 2, "120");
        assertThrows(IllegalArgumentException.class, () -> service.calcular(j, 1L, 1L));
        assertThrows(IllegalArgumentException.class, () -> service.calcular(j, 1L, 99L));
        assertThrows(IllegalArgumentException.class, () -> service.calcular(j, 99L, null));
        TiendaJoya simple = joya("400", false, "0");
        metal(simple, 1, "0");
        metal(simple, 2, "0");
        assertThrows(IllegalArgumentException.class, () -> service.calcular(simple, 1L, 2L));
    }

    @Test
    void precioDesdeUsaElMenorSuplementoOElBaseSinMetales() {
        TiendaJoya j = joya("400", false, "0");
        assertEquals(new BigDecimal("400.00"), service.precioDesde(j));
        metal(j, 1, "150");
        metal(j, 2, "20.5");
        assertEquals(new BigDecimal("420.50"), service.precioDesde(j));
    }

    @Test
    void redondeaADosDecimalesHalfUp() {
        TiendaJoya j = joya("10.005", false, "0");
        metal(j, 1, "0");
        assertEquals(new BigDecimal("10.01"), service.calcular(j, 1L, null));
    }
}
