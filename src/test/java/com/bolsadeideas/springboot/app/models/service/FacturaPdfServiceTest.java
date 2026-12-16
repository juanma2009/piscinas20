package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.*;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FacturaPdfServiceTest {
    @Test
    void simplificadaParticularMuestraSeriePrecioSinIvaYCuota() throws Exception {
        Factura factura = new Factura();
        factura.setNfactura("S-2026-000001");
        factura.setTipoFactura("SIMPLIFICADA");
        factura.setDfechaFactura("2026-11-05");
        factura.setIva(21.0);
        factura.setIvaTotal(21.0);
        factura.setFormapago("Tarjeta");
        factura.setFechaOperacion("2026-11-05");
        Producto producto = new Producto();
        producto.setNombre("Reparación");
        producto.setPrecio(100.0);
        ItemFactura item = new ItemFactura();
        item.setProducto(producto);
        item.setCantidad(1);
        factura.setItems(List.of(item));
        PdfReader lector = new PdfReader(new FacturaPdfService().generar(factura));
        try {
            String texto = new PdfTextExtractor(lector).getTextFromPage(1);
            for (String esperado : new String[]{"FACTURA SIMPLIFICADA", "S-2026-000001", "Precio sin IVA", "IVA 21.0 %", "TOTAL A PAGAR"}) {
                assertTrue(texto.contains(esperado), esperado);
            }
        } finally {
            lector.close();
        }
    }

    @Test
    void identificaEmpresaYDesglosaRetencionConfirmada() throws Exception {
        Cliente cliente = new Cliente();
        cliente.setNombre("Construcciones SL");
        cliente.setApellido("CIF:B12345678");
        Factura factura = new Factura();
        factura.setId(9L);
        factura.setCliente(cliente);
        factura.setNifCliente("B12345678");
        factura.setIva(21.0);
        factura.setIvaTotal(21.0);
        factura.setRetencionIrpf(15.0);
        Producto producto = new Producto();
        producto.setPrecio(100.0);
        ItemFactura item = new ItemFactura();
        item.setCantidad(1);
        item.setProducto(producto);
        factura.setItems(List.of(item));
        PdfReader lector = new PdfReader(new FacturaPdfService().generar(factura));
        try {
            String texto = new PdfTextExtractor(lector).getTextFromPage(1);
            assertTrue(texto.contains("Construcciones SL"));
            assertTrue(texto.contains("B12345678"));
            assertTrue(texto.contains("Retención IRPF"));
            assertTrue(texto.contains("TOTAL A PAGAR"));
        } finally {
            lector.close();
        }
    }

    @Test
    void incluyeDatosYTodasLasLineasAunqueHayaVariasPaginas() throws Exception {
        Empresa empresa = new Empresa();
        empresa.setNombre("Taller Ejemplo");
        empresa.setNombreFiscal("Taller Ejemplo Fiscal SL");
        empresa.setCif("B12345678");
        empresa.setDireccion("Calle Mayor 1");
        empresa.setCodigoPostal("28001");
        empresa.setCiudad("Madrid");
        ByteArrayOutputStream logo = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", logo);
        empresa.setLogo(logo.toByteArray());
        Cliente cliente = new Cliente();
        cliente.setNombre("Ana");
        cliente.setApellido("López");
        cliente.setEmail("ana@example.test");
        Factura factura = new Factura();
        factura.setId(42L);
        factura.setNfactura("F-2026-42");
        factura.setDfechaFactura("2026-11-04");
        factura.setEmpresa(empresa);
        factura.setCliente(cliente);
        factura.setDescripcion("Reparación de piscina");
        factura.setObservacion("Material revisado");
        factura.setFormapago("Transferencia");
        factura.setNifCliente("12345678Z");
        factura.setIva(21.0);
        factura.setIvaTotal(273.0);
        List<ItemFactura> items = new ArrayList<>();
        for (int i = 0; i < 65; i++) {
            Producto producto = new Producto();
            producto.setNombre("Producto " + i);
            producto.setCodigo("REF-" + i);
            producto.setPrecio(10.0);
            ItemFactura item = new ItemFactura();
            item.setProducto(producto);
            item.setCantidad(2);
            items.add(item);
        }
        factura.setItems(items);
        PdfReader lector = new PdfReader(new FacturaPdfService().generar(factura));
        try {
            assertTrue(lector.getNumberOfPages() > 1);
            PdfTextExtractor extractor = new PdfTextExtractor(lector);
            StringBuilder texto = new StringBuilder();
            for (int pagina = 1; pagina <= lector.getNumberOfPages(); pagina++) {
                texto.append(extractor.getTextFromPage(pagina));
            }
            for (String esperado : new String[]{"F-2026-42", "Taller Ejemplo", "B12345678", "Ana", "12345678Z", "Reparación de piscina", "Producto 0", "Producto 64", "TOTAL A PAGAR", "Transferencia", "Material revisado"}) {
                assertTrue(texto.toString().contains(esperado), esperado);
            }
        } finally {
            lector.close();
        }
    }

    /** P-133 (F4, criterio 8): factura antigua sin cuota de IVA ni total guardado sigue mostrando TOTAL A PAGAR. */
    @Test
    void totalAPagarSiempreAunqueNoHayaCuotaNiTotalGuardado() throws Exception {
        Factura factura = facturaBase100();
        factura.setRetencionIrpf(15.0);
        String texto = textoPdf(factura);
        assertTrue(texto.contains("TOTAL A PAGAR"));
        // 100 - 15 de retención, con cuota 0.
        assertTrue(texto.contains("85,00"), texto);
    }

    /** P-133 (criterio 6): base 100, IVA 21 %, IRPF 15 % -> 106,00 tanto calculado como guardado. */
    @Test
    void totalAPagarConIvaYRetencion() throws Exception {
        Factura calculada = facturaBase100();
        calculada.setIva(21.0);
        calculada.setIvaTotal(21.0);
        calculada.setRetencionIrpf(15.0);
        String texto = textoPdf(calculada);
        assertTrue(texto.contains("TOTAL A PAGAR"));
        assertTrue(texto.contains("106,00"), texto);

        Factura guardada = facturaBase100();
        guardada.setIva(21.0);
        guardada.setIvaTotal(21.0);
        guardada.setRetencionIrpf(15.0);
        FacturaFiscalService fiscal = new FacturaFiscalService();
        fiscal.calcularImpuestos(guardada);
        assertEquals(106.0, guardada.getTotal());
        assertTrue(textoPdf(guardada).contains("106,00"));
    }

    /** P-133: factura antigua sin líneas con total guardado: el PDF muestra ese total. */
    @Test
    void totalAPagarSinLineasUsaElTotalGuardado() throws Exception {
        Factura factura = new Factura();
        factura.setId(7L);
        factura.setItems(new ArrayList<>());
        factura.setTotal(121.0);
        String texto = textoPdf(factura);
        assertTrue(texto.contains("TOTAL A PAGAR"));
        assertTrue(texto.contains("121,00"), texto);
    }

    /** Factura 68 en producción: total guardado 56 sin IVA; el PDF calcula 56 + 11,76 = 67,76. */
    @Test
    void totalAPagarNoConfiaEnElTotalGuardadoSinIva() throws Exception {
        Factura factura = new Factura();
        factura.setId(68L);
        ItemFactura item = new ItemFactura();
        item.setCantidad(1);
        item.setPrecioEmitido(56.0);
        item.setDescuentoEmitido(0.0);
        factura.setItems(new ArrayList<>(List.of(item)));
        factura.setIva(21.0);
        factura.setIvaTotal(11.76);
        factura.setTotal(56.0);
        String texto = textoPdf(factura);
        assertTrue(texto.contains("TOTAL A PAGAR"));
        assertTrue(texto.contains("67,76"), texto);
    }

    /** P-140 (criterio 7): tipo 68 sin cuota guardada, particular: la cuota calculada (11,76) se pinta y cuadra con el total. */
    @Test
    void factura68SinCuotaGuardadaParticularPintaLaCuota() throws Exception {
        Factura factura = factura68SinCuota();
        String texto = textoPdf(factura);
        assertTrue(texto.contains("IVA 21.0 %"), texto);
        assertTrue(texto.contains("11,76"), texto);
        assertTrue(texto.contains("TOTAL A PAGAR"), texto);
        assertTrue(texto.contains("67,76"), texto);
        // base + cuota pintada - retención pintada = TOTAL A PAGAR
        assertEquals(factura.getTotalAPagar(), factura.getBaseImponible() + factura.getCuotaIva(), 0.0001);
    }

    /** P-140 (criterio 7): la misma factura para una empresa pinta "Cuota de IVA" con 11,76. */
    @Test
    void factura68SinCuotaGuardadaEmpresaPintaCuotaDeIva() throws Exception {
        Factura factura = factura68SinCuota();
        Cliente cliente = new Cliente();
        cliente.setNombre("Construcciones SL");
        cliente.setApellido("CIF:B12345678");
        factura.setCliente(cliente);
        String texto = textoPdf(factura);
        assertTrue(texto.contains("Cuota de IVA"), texto);
        assertTrue(texto.contains("11,76"), texto);
        assertTrue(texto.contains("67,76"), texto);
    }

    /** P-140 (criterio 7): base 100, IVA 21 %, IRPF 15 %: base + cuota - retención pintadas = TOTAL A PAGAR. */
    @Test
    void cuotaPintadaCuadraConElTotalConRetencion() throws Exception {
        Factura factura = facturaBase100();
        factura.setIva(21.0);
        factura.setRetencionIrpf(15.0);
        String texto = textoPdf(factura);
        assertTrue(texto.contains("21,00"), texto);
        assertTrue(texto.contains("15,00"), texto);
        assertTrue(texto.contains("106,00"), texto);
        assertEquals(106.0, 100.0 + factura.getCuotaIva() - 15.0, 0.0001);
    }

    /** P-140 (criterio 8): con cuota guardada y sin porcentaje no sale "null" en la etiqueta. */
    @Test
    void cuotaSinPorcentajeNoPintaNull() throws Exception {
        Factura factura = factura68SinCuota();
        factura.setIva(null);
        factura.setIvaTotal(11.76);
        String texto = textoPdf(factura);
        assertFalse(texto.contains("null"), texto);
        assertTrue(texto.contains("Cuota de IVA"), texto);
        assertTrue(texto.contains("11,76"), texto);
        assertTrue(texto.contains("67,76"), texto);
    }

    /** P-140 (criterio 9): sin IVA ni cuota no hay línea de cuota y el total es base - retención. */
    @Test
    void sinIvaNiCuotaNoPintaLineaDeCuota() throws Exception {
        Factura factura = facturaBase100();
        factura.setRetencionIrpf(15.0);
        String texto = textoPdf(factura);
        assertFalse(texto.contains("Cuota de IVA"), texto);
        assertFalse(texto.contains("· cuota"), texto);
        assertTrue(texto.contains("85,00"), texto);
    }

    private static Factura factura68SinCuota() {
        Factura factura = new Factura();
        factura.setId(68L);
        ItemFactura item = new ItemFactura();
        item.setCantidad(1);
        item.setPrecioEmitido(56.0);
        item.setDescuentoEmitido(0.0);
        factura.setItems(new ArrayList<>(List.of(item)));
        factura.setIva(21.0);
        factura.setIvaTotal(null);
        factura.setTotal(56.0);
        return factura;
    }

    private static Factura facturaBase100() {
        Factura factura = new Factura();
        factura.setId(8L);
        Producto producto = new Producto();
        producto.setNombre("Reparación");
        producto.setPrecio(100.0);
        ItemFactura item = new ItemFactura();
        item.setProducto(producto);
        item.setCantidad(1);
        factura.setItems(new ArrayList<>(List.of(item)));
        return factura;
    }

    private static String textoPdf(Factura factura) throws Exception {
        PdfReader lector = new PdfReader(new FacturaPdfService().generar(factura));
        try {
            StringBuilder texto = new StringBuilder();
            PdfTextExtractor extractor = new PdfTextExtractor(lector);
            for (int pagina = 1; pagina <= lector.getNumberOfPages(); pagina++) {
                texto.append(extractor.getTextFromPage(pagina));
            }
            return texto.toString();
        } finally {
            lector.close();
        }
    }
}
