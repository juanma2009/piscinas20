package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.dto.InformeInventario;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * P-130: PDF del informe de inventario con OpenPDF y el mismo estilo que {@link FacturaPdfService} y
 * {@link PresupuestoPdfService}. Solo usa los datos del {@link InformeInventario}; no accede a la BD.
 * A4 vertical; apaisado si lleva la columna de valor por gramo.
 */
@Service
public class InformeInventarioPdfService {
    static final String PIE_TEXTO = "Valoración a precio de compra registrado en la ficha del producto. Documento de control interno.";
    private static final Locale ES = new Locale("es", "ES");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Color AZUL = new Color(34, 64, 88);
    private static final Color CABECERA = new Color(231, 239, 245);
    private static final Color SUBTOTAL = new Color(245, 248, 250);
    private static final Font TITULO = new Font(Font.HELVETICA, 21, Font.BOLD, AZUL);
    private static final Font SECCION = new Font(Font.HELVETICA, 10, Font.BOLD, AZUL);
    private static final Font TEXTO = new Font(Font.HELVETICA, 9);
    private static final Font NEGRITA = new Font(Font.HELVETICA, 9, Font.BOLD);
    private static final Font PIE = new Font(Font.HELVETICA, 8, Font.ITALIC, Color.GRAY);
    private static final String GUION = "—";

