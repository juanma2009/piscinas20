package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Empresa;
import com.bolsadeideas.springboot.app.models.entity.Factura;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class FacturaFiscalService {
    private static final Set<String> OPERACIONES_HASTA_3000 = Set.of(
            "VENTA_MINORISTA", "AMBULANCIA", "SERVICIO_DOMICILIO", "TRANSPORTE_PERSONAS",
            "HOSTELERIA", "SALAS_BAILE", "TELEFONIA_CABINAS", "PELUQUERIA_ESTETICA",
            "INSTALACIONES_DEPORTIVAS", "FOTOGRAFIA", "APARCAMIENTO", "ALQUILER_PELICULAS",
            "TINTORERIA_LAVANDERIA", "AUTOPISTAS_PEAJE");
    public boolean esEmpresa(Cliente cliente) {
        if (cliente == null || cliente.getApellido() == null) return false;
        String apellido = cliente.getApellido().trim().toUpperCase();
        return apellido.startsWith("CIF:") || apellido.equals("EMPRESA");
    }

    public String nifRegistrado(Cliente cliente) {
        if (!esEmpresa(cliente) || !cliente.getApellido().trim().toUpperCase().startsWith("CIF:")) return "";
        return cliente.getApellido().trim().substring(4).trim();
    }

    public List<String> pendientes(Factura factura, Empresa emisor) {
        List<String> errores = new ArrayList<>();
        Cliente cliente = factura.getCliente();
        if (emisor == null || vacio(emisor.getNombre())) errores.add("Falta el nombre fiscal del emisor en la configuración de empresa.");
        if (emisor == null || vacio(emisor.getCif())) errores.add("Falta el NIF del emisor en la configuración de empresa.");
        if (emisor == null || vacio(emisor.getDireccion())) errores.add("Falta el domicilio fiscal del emisor en la configuración de empresa.");
        if (esEmpresa(cliente)) {
            if (vacio(cliente.getNombre())) errores.add("Falta la razón social del cliente.");
            if (vacio(factura.getDomicilioCliente())) errores.add("Falta el domicilio fiscal del cliente.");
            if (vacio(factura.getNifCliente())) errores.add("Falta el NIF del cliente para la factura completa.");
        } else {
            validarParticular(factura, errores);
        }
        if (vacio(factura.getDfechaFactura())) errores.add("Falta la fecha de emisión.");
        if (vacio(factura.getDescripcion())) errores.add("Falta el concepto de la factura.");
        if (vacio(factura.getFormapago())) errores.add("Falta la forma de pago.");
        if (factura.getIva() == null || (factura.getIva() != 21.0 && factura.getIva() != 10.0 && factura.getIva() != 4.0)) {
            errores.add("Selecciona el tipo de IVA aplicable y verifícalo para esta operación.");
        }
        if (factura.getRetencionIrpf() != null && (factura.getRetencionIrpf() < 0 || factura.getRetencionIrpf() > 100 || !esEmpresa(cliente))) {
            errores.add("La retención IRPF requiere una empresa cliente y un porcentaje válido, confirmado para la actividad.");
        }
        return errores;
    }

    private void validarParticular(Factura factura, List<String> errores) {
        boolean completa = "COMPLETA".equals(factura.getTipoFactura());
        boolean simplificada = "SIMPLIFICADA".equals(factura.getTipoFactura());
        if (!completa && !simplificada) errores.add("Selecciona factura completa o simplificada.");
        if (!"GENERAL".equals(factura.getRegimenEmisor()) || !"PENINSULA_BALEARES".equals(factura.getTerritorioOperacion())) {
            errores.add("Esta emisión solo admite régimen general en Península o Baleares; revisa las operaciones de otros regímenes o territorios antes de facturar.");
        }
        boolean identificacion = completa || Boolean.TRUE.equals(factura.getIdentificacionDestinatarioSolicitada());
        if (identificacion) {
            if (factura.getCliente() == null || vacio(factura.getCliente().getNombre()) || vacio(factura.getCliente().getApellido())) errores.add("Faltan nombre y apellidos del destinatario.");
            if (vacio(factura.getNifCliente())) errores.add("Falta el NIF/DNI/NIE del destinatario.");
            if (vacio(factura.getDomicilioCliente())) errores.add("Falta el domicilio del destinatario.");
        }
        if (vacio(factura.getFechaOperacion())) {
            errores.add("Indica la fecha real de la operación.");
        } else {
            try {
                LocalDate operacion = LocalDate.parse(factura.getFechaOperacion());
                LocalDate emision = LocalDate.parse(factura.getDfechaFactura());
                if (emision.isBefore(operacion)) errores.add("La fecha de emisión no puede ser anterior a la operación.");
                if (!vacio(factura.getFechaVencimiento()) && LocalDate.parse(factura.getFechaVencimiento()).isBefore(emision)) errores.add("El vencimiento no puede ser anterior a la emisión.");
            } catch (DateTimeParseException | NullPointerException ex) {
                errores.add("Revisa las fechas de operación, emisión y vencimiento.");
            }
        }
        if (vacio(factura.getDescripcion()) || factura.getDescripcion().trim().length() < 5) errores.add("Describe con claridad los productos o servicios facturados.");
        if (factura.getItems() == null || factura.getItems().isEmpty() || factura.getItems().stream().anyMatch(i -> i.getProducto() == null || vacio(i.getProducto().getNombre()))) errores.add("Cada línea debe identificar el producto o servicio.");
        if (factura.getItems() != null && factura.getItems().stream().anyMatch(i -> i.getCantidad() == null || i.getCantidad() < 1 || i.getProducto() == null || i.getProducto().getPrecio() == null || i.getProducto().getPrecio() < 0 || i.getProducto().getDescuento() < 0 || i.getProducto().getDescuento() > 100)) errores.add("Revisa cantidad, precio sin IVA y descuento de cada línea.");
        if (simplificada && factura.getIva() != null && (factura.getIva() == 21.0 || factura.getIva() == 10.0 || factura.getIva() == 4.0)) {
            BigDecimal total = BigDecimal.valueOf(factura.getBaseImponible()).multiply(BigDecimal.ONE.add(BigDecimal.valueOf(factura.getIva()).movePointLeft(2))).setScale(2, RoundingMode.HALF_UP);
            boolean excepcional = factura.getClaseOperacion() != null && OPERACIONES_HASTA_3000.contains(factura.getClaseOperacion());
            if (total.compareTo(BigDecimal.valueOf(400)) > 0 && (!excepcional || total.compareTo(BigDecimal.valueOf(3000)) > 0)) {
                errores.add("La factura simplificada supera el límite permitido para la operación indicada; emite una factura completa.");
            }
            if (!"GENERAL".equals(factura.getClaseOperacion()) && !excepcional) errores.add("Selecciona la clase de operación para validar la factura simplificada.");
        }
    }

    public String advertenciaPlazoParticular(Factura factura) {
        if (factura.getFechaOperacion() == null || factura.getDfechaFactura() == null) return null;
        try {
            if (LocalDate.parse(factura.getDfechaFactura()).isAfter(LocalDate.parse(factura.getFechaOperacion()))) {
                return "Atención: la factura a un particular se expide después de la fecha de operación. Comprueba si se ha incumplido el plazo legal de expedición.";
            }
        } catch (DateTimeParseException ignored) { return null; }
        return null;
    }

    public void calcularImpuestos(Factura factura) {
        BigDecimal base = BigDecimal.valueOf(factura.getBaseImponible());
        BigDecimal cuota = base.multiply(BigDecimal.valueOf(factura.getIva()))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
        factura.setIvaTotal(cuota.doubleValue());
        factura.setTotal(base.add(cuota).subtract(retencion(factura)).setScale(2, RoundingMode.HALF_UP).doubleValue());
    }

    public BigDecimal retencion(Factura factura) {
        if (factura.getRetencionIrpf() == null) return BigDecimal.ZERO;
        return BigDecimal.valueOf(factura.getBaseImponible())
                .multiply(BigDecimal.valueOf(factura.getRetencionIrpf()))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    private static boolean vacio(String texto) { return texto == null || texto.trim().isEmpty(); }
}
