package com.bolsadeideas.springboot.app.util;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Formatea fechas para las vistas en dd/MM/yyyy (P-139).
 * Acepta Date, java.time y cadenas ISO, dd/MM/yyyy o con el formato de Date.toString().
 * Nunca lanza: si no reconoce el valor devuelve la cadena original.
 */
public final class FechaVista {

    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Pattern ISO = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}([T ].*)?$");
    private static final Pattern DMY_TEXTO = Pattern.compile("^\\d{2}/\\d{2}/\\d{4}$");

    private FechaVista() {
    }

    public static String dmy(Object valor) {
        if (valor == null) {
            return null;
        }
        if (valor instanceof Date) {
            return new SimpleDateFormat("dd/MM/yyyy").format((Date) valor);
        }
        if (valor instanceof LocalDate) {
            return ((LocalDate) valor).format(DMY);
        }
        if (valor instanceof LocalDateTime) {
            return ((LocalDateTime) valor).format(DMY);
        }
        String texto = valor.toString().trim();
        if (texto.isEmpty()) {
            return null;
        }
        if (ISO.matcher(texto).matches()) {
            try {
                return LocalDate.parse(texto.substring(0, 10)).format(DMY);
            } catch (RuntimeException e) {
                return valor.toString();
            }
        }
        if (DMY_TEXTO.matcher(texto).matches()) {
            return texto;
        }
        try {
            SimpleDateFormat toStringFormat = new SimpleDateFormat("EEE MMM dd HH:mm:ss zzz yyyy", Locale.ENGLISH);
            toStringFormat.setLenient(false);
            Date fecha = toStringFormat.parse(texto);
            SimpleDateFormat salida = new SimpleDateFormat("dd/MM/yyyy");
            salida.setTimeZone(toStringFormat.getTimeZone());
            return salida.format(fecha);
        } catch (ParseException | RuntimeException e) {
            return valor.toString();
        }
    }
}
