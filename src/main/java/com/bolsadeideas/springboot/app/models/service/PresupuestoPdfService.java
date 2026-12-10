package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.ItemPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * PDF del presupuesto (P-117, criterio 12) con OpenPDF y el mismo estilo que
 * {@link FacturaPdfService}. Usa solo los datos ya cargados del presupuesto (empresa,
 * cliente, pedido y el snapshot de las líneas), así que se puede llamar fuera de transacción
 * con un presupuesto obtenido por {@code PresupuestoService.obtener}.
 */
@Service
public class PresupuestoPdfService {
    private static final FacturaFiscalService FISCAL = new FacturaFiscalService();
    private static final Locale ES = new Locale("es", "ES");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Color AZUL = new Color(34, 64, 88);
    private static final Font TITULO = new Font(Font.HELVETICA, 21, Font.BOLD, AZUL);
    private static final Font SECCION = new Font(Font.HELVETICA, 10, Font.BOLD, AZUL);
    private static final Font TEXTO = new Font(Font.HELVETICA, 9);
    private static final Font NEGRITA = new Font(Font.HELVETICA, 9, Font.BOLD);
    private static final Font PIE = new Font(Font.HELVETICA, 8, Font.ITALIC, Color.GRAY);

    public byte[] generar(Presupuesto presupuesto) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document documento = new Document(PageSize.A4, 40, 40, 42, 42);
        try {
            PdfWriter.getInstance(documento, salida);
            documento.open();
            Empresa empresa = presupuesto.getEmpresa();
            if (empresa != null && empresa.getLogo() != null && empresa.getLogo().length > 0) {
                Image logo = Image.getInstance(empresa.getLogo());
                logo.scaleToFit(120, 65);
                logo.setAlignment(Element.ALIGN_RIGHT);
                documento.add(logo);
            }
            documento.add(new Paragraph("PRESUPUESTO", TITULO));
            documento.add(new Paragraph("N.º " + valor(presupuesto.getNumero()), NEGRITA));
            documento.add(new Paragraph("Fecha: " + fecha(presupuesto.getFechaEmision()), TEXTO));
            documento.add(new Paragraph("Válido hasta: " + fecha(presupuesto.getFechaValidez()), TEXTO));
            espacio(documento);

            PdfPTable partes = new PdfPTable(2);
            partes.setWidthPercentage(100);
            partes.setSpacingAfter(12);
            partes.addCell(bloque("EMPRESA",
                    empresa == null ? null : valor(empresa.getNombreFiscal(), empresa.getNombre()),
                    empresa == null || vacio(empresa.getCif()) ? null : "CIF: " + empresa.getCif(),
                    empresa == null ? null : empresa.getDireccion(),
                    empresa == null ? null : String.join(" ", valor(empresa.getCodigoPostal(), ""),
                            valor(empresa.getCiudad(), ""), valor(empresa.getProvincia(), "")).trim(),
                    empresa == null || vacio(empresa.getTelefono()) ? null : "Tel.: " + empresa.getTelefono(),
                    empresa == null ? null : empresa.getEmail()));
            Cliente cliente = presupuesto.getCliente();
            boolean clienteEmpresa = FISCAL.esEmpresa(cliente);
            String nif = clienteEmpresa ? FISCAL.nifRegistrado(cliente) : null;
            partes.addCell(bloque(clienteEmpresa ? "CLIENTE · EMPRESA" : "CLIENTE",
                    nombreVisible(cliente, clienteEmpresa),
                    vacio(nif) ? null : "NIF: " + nif,
                    cliente == null ? null : cliente.getDireccion(),
                    cliente == null || vacio(cliente.getTelefono()) ? null : "Tel.: " + cliente.getTelefono(),
                    cliente == null ? null : cliente.getEmail()));
            documento.add(partes);

            dato(documento, "Concepto", presupuesto.getConcepto());
            Pedido pedido = presupuesto.getPedido();
            if (pedido != null) {
                dato(documento, "Pedido", "n.º " + (pedido.getNumeroEmpresa() != null ? pedido.getNumeroEmpresa() : pedido.getNpedido()));
            }
            espacio(documento);

            PdfPTable lineas = new PdfPTable(new float[]{4.2f, 1.1f, 1.5f, 1.0f, 1.6f});
            lineas.setWidthPercentage(100);
            lineas.setHeaderRows(1);
            for (String cabecera : new String[]{"Concepto", "Cant.", "Precio sin IVA", "Dto.", "Importe"}) {
                PdfPCell celda = new PdfPCell(new Phrase(cabecera, NEGRITA));
                celda.setBackgroundColor(new Color(231, 239, 245));
                celda.setPadding(6);
                lineas.addCell(celda);
            }
            if (presupuesto.getItems() == null || presupuesto.getItems().isEmpty()) {
                PdfPCell vacia = new PdfPCell(new Phrase("Sin líneas", TEXTO));
                vacia.setColspan(5);
                vacia.setPadding(6);
                lineas.addCell(vacia);
            } else {
                for (ItemPresupuesto item : presupuesto.getItems()) {
                    celda(lineas, valor(item.getConcepto()), Element.ALIGN_LEFT);
                    celda(lineas, cantidad(item.getCantidad()), Element.ALIGN_RIGHT);
                    celda(lineas, moneda(item.getPrecioUnitario()), Element.ALIGN_RIGHT);
                    celda(lineas, porcentaje(item.getDescuento()) + " %", Element.ALIGN_RIGHT);
                    celda(lineas, moneda(item.getImporte()), Element.ALIGN_RIGHT);
                }
            }
            documento.add(lineas);
            espacio(documento);

            PdfPTable importes = new PdfPTable(2);
            importes.setWidthPercentage(48);
            importes.setHorizontalAlignment(Element.ALIGN_RIGHT);
            texto(importes, "Base imponible", moneda(presupuesto.getBaseImponible()));
            texto(importes, "IVA " + porcentaje(presupuesto.getIvaPorcentaje()) + " %", moneda(presupuesto.getCuotaIva()));
            boolean conRetencion = presupuesto.getRetencionIrpf() != null;
            if (conRetencion) {
                BigDecimal retencion = presupuesto.getCuotaRetencion() == null ? BigDecimal.ZERO : presupuesto.getCuotaRetencion();
                texto(importes, "Retención IRPF (" + porcentaje(presupuesto.getRetencionIrpf()) + " %)", moneda(retencion.negate()));
            }
            texto(importes, conRetencion ? "TOTAL A PAGAR" : "TOTAL", moneda(presupuesto.getTotal()));
            documento.add(importes);
            espacio(documento);

            dato(documento, "Observaciones", presupuesto.getObservaciones());
            dato(documento, "Condiciones", presupuesto.getCondiciones());
            espacio(documento);
            Paragraph pie = new Paragraph("Este documento no es una factura.", PIE);
            pie.setAlignment(Element.ALIGN_CENTER);
            documento.add(pie);
            documento.close();
            return salida.toByteArray();
        } catch (DocumentException | IOException ex) {
            if (documento.isOpen()) documento.close();
            throw new IllegalStateException("No se pudo generar el PDF del presupuesto", ex);
        }
    }

    private static PdfPCell bloque(String titulo, String... datos) {
        PdfPCell celda = new PdfPCell();
        celda.setPadding(10);
        celda.addElement(new Paragraph(titulo, SECCION));
        for (String dato : datos) if (!vacio(dato)) celda.addElement(new Paragraph(dato, TEXTO));
        return celda;
    }

    private static void celda(PdfPTable tabla, String dato, int alineacion) {
        PdfPCell celda = new PdfPCell(new Phrase(dato == null ? "—" : dato, TEXTO));
        celda.setPadding(6);
        celda.setHorizontalAlignment(alineacion);
        tabla.addCell(celda);
    }

    private static void dato(Document documento, String etiqueta, String valor) throws DocumentException {
        if (!vacio(valor)) documento.add(new Paragraph(etiqueta + ": " + valor, TEXTO));
    }

    private static void texto(PdfPTable tabla, String etiqueta, String valor) {
        PdfPCell nombre = new PdfPCell(new Phrase(etiqueta, NEGRITA));
        PdfPCell cantidad = new PdfPCell(new Phrase(valor, TEXTO));
        nombre.setBorder(Rectangle.NO_BORDER);
        cantidad.setBorder(Rectangle.NO_BORDER);
        nombre.setPadding(4);
        cantidad.setPadding(4);
        cantidad.setHorizontalAlignment(Element.ALIGN_RIGHT);
        tabla.addCell(nombre);
        tabla.addCell(cantidad);
    }

    private static String moneda(BigDecimal importe) {
        return importe == null ? "—" : NumberFormat.getCurrencyInstance(ES).format(importe);
    }

    private static String cantidad(BigDecimal valor) {
        if (valor == null) return "—";
        NumberFormat f = NumberFormat.getNumberInstance(ES);
        f.setMaximumFractionDigits(3);
        f.setMinimumFractionDigits(0);
        return f.format(valor);
    }

    private static String porcentaje(BigDecimal valor) {
        if (valor == null) return "0";
        NumberFormat f = NumberFormat.getNumberInstance(ES);
        f.setMaximumFractionDigits(2);
        f.setMinimumFractionDigits(0);
        return f.format(valor);
    }

    private static String fecha(LocalDate fecha) {
        return fecha == null ? "—" : FECHA.format(fecha);
    }

    /** Empresa: solo el nombre (razón social); particular: nombre y apellido. */
    private static String nombreVisible(Cliente cliente, boolean empresa) {
        if (cliente == null) return null;
        if (empresa) return valor(cliente.getNombre());
        return nombreCliente(cliente);
    }

    private static String nombreCliente(Cliente cliente) {
        return (valor(cliente.getNombre(), "") + (vacio(cliente.getApellido()) ? "" : " " + cliente.getApellido())).trim();
    }

    private static String valor(String valor) { return valor(valor, "—"); }
    private static String valor(String valor, String defecto) { return vacio(valor) ? defecto : valor; }
    private static boolean vacio(String valor) { return valor == null || valor.trim().isEmpty(); }
    private static void espacio(Document documento) throws DocumentException { documento.add(new Paragraph(" ", TEXTO)); }
}
