package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.*;
import com.lowagie.text.*;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Locale;

@Service
public class FacturaPdfService {
    private static final FacturaFiscalService FISCAL = new FacturaFiscalService();
    private static final Color AZUL = new Color(34, 64, 88);
    private static final Font TITULO = new Font(Font.HELVETICA, 21, Font.BOLD, AZUL);
    private static final Font SECCION = new Font(Font.HELVETICA, 10, Font.BOLD, AZUL);
    private static final Font TEXTO = new Font(Font.HELVETICA, 9);
    private static final Font NEGRITA = new Font(Font.HELVETICA, 9, Font.BOLD);

    public byte[] generar(Factura factura) {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        Document documento = new Document(PageSize.A4, 40, 40, 42, 42);
        try {
            PdfWriter.getInstance(documento, salida);
            documento.open();
            boolean particular = !FISCAL.esEmpresa(factura.getCliente());
            Empresa empresa = factura.getEmpresa();
            if (empresa != null && empresa.getLogo() != null && empresa.getLogo().length > 0) {
                Image logo = Image.getInstance(empresa.getLogo());
                logo.scaleToFit(120, 65);
                logo.setAlignment(Element.ALIGN_RIGHT);
                documento.add(logo);
            }
            documento.add(new Paragraph(particular && "SIMPLIFICADA".equals(factura.getTipoFactura()) ? "FACTURA SIMPLIFICADA" : "FACTURA", TITULO));
            documento.add(new Paragraph("N.º " + valor(factura.getNfactura(), String.valueOf(factura.getId())), NEGRITA));
            documento.add(new Paragraph("Fecha: " + valor(factura.getDfechaFactura(), fecha(factura)), TEXTO));
            dato(documento, "Fecha de operación", factura.getFechaOperacion());
            dato(documento, "Vencimiento", factura.getFechaVencimiento());
            espacio(documento);

            PdfPTable partes = new PdfPTable(2);
            partes.setWidthPercentage(100);
            partes.setSpacingAfter(12);
            Cliente cliente = factura.getCliente();
            PdfPCell emisor = bloque("EMISOR", factura.getNombreEmisorEmitido() != null ? factura.getNombreEmisorEmitido() : empresa == null ? null : valor(empresa.getNombreFiscal(), empresa.getNombre()),
                    "NIF: " + valor(factura.getNifEmisorEmitido(), empresa == null ? "—" : empresa.getCif()),
                    valor(factura.getDomicilioEmisorEmitido(), empresa == null ? null : empresa.getDireccion()),
                    empresa == null ? null : String.join(" ", valor(empresa.getCodigoPostal(), ""), valor(empresa.getCiudad(), ""), valor(empresa.getProvincia(), "")).trim(),
                    empresa == null ? null : empresa.getTelefono(),
                    empresa == null ? null : empresa.getEmail());
            boolean clienteEmpresa = FISCAL.esEmpresa(cliente);
            PdfPCell destinatario = bloque(clienteEmpresa ? "CLIENTE · EMPRESA" : "CLIENTE · PARTICULAR",
                    factura.getNombreClienteEmitido() != null ? factura.getNombreClienteEmitido() : cliente == null ? null : (clienteEmpresa ? valor(cliente.getNombre()) : nombreCliente(cliente)),
                    vacio(factura.getNifCliente()) && !clienteEmpresa ? null : "NIF/DNI: " + valor(factura.getNifCliente(), clienteEmpresa ? FISCAL.nifRegistrado(cliente) : "—"),
                    valor(factura.getDomicilioCliente(), cliente == null ? "—" : cliente.getDireccion()),
                    cliente == null ? null : cliente.getTelefono(),
                    cliente == null ? null : cliente.getEmail());
            partes.addCell(emisor);
            partes.addCell(destinatario);
            documento.add(partes);

            dato(documento, "Concepto", factura.getDescripcion());
            dato(documento, "Pedido", factura.getNumeroPedidoEmitido() != null ? factura.getNumeroPedidoEmitido() : factura.getNpedido());
            dato(documento, "Tipo de pedido", factura.getTipoPedido());
            dato(documento, "Fecha de albarán", factura.getDfechaAlbaran());
            dato(documento, "Referencia del cliente", factura.getNfacturaCliente());
            dato(documento, "Personal", factura.getNpersonal());
            espacio(documento);

            PdfPTable lineas = new PdfPTable(new float[]{4.2f, 1.1f, 1.4f, 1.1f, 1.6f});
            lineas.setWidthPercentage(100);
            lineas.setHeaderRows(1);
            for (String cabecera : new String[]{"Producto / código", "Cant.", particular ? "Precio sin IVA" : "Precio", "Dto.", "Importe"}) {
                PdfPCell celda = new PdfPCell(new Phrase(cabecera, NEGRITA));
                celda.setBackgroundColor(new Color(231, 239, 245));
                celda.setPadding(6);
                lineas.addCell(celda);
            }
            if (factura.getItems() != null) {
                for (ItemFactura item : factura.getItems()) {
                    Producto producto = item.getProducto();
                    String nombre = item.getNombreEmitido() != null ? item.getNombreEmitido() : producto == null ? "—" : valor(producto.getNombre());
                    String codigo = item.getCodigoEmitido() != null ? item.getCodigoEmitido() : producto == null ? null : producto.getCodigo();
                    if (!vacio(codigo)) nombre += "\n" + codigo;
                    if (item.getNombreEmitido() == null && producto != null && !vacio(producto.getVdetalle())) nombre += "\n" + producto.getVdetalle();
                    celda(lineas, nombre);
                    celda(lineas, item.getCantidad());
                    celda(lineas, moneda(item.getPrecioEmitido() != null ? item.getPrecioEmitido() : producto == null ? null : producto.getPrecio()));
                    celda(lineas, (item.getDescuentoEmitido() != null ? item.getDescuentoEmitido() : producto == null ? null : producto.getDescuento()) + " %");
                    celda(lineas, moneda(item.calcularImporte()));
                }
            }
            documento.add(lineas);
            espacio(documento);

            PdfPTable importes = new PdfPTable(2);
            importes.setWidthPercentage(48);
            importes.setHorizontalAlignment(Element.ALIGN_RIGHT);
            double subtotal = 0;
            if (factura.getItems() != null) for (ItemFactura item : factura.getItems()) {
                Producto producto = item.getProducto();
                Double precio = item.getPrecioEmitido() != null ? item.getPrecioEmitido() : producto == null ? null : producto.getPrecio();
                if (precio != null && item.getCantidad() != null) subtotal += precio * item.getCantidad();
            }
            importe(importes, "Subtotal sin descuentos", subtotal);
            importe(importes, "Descuentos", subtotal - factura.getBaseImponible());
            importe(importes, "Base imponible", factura.getBaseImponible());
            if (factura.getIva() != null && !particular) texto(importes, "Tipo de IVA", factura.getIva() + " %");
            // P-140: la cuota que suma en TOTAL A PAGAR se pinta siempre (ivaTotal o, si falta, base × iva / 100).
            Double cuota = factura.getCuotaIva();
            if (cuota != null) importe(importes, particular && factura.getIva() != null ? "IVA " + factura.getIva() + " % · cuota" : "Cuota de IVA", cuota);
            double retencion = factura.getRetencionIrpf() == null ? 0 : FISCAL.retencion(factura).doubleValue();
            if (factura.getRetencionIrpf() != null) importe(importes, "Retención IRPF (" + factura.getRetencionIrpf() + " %)", -retencion);
            // Siempre se pinta (P-133, F4): base + cuota de IVA - retención (Factura.getTotalAPagar; total guardado solo sin líneas).
            importe(importes, "TOTAL A PAGAR", factura.getTotalAPagar());
            if (factura.getNanticipo() != null) importe(importes, "Anticipo registrado", factura.getNanticipo());
            documento.add(importes);
            espacio(documento);
            dato(documento, particular ? "Método de pago" : "Forma de pago", factura.getFormapago());
            dato(documento, "IBAN", factura.getIban());
            dato(documento, particular ? "Plazo de pago" : "Condiciones de pago", factura.getCondicionesPago());
            dato(documento, "Estado de pago", factura.getNpagadaFactura());
            dato(documento, "Observaciones", factura.getObservacion());
            documento.close();
            return salida.toByteArray();
        } catch (DocumentException | java.io.IOException ex) {
            if (documento.isOpen()) documento.close();
            throw new IllegalStateException("No se pudo generar el PDF de la factura", ex);
        }
    }

