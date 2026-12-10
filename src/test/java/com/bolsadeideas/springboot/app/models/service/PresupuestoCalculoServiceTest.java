package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.ItemPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** P-117 S5 y criterios 5 y 7. */
class PresupuestoCalculoServiceTest {
    private final PresupuestoCalculoService calculo = new PresupuestoCalculoService(new FacturaFiscalService());

    @Test
    void ejemploDelCriterio7() {
        Presupuesto p = valido(particular());
        p.addItem(linea("2", "100", "10"));
        p.addItem(linea("1", "50", "0"));
        calculo.calcular(p);
        assertEquals(new BigDecimal("180.00"), p.getItems().get(0).getImporte());
        assertEquals(new BigDecimal("50.00"), p.getItems().get(1).getImporte());
        assertEquals(new BigDecimal("230.00"), p.getBaseImponible());
        assertEquals(new BigDecimal("48.30"), p.getCuotaIva());
        assertEquals(new BigDecimal("0.00"), p.getCuotaRetencion());
        assertEquals(new BigDecimal("278.30"), p.getTotal());
    }

    @Test
    void redondeoHalfUpConCantidadesDecimales() {
        Presupuesto p = valido(particular());
        // 1,5 × 3,33 = 4,995 → 5,00 (HALF_UP); 0,333 × 10 × 0,85 = 2,8305 → 2,83
        p.addItem(linea("1.5", "3.33", "0"));
        p.addItem(linea("0.333", "10", "15"));
        p.setIvaPorcentaje(new BigDecimal("10"));
        calculo.calcular(p);
        assertEquals(new BigDecimal("5.00"), p.getItems().get(0).getImporte());
        assertEquals(new BigDecimal("2.83"), p.getItems().get(1).getImporte());
        assertEquals(new BigDecimal("7.83"), p.getBaseImponible());
        assertEquals(new BigDecimal("0.78"), p.getCuotaIva()); // 0,783 → 0,78
        assertEquals(new BigDecimal("8.61"), p.getTotal());
    }

    @Test
    void retencionIrpfParaEmpresa() {
        Presupuesto p = valido(empresa());
        p.addItem(linea("2", "100", "10"));
        p.addItem(linea("1", "50", "0"));
        p.setRetencionIrpf(new BigDecimal("15"));
        assertTrue(calculo.validar(p).isEmpty());
        calculo.calcular(p);
        assertEquals(new BigDecimal("230.00"), p.getBaseImponible());
        assertEquals(new BigDecimal("48.30"), p.getCuotaIva());
        assertEquals(new BigDecimal("34.50"), p.getCuotaRetencion());
        assertEquals(new BigDecimal("243.80"), p.getTotal()); // 230 + 48,30 − 34,50
    }

    @Test
    void presupuestoValidoNoTieneErrores() {
        Presupuesto p = valido(particular());
        p.addItem(linea("1", "0", "100"));
        assertEquals(List.of(), calculo.validar(p));
    }

    @Test
    void sinLineas() {
        Presupuesto p = valido(particular());
        assertTrue(contiene(calculo.validar(p), "al menos una línea"));
    }

    @Test
    void sinCliente() {
        Presupuesto p = valido(null);
        p.addItem(linea("1", "10", "0"));
        assertTrue(contiene(calculo.validar(p), "cliente"));
    }

    @Test
    void cantidadCeroONegativa() {
        for (String cantidad : new String[]{"0", "-1"}) {
            Presupuesto p = valido(particular());
            p.addItem(linea(cantidad, "10", "0"));
            assertTrue(contiene(calculo.validar(p), "cantidad debe ser mayor que 0"), cantidad);
        }
        Presupuesto p = valido(particular());
        p.addItem(linea(null, "10", "0"));
        assertTrue(contiene(calculo.validar(p), "cantidad debe ser mayor que 0"));
    }

