package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FacturaFiscalServiceTest {
    private final FacturaFiscalService servicio = new FacturaFiscalService();

    @Test
    void distingueEmpresaYParticularSinInventarNif() {
        Cliente empresa = new Cliente();
        empresa.setNombre("Construcciones SL");
        empresa.setApellido("CIF:B12345678");
        assertTrue(servicio.esEmpresa(empresa));
        assertEquals("B12345678", servicio.nifRegistrado(empresa));
        Cliente particular = new Cliente();
        particular.setNombre("Ana");
        particular.setApellido("López");
        assertFalse(servicio.esEmpresa(particular));
        assertEquals("", servicio.nifRegistrado(particular));
    }

    @Test
    void calculaIvaYRetencionSoloCuandoSeIndica() {
        Factura factura = new Factura();
        Producto producto = new Producto();
        producto.setPrecio(100.0);
        producto.setDescuento(10);
        ItemFactura item = new ItemFactura();
        item.setProducto(producto);
        item.setCantidad(2);
        factura.setItems(List.of(item));
        factura.setIva(21.0);
        servicio.calcularImpuestos(factura);
        assertEquals(180.0, factura.getBaseImponible());
        assertEquals(37.8, factura.getIvaTotal());
        assertEquals(217.8, factura.getTotal());
        factura.setRetencionIrpf(15.0);
        servicio.calcularImpuestos(factura);
        assertEquals(27.0, servicio.retencion(factura).doubleValue());
        assertEquals(190.8, factura.getBaseImponible() + factura.getIvaTotal() - servicio.retencion(factura).doubleValue());
        assertEquals(190.8, factura.getTotal());
        assertEquals(190.8, factura.getTotalAPagar());
    }

    @Test
    void avisaDeDatosFiscalesObligatorios() {
        Factura factura = new Factura();
        factura.setCliente(new Cliente());
        assertTrue(servicio.pendientes(factura, new Empresa()).size() >= 5);
    }

    @Test
    void rechazaRetencionDeParticularYTipoDeIvaNoSoportado() {
        Factura factura = new Factura();
        Cliente particular = new Cliente();
        particular.setNombre("Ana");
        particular.setApellido("López");
        factura.setCliente(particular);
        factura.setNifCliente("12345678Z");
        factura.setDomicilioCliente("Calle Mayor 1");
        factura.setDescripcion("Servicio");
        factura.setDfechaFactura("2026-11-05");
        factura.setFormapago("Tarjeta");
        factura.setTipoFactura("COMPLETA");
        factura.setRegimenEmisor("GENERAL");
        factura.setTerritorioOperacion("PENINSULA_BALEARES");
        factura.setFechaOperacion("2026-11-05");
        Producto producto = new Producto();
        producto.setNombre("Servicio de reparación");
        producto.setPrecio(10.0);
        ItemFactura item = new ItemFactura();
        item.setProducto(producto);
        item.setCantidad(1);
        factura.setItems(List.of(item));
        factura.setIva(7.0);
        factura.setRetencionIrpf(15.0);
        Empresa emisor = new Empresa();
        emisor.setNombre("Taller");
        emisor.setCif("B12345678");
        emisor.setDireccion("Calle Sol 2");
        assertEquals(2, servicio.pendientes(factura, emisor).size());
    }

    @Test
    void simplificadaOrdinariaNoExigeNifPeroRespetaLimite() {
        Factura factura = facturaParticular(300.0, "GENERAL");
        assertTrue(servicio.pendientes(factura, emisor()).isEmpty());
        factura.getItems().get(0).getProducto().setPrecio(401.0);
        assertTrue(servicio.pendientes(factura, emisor()).stream().anyMatch(e -> e.contains("límite")));
    }

    @Test
    void completaParticularExigeIdentificacionYDomicilio() {
        Factura factura = facturaParticular(500.0, "GENERAL");
        factura.setTipoFactura("COMPLETA");
        assertTrue(servicio.pendientes(factura, emisor()).stream().anyMatch(e -> e.contains("NIF")));
        assertTrue(servicio.pendientes(factura, emisor()).stream().anyMatch(e -> e.contains("domicilio")));
        factura.setNifCliente("12345678Z");
        factura.setDomicilioCliente("Calle Mayor 1");
        assertTrue(servicio.pendientes(factura, emisor()).isEmpty());
    }

    @Test
    void simplificadaMinoristaPermiteHastaTresMilYExigeDatosSiSeSolicitan() {
        Factura factura = facturaParticular(2000.0, "VENTA_MINORISTA");
        assertTrue(servicio.pendientes(factura, emisor()).isEmpty());
        factura.setIdentificacionDestinatarioSolicitada(true);
        assertTrue(servicio.pendientes(factura, emisor()).stream().anyMatch(e -> e.contains("NIF")));
        factura.setNifCliente("12345678Z");
        factura.setDomicilioCliente("Calle Sol 1");
        assertTrue(servicio.pendientes(factura, emisor()).isEmpty());
        factura.getItems().get(0).getProducto().setPrecio(3000.0);
        assertTrue(servicio.pendientes(factura, emisor()).stream().anyMatch(e -> e.contains("límite")));
    }

    @Test
    void rechazaTerritorioSinReglasFiscalesConfiguradasYAdvierteRetraso() {
        Factura factura = facturaParticular(100.0, "GENERAL");
        factura.setTerritorioOperacion("CANARIAS");
        factura.setFechaOperacion("2026-11-04");
        assertTrue(servicio.pendientes(factura, emisor()).stream().anyMatch(e -> e.contains("territorios")));
        assertNotNull(servicio.advertenciaPlazoParticular(factura));
    }

    private Factura facturaParticular(double precio, String clase) {
        Factura factura = new Factura();
        Cliente cliente = new Cliente();
        cliente.setNombre("Ana");
        cliente.setApellido("López");
        factura.setCliente(cliente);
        factura.setTipoFactura("SIMPLIFICADA");
        factura.setClaseOperacion(clase);
        factura.setRegimenEmisor("GENERAL");
        factura.setTerritorioOperacion("PENINSULA_BALEARES");
        factura.setFechaOperacion("2026-11-05");
        factura.setDfechaFactura("2026-11-05");
        factura.setDescripcion("Reparación de joya");
        factura.setFormapago("Tarjeta");
        factura.setIva(21.0);
        Producto producto = new Producto();
        producto.setNombre("Reparación de joya");
        producto.setPrecio(precio);
        ItemFactura item = new ItemFactura();
        item.setProducto(producto);
        item.setCantidad(1);
        factura.setItems(List.of(item));
        return factura;
    }

    private Empresa emisor() {
        Empresa emisor = new Empresa();
        emisor.setNombre("Taller");
        emisor.setCif("B12345678");
        emisor.setDireccion("Calle Sol 2");
        return emisor;
    }
}
