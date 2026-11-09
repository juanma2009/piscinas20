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
    }
}