    @Test
    void precioNegativo() {
        Presupuesto p = valido(particular());
        p.addItem(linea("1", "-0.01", "0"));
        assertTrue(contiene(calculo.validar(p), "precio"));
    }

    @Test
    void descuentoFueraDeRango() {
        for (String dto : new String[]{"-1", "100.01"}) {
            Presupuesto p = valido(particular());
            p.addItem(linea("1", "10", dto));
            assertTrue(contiene(calculo.validar(p), "descuento debe estar entre 0 y 100"), dto);
        }
    }

    @Test
    void ivaNoAdmitido() {
        for (String iva : new String[]{"0", "7", "22"}) {
            Presupuesto p = valido(particular());
            p.addItem(linea("1", "10", "0"));
            p.setIvaPorcentaje(new BigDecimal(iva));
            assertTrue(contiene(calculo.validar(p), "IVA"), iva);
        }
        Presupuesto p = valido(particular());
        p.addItem(linea("1", "10", "0"));
        p.setIvaPorcentaje(null);
        assertTrue(contiene(calculo.validar(p), "IVA"));
        p.setIvaPorcentaje(new BigDecimal("4.00"));
        assertTrue(calculo.validar(p).isEmpty());
    }

    @Test
    void validezAnteriorALaEmision() {
        Presupuesto p = valido(particular());
        p.addItem(linea("1", "10", "0"));
        p.setFechaValidez(p.getFechaEmision().minusDays(1));
        assertTrue(contiene(calculo.validar(p), "validez no puede ser anterior"));
        p.setFechaValidez(p.getFechaEmision());
        assertTrue(calculo.validar(p).isEmpty(), "el mismo día es válido");
    }

    @Test
    void retencionSoloParaEmpresasYEntre0y100() {
        Presupuesto p = valido(particular());
        p.addItem(linea("1", "10", "0"));
        p.setRetencionIrpf(new BigDecimal("15"));
        assertTrue(contiene(calculo.validar(p), "solo se aplica a clientes empresa"));

        Presupuesto e = valido(empresa());
        e.addItem(linea("1", "10", "0"));
        e.setRetencionIrpf(new BigDecimal("101"));
        assertTrue(contiene(calculo.validar(e), "entre 0 y 100"));
    }

    @Test
    void lineaSinProducto() {
        Presupuesto p = valido(particular());
        ItemPresupuesto item = linea("1", "10", "0");
        item.setProducto(null);
        p.addItem(item);
        assertTrue(contiene(calculo.validar(p), "producto del catálogo"));
    }

    static boolean contiene(List<String> errores, String texto) {
        return errores.stream().anyMatch(e -> e.contains(texto));
    }

    static Presupuesto valido(Cliente cliente) {
        Presupuesto p = new Presupuesto();
        p.setCliente(cliente);
        p.setFechaEmision(LocalDate.of(2026, 12, 9));
        p.setFechaValidez(LocalDate.of(2027, 1, 8));
        p.setIvaPorcentaje(new BigDecimal("21.00"));
        return p;
    }

    static ItemPresupuesto linea(String cantidad, String precio, String descuento) {
        ItemPresupuesto i = new ItemPresupuesto();
        Producto producto = new Producto();
        producto.setId(1L);
        producto.setNombre("Anillo");
        i.setProducto(producto);
        i.setConcepto("Anillo");
        i.setCantidad(cantidad == null ? null : new BigDecimal(cantidad));
        i.setPrecioUnitario(new BigDecimal(precio));
        i.setDescuento(new BigDecimal(descuento));
        return i;
    }

    static Cliente particular() {
        Cliente c = new Cliente();
        c.setId(10L);
        c.setNombre("Ana");
        c.setApellido("López");
        return c;
    }

    static Cliente empresa() {
        Cliente c = new Cliente();
        c.setId(11L);
        c.setNombre("Joyas SL");
        c.setApellido("CIF:B12345678");
        return c;
    }
}
