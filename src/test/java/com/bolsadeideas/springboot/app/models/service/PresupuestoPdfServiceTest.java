package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.ItemPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import com.bolsadeideas.springboot.app.models.entity.Producto;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/** P-117 criterio 12: contenido del PDF del presupuesto. */
class PresupuestoPdfServiceTest {
    private final PresupuestoPdfService servicio = new PresupuestoPdfService();
    private final PresupuestoCalculoService calculo = new PresupuestoCalculoService(new FacturaFiscalService());

    @Test
    void generaSinLogoSinEmailYSinLineas() throws Exception {
        Cliente cliente = new Cliente();
        cliente.setNombre("Ana");
        Presupuesto p = base(cliente);
        calculo.calcular(p);
        byte[] pdf = servicio.generar(p);
        assertEquals("%PDF", new String(pdf, 0, 4, StandardCharsets.US_ASCII));
        String texto = texto(pdf);
        for (String esperado : new String[]{"PRESUPUESTO", "PR-2026-000001", "Válido hasta", "08/01/2027",
                "Ana", "Este documento no es una factura"}) {
            assertTrue(texto.contains(esperado), esperado);
        }
        assertFalse(texto.contains("Retención IRPF"));
    }

    @Test
    void incluyeEmpresaClienteLineasImportesYCondiciones() throws Exception {
        Empresa empresa = new Empresa();
        empresa.setNombre("Taller");
        empresa.setNombreFiscal("Taller Fiscal SL");
        empresa.setCif("B11111111");
        empresa.setDireccion("Calle Mayor 1");
        empresa.setCodigoPostal("28001");
        empresa.setCiudad("Madrid");
        empresa.setTelefono("910000000");
        empresa.setEmail("taller@example.test");
        ByteArrayOutputStream logo = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", logo);
        empresa.setLogo(logo.toByteArray());
        Cliente cliente = new Cliente();
        cliente.setNombre("Ana");
        cliente.setApellido("López");
        cliente.setDireccion("Calle Sol 2");
        cliente.setTelefono("600000000");
        cliente.setEmail("ana@example.test");
        Presupuesto p = base(cliente);
        p.setEmpresa(empresa);
        p.setConcepto("Restauración de anillo");
        p.setObservaciones("Pieza revisada");
        p.setCondiciones("Pago al recoger");
        p.addItem(linea("Anillo de oro", "2", "100", "10"));
        p.addItem(linea("Engaste", "1", "50", "0"));
        calculo.calcular(p);
        String texto = texto(servicio.generar(p));
        for (String esperado : new String[]{"Taller Fiscal SL", "B11111111", "Calle Mayor 1", "28001", "Madrid",
                "910000000", "taller@example.test", "Ana López", "Calle Sol 2", "600000000", "ana@example.test",
                "Restauración de anillo", "Anillo de oro", "Engaste", "Base imponible", "230,00", "IVA 21 %",
                "48,30", "TOTAL", "278,30", "Pieza revisada", "Pago al recoger", "Este documento no es una factura"}) {
            assertTrue(texto.contains(esperado), esperado);
        }
    }

    @Test
    void clienteEmpresaMuestraNifRetencionYTotalAPagar() throws Exception {
        Cliente cliente = new Cliente();
        cliente.setNombre("Joyas SL");
        cliente.setApellido("CIF:B12345678");
        Presupuesto p = base(cliente);
        p.setRetencionIrpf(new BigDecimal("15"));
        p.addItem(linea("Diseño", "1", "100", "0"));
        calculo.calcular(p);
        String texto = texto(servicio.generar(p));
        for (String esperado : new String[]{"Joyas SL", "B12345678", "Retención IRPF (15 %)", "-15,00", "TOTAL A PAGAR", "106,00"}) {
            assertTrue(texto.contains(esperado), esperado);
        }
    }

    private static Presupuesto base(Cliente cliente) {
        Presupuesto p = new Presupuesto();
        p.setNumero("PR-2026-000001");
        p.setFechaEmision(LocalDate.of(2026, 12, 9));
        p.setFechaValidez(LocalDate.of(2027, 1, 8));
        p.setIvaPorcentaje(new BigDecimal("21.00"));
        p.setCliente(cliente);
        return p;
    }

    private static ItemPresupuesto linea(String concepto, String cantidad, String precio, String dto) {
        ItemPresupuesto i = new ItemPresupuesto();
        i.setProducto(new Producto());
        i.setConcepto(concepto);
        i.setCantidad(new BigDecimal(cantidad));
        i.setPrecioUnitario(new BigDecimal(precio));
        i.setDescuento(new BigDecimal(dto));
        return i;
    }

    private static String texto(byte[] pdf) throws Exception {
        PdfReader lector = new PdfReader(pdf);
        try {
            PdfTextExtractor extractor = new PdfTextExtractor(lector);
            StringBuilder sb = new StringBuilder();
            for (int pagina = 1; pagina <= lector.getNumberOfPages(); pagina++) {
                sb.append(extractor.getTextFromPage(pagina)).append('\n');
            }
            return sb.toString();
        } finally {
            lector.close();
        }
    }
}
