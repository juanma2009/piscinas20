package com.bolsadeideas.springboot.app.models.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Línea del formulario de presupuesto (P-117, S4). Llega como arrays paralelos
 * {@code linea_producto[]}, {@code linea_cantidad[]}, {@code linea_precio[]} y
 * {@code linea_descuento[]}. El concepto no se acepta del formulario: lo copia el
 * servicio del producto del catálogo (o conserva el snapshot ya guardado).
 *
 * <p>Los valores que no se pueden interpretar como número quedan a {@code null} y los
 * rechaza la validación con un mensaje por línea (en vez de un 400).
 */
@Getter
@Setter
@NoArgsConstructor
public class LineaPresupuestoForm {

    private Long productoId;
    private BigDecimal cantidad;
    private BigDecimal precio;
    private BigDecimal descuento;

    /** Solo de salida (para repintar el formulario): concepto e importe de la línea. */
    private String concepto;
    private BigDecimal importe;

    public LineaPresupuestoForm(Long productoId, BigDecimal cantidad, BigDecimal precio, BigDecimal descuento) {
        this.productoId = productoId;
        this.cantidad = cantidad;
        this.precio = precio;
        this.descuento = descuento;
    }

    /** Construye las líneas a partir de los arrays del formulario (cualquiera puede ser null). */
    public static List<LineaPresupuestoForm> desdeFormulario(String[] productos, String[] cantidades,
                                                             String[] precios, String[] descuentos) {
        int n = max(productos, cantidades, precios, descuentos);
        List<LineaPresupuestoForm> lineas = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            String producto = valor(productos, i);
            String cantidad = valor(cantidades, i);
            String precio = valor(precios, i);
            String descuento = valor(descuentos, i);
            if (vacio(producto) && vacio(cantidad) && vacio(precio) && vacio(descuento)) {
                continue; // fila vacía de la plantilla
            }
            BigDecimal dto = decimal(descuento);
            lineas.add(new LineaPresupuestoForm(entero(producto), decimal(cantidad), decimal(precio),
                    vacio(descuento) ? BigDecimal.ZERO : dto));
        }
        return lineas;
    }

    /** Admite "12.5", "12,5" y "1.234,56". Devuelve null si no es un número. */
    public static BigDecimal decimal(String texto) {
        if (vacio(texto)) return null;
        String limpio = texto.trim().replace(" ", "").replace("€", "").replace("%", "");
        if (limpio.contains(",")) {
            limpio = limpio.replace(".", "").replace(',', '.');
        }
        try {
            return new BigDecimal(limpio);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long entero(String texto) {
        if (vacio(texto)) return null;
        try {
            return Long.valueOf(texto.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int max(String[]... arrays) {
        int n = 0;
        for (String[] a : arrays) if (a != null && a.length > n) n = a.length;
        return n;
    }

    private static String valor(String[] a, int i) {
        return a == null || i >= a.length ? null : a[i];
    }

    private static boolean vacio(String s) {
        return s == null || s.trim().isEmpty();
    }
}