    private static PdfPCell bloque(String titulo, String... datos) {
        PdfPCell celda = new PdfPCell();
        celda.setPadding(10);
        celda.addElement(new Paragraph(titulo, SECCION));
        for (String dato : datos) if (!vacio(dato)) celda.addElement(new Paragraph(dato, TEXTO));
        return celda;
    }

    private static void celda(PdfPTable tabla, Object dato) {
        PdfPCell celda = new PdfPCell(new Phrase(dato == null ? "—" : dato.toString(), TEXTO));
        celda.setPadding(6);
        tabla.addCell(celda);
    }

    private static void dato(Document documento, String etiqueta, Object valor) throws DocumentException {
        if (valor != null && !vacio(valor.toString())) documento.add(new Paragraph(etiqueta + ": " + valor, TEXTO));
    }

    private static void importe(PdfPTable tabla, String etiqueta, Double valor) {
        texto(tabla, etiqueta, moneda(valor));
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

    private static String moneda(Double importe) {
        return importe == null ? "—" : NumberFormat.getCurrencyInstance(new Locale("es", "ES")).format(importe);
    }

    private static String nombreCliente(Cliente cliente) {
        return valor(cliente.getNombre(), "") + (vacio(cliente.getApellido()) ? "" : " " + cliente.getApellido());
    }

    private static String fecha(Factura factura) {
        return factura.getCreateAt() == null ? "—" : new SimpleDateFormat("dd/MM/yyyy").format(factura.getCreateAt());
    }

    private static String valor(String valor) { return valor(valor, "—"); }
    private static String valor(String valor, String defecto) { return vacio(valor) ? defecto : valor; }
    private static boolean vacio(String valor) { return valor == null || valor.trim().isEmpty(); }
    private static void espacio(Document documento) throws DocumentException { documento.add(new Paragraph(" ", TEXTO)); }
}