    public byte[] generar(InformeInventario informe) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document documento = new Document(informe.isPorGramo() ? PageSize.A4.rotate() : PageSize.A4, 40, 40, 42, 54);
        try {
            PdfWriter writer = PdfWriter.getInstance(documento, salida);
            writer.setPageEvent(new PiePagina());
            documento.open();
            cabecera(documento, informe);
            if (informe.isValorado()) valorado(documento, informe);
            if (informe.isStockBajo()) stockBajo(documento, informe);
            documento.close();
            return salida.toByteArray();
        } catch (IOException | RuntimeException ex) {
            cerrarTrasError(documento, ex);
            throw new IllegalStateException("No se pudo generar el PDF del inventario", ex);
        }
    }

    /** Cerrar un documento a medias puede volver a fallar; ese segundo error se adjunta al original. */
    private static void cerrarTrasError(Document documento, Exception original) {
        try {
            if (documento.isOpen()) documento.close();
        } catch (RuntimeException cierre) {
            original.addSuppressed(cierre);
        }
    }

    private static void cabecera(Document documento, InformeInventario informe) throws DocumentException, IOException {
        if (informe.getLogo() != null && informe.getLogo().length > 0) {
            Image logo = Image.getInstance(informe.getLogo());
            logo.scaleToFit(120, 65);
            logo.setAlignment(Element.ALIGN_RIGHT);
            documento.add(logo);
        }
        documento.add(new Paragraph("INFORME DE INVENTARIO", TITULO));
        documento.add(new Paragraph("Inventario a " + (informe.getFechaHora() == null ? GUION : FECHA_HORA.format(informe.getFechaHora())), NEGRITA));
        PdfPTable empresa = new PdfPTable(1);
        empresa.setWidthPercentage(100);
        empresa.setSpacingBefore(8);
        empresa.setSpacingAfter(10);
        PdfPCell bloque = new PdfPCell();
        bloque.setPadding(10);
        bloque.addElement(new Paragraph("EMPRESA", SECCION));
        bloque.addElement(new Paragraph(valor(informe.getEmpresaNombre()), TEXTO));
        if (!vacio(informe.getEmpresaCif())) bloque.addElement(new Paragraph("CIF: " + informe.getEmpresaCif(), TEXTO));
        if (!vacio(informe.getEmpresaDireccion())) bloque.addElement(new Paragraph(informe.getEmpresaDireccion(), TEXTO));
        if (!vacio(informe.getUsuario())) bloque.addElement(new Paragraph("Generado por: " + informe.getUsuario(), TEXTO));
        empresa.addCell(bloque);
        documento.add(empresa);
    }

    private static void valorado(Document documento, InformeInventario informe) throws DocumentException {
        boolean porGramo = informe.isPorGramo();
        documento.add(new Paragraph("INVENTARIO VALORADO", SECCION));
        espacio(documento);
        if (informe.getGrupos().isEmpty()) {
            documento.add(new Paragraph("No hay productos en el inventario", TEXTO));
            espacio(documento);
            return;
        }
        for (InformeInventario.Grupo grupo : informe.getGrupos()) {
            documento.add(new Paragraph(grupo.getEtiqueta(), NEGRITA));
            List<String> cabeceras = new ArrayList<>(List.of("Código", "Nombre", "Proveedor", "Cantidad", "Precio compra", "Valor compra"));
            float[] anchos = porGramo ? new float[]{1.3f, 3.0f, 2.2f, 1.4f, 1.4f, 1.5f, 1.4f, 1.5f}
                    : new float[]{1.3f, 3.0f, 2.2f, 1.4f, 1.5f, 1.6f};
            if (porGramo) {
                cabeceras.add("Precio/gramo");
                cabeceras.add("Valor por gramo");
            }
            PdfPTable tabla = tabla(anchos, cabeceras);
            for (InformeInventario.Linea l : grupo.getLineas()) {
                celda(tabla, valor(l.getCodigo()), Element.ALIGN_LEFT);
                celda(tabla, valor(l.getNombre()), Element.ALIGN_LEFT);
                celda(tabla, valor(l.getProveedor()), Element.ALIGN_LEFT);
                celda(tabla, cantidad(l), Element.ALIGN_RIGHT);
                celda(tabla, l.isSinPrecio() ? "Sin precio" : moneda(l.getPrecioCompra()), Element.ALIGN_RIGHT);
                celda(tabla, l.isSinStock() ? "Sin stock" : moneda(l.getValorCompra()), Element.ALIGN_RIGHT);
                if (porGramo) {
                    celda(tabla, l.getPrecioPorGramo() == null ? GUION : moneda(l.getPrecioPorGramo()), Element.ALIGN_RIGHT);
                    celda(tabla, l.getValorPorGramo() == null ? GUION : moneda(l.getValorPorGramo()), Element.ALIGN_RIGHT);
                }
            }
            PdfPCell etiqueta = new PdfPCell(new Phrase("Subtotal " + grupo.getEtiqueta(), NEGRITA));
            etiqueta.setColspan(5);
            etiqueta.setPadding(5);
            etiqueta.setBackgroundColor(SUBTOTAL);
            tabla.addCell(etiqueta);
            total(tabla, moneda(grupo.getValorCompra()));
            if (porGramo) {
                total(tabla, "");
                total(tabla, moneda(grupo.getValorPorGramo()));
            }
            tabla.setSpacingAfter(10);
            documento.add(tabla);
        }

        documento.add(new Paragraph("RESUMEN POR MATERIAL", SECCION));
        espacio(documento);
        List<String> cabeceras = new ArrayList<>(List.of("Material", "Productos", "Gramos", "Unidades", "Valor compra"));
        if (porGramo) cabeceras.add("Valor por gramo");
        PdfPTable resumen = tabla(porGramo ? new float[]{2.5f, 1.2f, 1.5f, 1.5f, 1.8f, 1.8f} : new float[]{2.5f, 1.2f, 1.5f, 1.5f, 1.8f}, cabeceras);
        for (InformeInventario.Grupo g : informe.getGrupos()) {
            celda(resumen, g.getEtiqueta(), Element.ALIGN_LEFT);
            celda(resumen, String.valueOf(g.getNumProductos()), Element.ALIGN_RIGHT);
            celda(resumen, numero(g.getGramos()), Element.ALIGN_RIGHT);
            celda(resumen, numero(g.getUnidades()), Element.ALIGN_RIGHT);
            celda(resumen, moneda(g.getValorCompra()), Element.ALIGN_RIGHT);
            if (porGramo) celda(resumen, moneda(g.getValorPorGramo()), Element.ALIGN_RIGHT);
        }
        total(resumen, "TOTAL");
        total(resumen, String.valueOf(informe.getNumLineasValoradas()));
        total(resumen, numero(informe.getGramosTotal()));
        total(resumen, numero(informe.getUnidadesTotal()));
        total(resumen, moneda(informe.getValorTotal()));
        if (porGramo) total(resumen, moneda(informe.getValorPorGramoTotal()));
        documento.add(resumen);
        espacio(documento);

        PdfPTable totales = new PdfPTable(2);
        totales.setWidthPercentage(48);
        totales.setHorizontalAlignment(Element.ALIGN_RIGHT);
        texto(totales, "Total general (precio de compra)", moneda(informe.getValorTotal()));
        if (porGramo) texto(totales, "Total a precio por gramo", moneda(informe.getValorPorGramoTotal()));
        documento.add(totales);
        if (porGramo && informe.getSinPrecioPorGramoTotal() > 0) {
            documento.add(new Paragraph("Parcial: " + informe.getSinPrecioPorGramoTotal() + " productos sin precio por gramo", PIE));
        }
        if (informe.isHayMl()) {
            documento.add(new Paragraph("Las cantidades en mililitros (ML) se suman en la columna Unidades.", PIE));
        }
        if (informe.isMayoriaSinClasificar()) {
            documento.add(new Paragraph("Aviso: más de la mitad de los productos no tienen tipo de material. "
                    + "Complete la ficha del material para agruparlos.", PIE));
        }
        espacio(documento);
    }

    private static void stockBajo(Document documento, InformeInventario informe) throws DocumentException {
        documento.add(new Paragraph("STOCK BAJO", SECCION));
        espacio(documento);
        if (informe.getLineasStockBajo().isEmpty()) {
            documento.add(new Paragraph("No hay productos con stock bajo", TEXTO));
            return;
        }
        PdfPTable tabla = tabla(new float[]{1.3f, 3.2f, 2.4f, 1.6f, 1.3f},
                List.of("Código", "Nombre", "Proveedor", "Cantidad", "Estado"));
        for (InformeInventario.Linea l : informe.getLineasStockBajo()) {
            celda(tabla, valor(l.getCodigo()), Element.ALIGN_LEFT);
            celda(tabla, valor(l.getNombre()), Element.ALIGN_LEFT);
            celda(tabla, valor(l.getProveedor()), Element.ALIGN_LEFT);
            celda(tabla, cantidad(l), Element.ALIGN_RIGHT);
            celda(tabla, l.isSinStock() ? "Sin stock" : "", Element.ALIGN_LEFT);
        }
        documento.add(tabla);
    }

    private static PdfPTable tabla(float[] anchos, List<String> cabeceras) {
        PdfPTable tabla = new PdfPTable(anchos);
        tabla.setWidthPercentage(100);
        tabla.setHeaderRows(1);
        for (String cabecera : cabeceras) {
            PdfPCell celda = new PdfPCell(new Phrase(cabecera, NEGRITA));
            celda.setBackgroundColor(CABECERA);
            celda.setPadding(6);
            tabla.addCell(celda);
        }
        return tabla;
    }

    private static void celda(PdfPTable tabla, String dato, int alineacion) {
        PdfPCell celda = new PdfPCell(new Phrase(dato == null ? GUION : dato, TEXTO));
        celda.setPadding(5);
        celda.setHorizontalAlignment(alineacion);
        tabla.addCell(celda);
    }

    private static void total(PdfPTable tabla, String dato) {
        PdfPCell celda = new PdfPCell(new Phrase(dato, NEGRITA));
        celda.setPadding(5);
        celda.setBackgroundColor(SUBTOTAL);
        celda.setHorizontalAlignment(Element.ALIGN_RIGHT);
        tabla.addCell(celda);
    }

    private static void texto(PdfPTable tabla, String etiqueta, String valor) {
        PdfPCell nombre = new PdfPCell(new Phrase(etiqueta, NEGRITA));
        PdfPCell importe = new PdfPCell(new Phrase(valor, NEGRITA));
        nombre.setBorder(Rectangle.NO_BORDER);
        importe.setBorder(Rectangle.NO_BORDER);
        nombre.setPadding(4);
        importe.setPadding(4);
        importe.setHorizontalAlignment(Element.ALIGN_RIGHT);
        tabla.addCell(nombre);
        tabla.addCell(importe);
    }

    /** Pie con el texto fijo y el número de página en cada hoja. */
    private static final class PiePagina extends PdfPageEventHelper {
        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            float y = document.bottom() - 22;
            ColumnText.showTextAligned(writer.getDirectContent(), Element.ALIGN_LEFT,
                    new Phrase(PIE_TEXTO, PIE), document.left(), y, 0);
            ColumnText.showTextAligned(writer.getDirectContent(), Element.ALIGN_RIGHT,
                    new Phrase("Página " + writer.getPageNumber(), PIE), document.right(), y, 0);
        }
    }

    /** Formato es-ES fijo: 1.234,56 € (con separador de miles también en 4 cifras). */
    static String moneda(Double importe) {
        if (importe == null) return GUION;
        return formato(2, 2).format(importe) + " €";
    }

    private static String numero(double valor) {
        return formato(0, 3).format(valor);
    }

    private static String cantidad(InformeInventario.Linea l) {
        String unidad = vacio(l.getUnidadMedida()) ? "" : " " + l.getUnidadMedida();
        return numero(l.getCantidad()) + unidad;
    }

    private static NumberFormat formato(int minDecimales, int maxDecimales) {
        DecimalFormat f = new DecimalFormat("#,##0.###", DecimalFormatSymbols.getInstance(ES));
        f.setGroupingUsed(true);
        f.setGroupingSize(3);
        f.setMinimumFractionDigits(minDecimales);
        f.setMaximumFractionDigits(maxDecimales);
        return f;
    }

    private static String valor(String valor) { return vacio(valor) ? GUION : valor; }
    private static boolean vacio(String valor) { return valor == null || valor.trim().isEmpty(); }
    private static void espacio(Document documento) throws DocumentException { documento.add(new Paragraph(" ", TEXTO)); }
}
