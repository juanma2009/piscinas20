package com.bolsadeideas.springboot.app.models.service.auditoria;

/** Descripción legible del navegador y el sistema a partir del user agent (spec D10), sin librerías. */
public final class DescripcionNavegador {

    public static final String DESCONOCIDO = "Desconocido";

    private DescripcionNavegador() {
    }

    public static String de(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return DESCONOCIDO;
        }
        return navegador(userAgent) + " · " + sistema(userAgent);
    }

    static String navegador(String ua) {
        if (ua.contains("Edg/") || ua.contains("EdgA/") || ua.contains("EdgiOS/")) {
            return "Edge";
        }
        if (ua.contains("OPR/") || ua.contains("Opera")) {
            return "Opera";
        }
        if (ua.contains("SamsungBrowser")) {
            return "Samsung Internet";
        }
        if (ua.contains("Firefox/") || ua.contains("FxiOS/")) {
            return "Firefox";
        }
        if (ua.contains("CriOS/") || ua.contains("Chrome/")) {
            return "Chrome";
        }
        if (ua.contains("Safari/")) {
            return "Safari";
        }
        return "Otro navegador";
    }

    static String sistema(String ua) {
        if (ua.contains("iPhone")) {
            return "iPhone";
        }
        if (ua.contains("iPad")) {
            return "iPad";
        }
        if (ua.contains("Android")) {
            return "Android";
        }
        if (ua.contains("Windows")) {
            return "Windows";
        }
        if (ua.contains("CrOS")) {
            return "ChromeOS";
        }
        if (ua.contains("Mac OS X") || ua.contains("Macintosh")) {
            return "macOS";
        }
        if (ua.contains("Linux")) {
            return "Linux";
        }
        return "Otro sistema";
    }
}
