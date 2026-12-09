package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.ItemPresupuesto;
import com.bolsadeideas.springboot.app.models.entity.Presupuesto;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Validación e importes de un presupuesto (P-117, S5). Sin estado:
 * <ul>
 *   <li>importe de línea = round2(cantidad × precio × (1 − dto/100))</li>
 *   <li>base = Σ importes; cuota = round2(base × iva/100)</li>
 *   <li>retención = round2(base × irpf/100) (0 si no hay)</li>
 *   <li>total = base + cuota − retención</li>
 * </ul>
 * Los importes usan {@code BigDecimal} con redondeo {@code HALF_UP}.
 */
@Service
public class PresupuestoCalculoService {

    public static final List<BigDecimal> TIPOS_IVA = Arrays.asList(
            new BigDecimal("21"), new BigDecimal("10"), new BigDecimal("4"));
    public static final BigDecimal IVA_POR_DEFECTO = new BigDecimal("21.00");

    private static final BigDecimal CIEN = new BigDecimal("100");
    private static final String LINEA = "Línea ";

    private final FacturaFiscalService fiscal;

    public PresupuestoCalculoService(FacturaFiscalService fiscal) {
        this.fiscal = fiscal;
    }

    /** Rellena el importe de cada línea y la base, la cuota de IVA, la retención y el total. */
    public void calcular(Presupuesto p) {
        BigDecimal base = BigDecimal.ZERO.setScale(2);
        if (p.getItems() != null) {
            for (ItemPresupuesto item : p.getItems()) {
                BigDecimal importe = importeLinea(item.getCantidad(), item.getPrecioUnitario(), item.getDescuento());
                item.setImporte(importe);
                base = base.add(importe);
            }
        }
        BigDecimal cuota = porcentaje(base, p.getIvaPorcentaje());
        BigDecimal retencion = p.getRetencionIrpf() == null ? BigDecimal.ZERO.setScale(2) : porcentaje(base, p.getRetencionIrpf());
        p.setBaseImponible(base);
        p.setCuotaIva(cuota);
        p.setCuotaRetencion(retencion);
        p.setTotal(base.add(cuota).subtract(retencion).setScale(2, RoundingMode.HALF_UP));
    }

    public static BigDecimal importeLinea(BigDecimal cantidad, BigDecimal precio, BigDecimal descuento) {
        if (cantidad == null || precio == null) return BigDecimal.ZERO.setScale(2);
        BigDecimal dto = descuento == null ? BigDecimal.ZERO : descuento;
        return cantidad.multiply(precio).multiply(CIEN.subtract(dto))
                .divide(CIEN, 2, RoundingMode.HALF_UP);
    }

    private static BigDecimal porcentaje(BigDecimal base, BigDecimal pct) {
        if (pct == null) return BigDecimal.ZERO.setScale(2);
        return base.multiply(pct).divide(CIEN, 2, RoundingMode.HALF_UP);
    }

    /** Errores del criterio 5 (vacío si el presupuesto es válido). No modifica nada. */
    public List<String> validar(Presupuesto p) {
        List<String> errores = new ArrayList<>();
        if (p.getCliente() == null) {
            errores.add("Selecciona un cliente.");
        }
        validarFechas(p, errores);
        if (!ivaValido(p.getIvaPorcentaje())) {
            errores.add("El tipo de IVA debe ser 21 %, 10 % o 4 %.");
        }
        validarRetencion(p, errores);
        validarLongitudes(p, errores);
        validarLineas(p.getItems(), errores);
        return errores;
    }

    private static void validarFechas(Presupuesto p, List<String> errores) {
        if (p.getFechaEmision() == null) {
            errores.add("Indica la fecha de emisión.");
        }
        if (p.getFechaValidez() == null) {
            errores.add("Indica la fecha de validez.");
        } else if (p.getFechaEmision() != null && p.getFechaValidez().isBefore(p.getFechaEmision())) {
            errores.add("La fecha de validez no puede ser anterior a la fecha de emisión.");
        }
    }

    private void validarRetencion(Presupuesto p, List<String> errores) {
        if (p.getRetencionIrpf() == null) return;
        if (!fiscal.esEmpresa(p.getCliente())) {
            errores.add("La retención IRPF solo se aplica a clientes empresa.");
        } else if (!entre0y100(p.getRetencionIrpf())) {
            errores.add("La retención IRPF debe estar entre 0 y 100 %.");
        }
    }

    private static void validarLongitudes(Presupuesto p, List<String> errores) {
        if (largo(p.getConcepto(), 255)) errores.add("El concepto no puede superar 255 caracteres.");
        if (largo(p.getObservaciones(), 2000)) errores.add("Las observaciones no pueden superar 2000 caracteres.");
        if (largo(p.getCondiciones(), 2000)) errores.add("Las condiciones no pueden superar 2000 caracteres.");
    }

    private static void validarLineas(List<ItemPresupuesto> items, List<String> errores) {
        if (items == null || items.isEmpty()) {
            errores.add("Añade al menos una línea con un producto del catálogo.");
            return;
        }
        int n = 0;
        for (ItemPresupuesto item : items) {
            n++;
            validarLinea(item, LINEA + n + ": ", errores);
        }
    }

    private static void validarLinea(ItemPresupuesto item, String prefijo, List<String> errores) {
        if (item.getProducto() == null) {
            errores.add(prefijo + "elige un producto del catálogo.");
        }
        if (item.getCantidad() == null || item.getCantidad().signum() <= 0) {
            errores.add(prefijo + "la cantidad debe ser mayor que 0.");
        }
        if (item.getPrecioUnitario() == null || item.getPrecioUnitario().signum() < 0) {
            errores.add(prefijo + "el precio sin IVA debe ser 0 o mayor.");
        }
        if (item.getDescuento() == null || !entre0y100(item.getDescuento())) {
            errores.add(prefijo + "el descuento debe estar entre 0 y 100 %.");
        }
    }

    private static boolean entre0y100(BigDecimal valor) {
        return valor.signum() >= 0 && valor.compareTo(CIEN) <= 0;
    }

    public static boolean ivaValido(BigDecimal iva) {
        return iva != null && TIPOS_IVA.stream().anyMatch(t -> t.compareTo(iva) == 0);
    }

    private static boolean largo(String texto, int max) {
        return texto != null && texto.length() > max;
    }
}
