package com.bolsadeideas.springboot.app.models.entity;

import com.bolsadeideas.springboot.app.models.service.FacturaFiscalService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** P-133: base imponible y total a pagar calculados en un único sitio. */
class FacturaTotalesTest {

    @Test
    void baseImponibleSumaLineasConSnapshot() {
        Factura factura = new Factura();
        factura.addItemFactura(lineaEmitida(2, 50.0, 10.0));   // 90
        factura.addItemFactura(lineaEmitida(1, 10.0, null));   // 10
        assertEquals(100.0, factura.getBaseImponible(), 0.001);
    }

    @Test
    void baseImponibleConLineaSinSnapshotYProductoSinDescuento() {
        Producto producto = new Producto();
        producto.setPrecio(25.0);
        producto.setDescuento(0);
        ItemFactura linea = new ItemFactura();
        linea.setProducto(producto);
        linea.setCantidad(4);
        Factura factura = new Factura();
        factura.addItemFactura(linea);
        factura.addItemFactura(new ItemFactura()); // sin producto ni snapshot: 0
        assertEquals(100.0, factura.getBaseImponible(), 0.001);
    }

    @Test
    void baseImponibleEsCeroSinLineasOConItemsNull() {
        Factura sinLineas = new Factura();
        assertEquals(0.0, sinLineas.getBaseImponible());
        assertEquals(0.0, sinLineas.getTotalAPagar());
        Factura itemsNull = new Factura();
        itemsNull.setItems(null);
        assertEquals(0.0, itemsNull.getBaseImponible());
        assertEquals(0.0, itemsNull.getTotalAPagar());
        assertEquals(0.0, itemsNull.getSubTotal());
    }

    @Test
    void getTotalDevuelveElTotalGuardado() {
        Factura factura = new Factura();
        factura.addItemFactura(lineaEmitida(1, 100.0, null));
        factura.setIva(21.0);
        factura.setIvaTotal(21.0);
        assertNull(factura.getTotal());
        factura.setTotal(121.0);
        assertEquals(121.0, factura.getTotal());
        assertEquals(121.0, factura.getTotalAPagar());
        assertEquals(100.0, factura.getBaseImponible(), 0.001);
    }

    /** Factura 68 en producción: total guardado sin IVA (56,00); el total a pagar se calcula: 56 + 11,76. */
    @Test
    void factura68TotalGuardadoSinIvaNoGana() {
        Factura factura = new Factura();
        factura.addItemFactura(lineaEmitida(1, 56.0, null));
        factura.setIva(21.0);
        factura.setIvaTotal(11.76);
        factura.setTotal(56.0);
        assertEquals(56.0, factura.getBaseImponible(), 0.001);
        assertEquals(67.76, factura.getTotalAPagar());
        assertEquals(56.0, factura.getTotal()); // el campo guardado no se toca
    }

    @Test
    void sinLineasConTotalGuardadoDevuelveElTotalGuardado() {
        Factura factura = new Factura();
        factura.setIva(21.0);
        factura.setTotal(121.0);
        assertEquals(0.0, factura.getBaseImponible());
        assertEquals(121.0, factura.getTotalAPagar());
    }

    @Test
    void sinCuotaGuardadaCalculaLaCuotaConElPorcentaje() {
        Factura factura = new Factura();
        factura.addItemFactura(lineaEmitida(1, 33.33, null));
        factura.setIva(21.0);           // 33,33 x 21 % = 6,9993 -> 7,00
        factura.setTotal(33.33);        // guardado sin IVA: no gana
        assertEquals(40.33, factura.getTotalAPagar());
    }

    @Test
    void totalAPagarSinTotalGuardadoCalculaBaseMasIvaMenosRetencion() {
        Factura factura = new Factura();
        factura.addItemFactura(lineaEmitida(1, 100.0, null));
        factura.setIva(21.0);
        factura.setIvaTotal(21.0);
        factura.setRetencionIrpf(15.0);
        assertEquals(106.0, factura.getTotalAPagar());
    }

    @Test
    void totalAPagarSinIvaNiPorcentajeUsaCuotaCero() {
        Factura factura = new Factura();
        factura.addItemFactura(lineaEmitida(3, 33.333, null)); // 99.999
        assertEquals(100.0, factura.getTotalAPagar());
    }

    @Test
    void coincideConFacturaFiscalService() {
        FacturaFiscalService fiscal = new FacturaFiscalService();
        Factura guardada = facturaBase100();
        fiscal.calcularImpuestos(guardada);
        assertEquals(106.0, guardada.getTotal());
        assertEquals(106.0, guardada.getTotalAPagar());

        // Misma factura sin total guardado: el cálculo de la entidad da lo mismo que el servicio.
        Factura sinTotal = facturaBase100();
        sinTotal.setIvaTotal(guardada.getIvaTotal());
        assertNull(sinTotal.getTotal());
        assertEquals(guardada.getTotal(), sinTotal.getTotalAPagar());

        // Con decimales que obligan a redondear la retención.
        Factura impar = new Factura();
        impar.addItemFactura(lineaEmitida(1, 33.33, null));
        impar.setIva(21.0);
        impar.setRetencionIrpf(15.0);
        fiscal.calcularImpuestos(impar);
        Double guardado = impar.getTotal();
        impar.setTotal(null);
        assertEquals(guardado, impar.getTotalAPagar());
    }

    private static Factura facturaBase100() {
        Factura factura = new Factura();
        List<ItemFactura> items = new ArrayList<>();
        items.add(lineaEmitida(1, 100.0, null));
        factura.setItems(items);
        factura.setIva(21.0);
        factura.setRetencionIrpf(15.0);
        return factura;
    }

    private static ItemFactura lineaEmitida(int cantidad, double precio, Double descuento) {
        ItemFactura linea = new ItemFactura();
        linea.setCantidad(cantidad);
        linea.setPrecioEmitido(precio);
        linea.setDescuentoEmitido(descuento);
        return linea;
    }
}
