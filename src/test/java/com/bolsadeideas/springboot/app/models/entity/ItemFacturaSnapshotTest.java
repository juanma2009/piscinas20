package com.bolsadeideas.springboot.app.models.entity;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ItemFacturaSnapshotTest {
    @Test
    void importeEmitidoNoDependeDelCatalogoActual() {
        Producto producto = new Producto();
        producto.setPrecio(999.0);
        producto.setDescuento(0);
        ItemFactura linea = new ItemFactura();
        linea.setProducto(producto);
        linea.setCantidad(2);
        linea.setPrecioEmitido(100.0);
        linea.setDescuentoEmitido(10.0);
        assertEquals(180.0, linea.calcularImporte(), 0.001);
        // P-140: la regla estática da exactamente lo mismo.
        assertEquals(linea.calcularImporte(), ItemFactura.importe(2, 100.0, 10.0, 999.0, 0));
    }

    /** P-140: línea sin snapshot, producto precio 50, descuento 10, cantidad 2 -> 90. */
    @Test
    void importeSinSnapshotUsaElProducto() {
        Producto producto = new Producto();
        producto.setPrecio(50.0);
        producto.setDescuento(10);
        ItemFactura linea = new ItemFactura();
        linea.setProducto(producto);
        linea.setCantidad(2);
        assertEquals(90.0, linea.calcularImporte(), 0.0001);
        assertEquals(linea.calcularImporte(), ItemFactura.importe(2, null, null, 50.0, 10));
    }

    @Test
    void importeSinProductoNiSnapshotEsCero() {
        ItemFactura linea = new ItemFactura();
        linea.setCantidad(2);
        assertEquals(0.0, linea.calcularImporte());
        assertEquals(0.0, ItemFactura.importe(2, null, null, null, null));
        assertEquals(0.0, ItemFactura.importe(null, 10.0, null, 10.0, 0));
    }

    @Test
    void descuentoDeProductoNuloCuentaCero() {
        assertEquals(100.0, ItemFactura.importe(2, null, null, 50.0, null));
    }
}
