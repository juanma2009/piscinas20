package com.bolsadeideas.springboot.app.util;

import java.util.Locale;
import java.util.Set;

/** Validacion de imagenes de la tienda: tipo declarado, extension y contenido real (firma). */
public final class ImagenValidacion {

    public static final Set<String> TIPOS_TIENDA = Set.of("image/jpeg", "image/png", "image/webp");
    public static final long MAX_BYTES = 10L * 1024 * 1024;

    private ImagenValidacion() { }

    public static boolean esImagenPermitida(String contentType, String nombre, Set<String> tipos) {
        if (contentType == null || nombre == null) return false;
        String ct = contentType.toLowerCase(Locale.ROOT).trim();
        if (!tipos.contains(ct)) return false;
        String n = nombre.toLowerCase(Locale.ROOT);
        int p = n.lastIndexOf('.');
        if (p < 0) return false;
        String ext = n.substring(p + 1);
        switch (ct) {
            case "image/jpeg": return ext.equals("jpg") || ext.equals("jpeg");
            case "image/png": return ext.equals("png");
            case "image/webp": return ext.equals("webp");
            default: return false;
        }
    }

    /** Devuelve el tipo detectado por los primeros bytes (jpeg, png, webp) o null. */
    public static String tipoPorContenido(byte[] b) {
        if (b == null) return null;
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return "image/jpeg";
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) return "image/png";
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "image/webp";
        return null;
    }

    /** true si el contenido real coincide con el tipo declarado. */
    public static boolean contenidoCoincide(byte[] bytes, String contentType) {
        String real = tipoPorContenido(bytes);
        return real != null && contentType != null && real.equals(contentType.toLowerCase(Locale.ROOT).trim());
    }
}
