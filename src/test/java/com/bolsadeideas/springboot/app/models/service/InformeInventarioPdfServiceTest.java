package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dto.InformeInventario;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/** P-130: contenido del PDF del informe de inventario. */
class InformeInventarioPdfServiceTest {
    private final InformeInventarioPdfService servicio = new InformeInventarioPdfService();

    @Test
    void contieneCabeceraGruposTotalesYEtiquetasSinLogo() throws Exception {
        InformeInventario informe = informe(false);
        byte[] pdf = servicio.generar(informe);
        assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
        String texto = texto(pdf);
        for (String esperado : new String[]{"INFORME DE INVENTARIO", "Taller Fiscal SL", "CIF: B11111111",
                "Inventario a 11/12/2026 10:32", "Generado por: admin", "ORO", "Sin clasificar", "Subtotal ORO",
                "RESUMEN POR MATERIAL", "1.234,56 €", "Sin stock", "Sin precio", "STOCK BAJO", "Página 1",
                "Documento de control interno"}) {
            assertTrue(texto.contains(esperado), esperado);
        }
        assertFalse(texto.contains("Valor por gramo"));
        assertFalse(texto.contains("Parcial:"));
    }

    @Test
    void conPorGramoSaleLaColumnaYLaNotaDeParcialConLogo() throws Exception {
        InformeInventario informe = informe(true);
        ByteArrayOutputStream logo = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", logo);
        informe.setLogo(logo.toByteArray());
        String texto = texto(servicio.generar(informe));
        assertTrue(texto.contains("Valor por gramo"));
        assertTrue(texto.contains("Parcial: 2 productos sin precio por gramo"));
        assertTrue(texto.contains("600,00 €"));
    }

    @Test
    void sinStockBajoLoDiceYSinProductosValoradosTambien() throws Exception {
        InformeInventario informe = base(false);
        informe.setValorado(true);
        informe.setStockBajo(true);
        String texto = texto(servicio.generar(informe));
        assertTrue(texto.contains("No hay productos con stock bajo"));
        assertTrue(texto.contains("No hay productos en el inventario"));
    }

    @Test
    void logoCorruptoLanzaIllegalState() {
        InformeInventario informe = informe(false);
        informe.setLogo(new byte[]{1, 2, 3, 4});
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> servicio.generar(informe));
        assertEquals("No se pudo generar el PDF del inventario", e.getMessage());
    }

    @Test
    void monedaEnFormatoEspanol() {
        assertEquals("1.234,56 €", InformeInventarioPdfService.moneda(1234.564));
        assertEquals("0,00 €", InformeInventarioPdfService.moneda(0.0));
    }

    private static InformeInventario base(boolean porGramo) {
        InformeInventario i = new InformeInventario();
        i.setFechaHora(LocalDateTime.of(2026, 12, 11, 10, 32));
        i.setEmpresaId(1L);
        i.setEmpresaNombre("Taller Fiscal SL");
        i.setEmpresaCif("B11111111");
        i.setUsuario("admin");
        i.setPorGramo(porGramo);
        return i;
    }

    private static InformeInventario informe(boolean porGramo) {
        InformeInventario i = base(porGramo);
        i.setValorado(true);
        i.setStockBajo(true);
        InformeInventario.Grupo oro = grupo("ORO", "ORO");
        InformeInventario.Linea anillo = linea("A-ORO", "Anillo oro", "GR", 10.0, 123.456, 60.0, 600.0);
        InformeInventario.Linea broche = linea("A-NEG", "Broche", "UDS", -3.0, 100.0, null, null);
        oro.getLineas().add(anillo);
        oro.getLineas().add(broche);
        oro.setNumProductos(2);
        oro.setGramos(10.0);
        oro.setValorCompra(1234.56);
        oro.setValorPorGramo(600.0);
        oro.setSinPrecioPorGramo(2);
        InformeInventario.Grupo sin = grupo("", "Sin clasificar");
        sin.getLineas().add(linea("A-CAJ", "Caja", "UDS", 7.0, null, null, null));
        sin.setNumProductos(1);
        sin.setUnidades(7.0);
        i.getGrupos().add(oro);
        i.getGrupos().add(sin);
        i.setNumLineasValoradas(3);
        i.setValorTotal(1234.56);
        i.setValorPorGramoTotal(600.0);
        i.setSinPrecioPorGramoTotal(2);
        i.setGramosTotal(10.0);
        i.setUnidadesTotal(7.0);
        i.getLineasStockBajo().add(broche);
        return i;
    }

    private static InformeInventario.Grupo grupo(String clave, String etiqueta) {
        InformeInventario.Grupo g = new InformeInventario.Grupo();
        g.setClave(clave);
        g.setEtiqueta(etiqueta);
        return g;
    }

    private static InformeInventario.Linea linea(String codigo, String nombre, String unidad, double cantidad,
                                                 Double precioCompra, Double precioPorGramo, Double valorPorGramo) {
        InformeInventario.Linea l = new InformeInventario.Linea();
        l.setCodigo(codigo);
        l.setNombre(nombre);
        l.setProveedor("Proveedor A");
        l.setUnidadMedida(unidad);
        l.setCantidad(cantidad);
        l.setPrecioCompra(precioCompra);
        l.setPrecioPorGramo(precioPorGramo);
        l.setValorPorGramo(valorPorGramo);
        l.setValorCompra(cantidad > 0 && precioCompra != null ? cantidad * precioCompra : 0.0);
        return l;
    }

    private static String texto(byte[] pdf) throws Exception {
        PdfReader reader = new PdfReader(pdf);
        try {
            PdfTextExtractor extractor = new PdfTextExtractor(reader);
            StringBuilder sb = new StringBuilder();
            for (int p = 1; p <= reader.getNumberOfPages(); p++) sb.append(extractor.getTextFromPage(p)).append('\n');
            return sb.toString();
        } finally {
            reader.close();
        }
    }
}
