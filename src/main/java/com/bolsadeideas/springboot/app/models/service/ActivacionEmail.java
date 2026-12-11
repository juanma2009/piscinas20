package com.bolsadeideas.springboot.app.models.service;

import org.springframework.web.util.HtmlUtils;

/** P-145: asunto, enlace y cuerpo HTML del email de activacion (compartido por el alta de usuarios y de empresas). */
public final class ActivacionEmail {

    public static final String ASUNTO = "Activación de tu cuenta en el CRM";

    private ActivacionEmail() {
    }

    /** {@code <base sin barra final>/activar-cuenta?token=<token>}. */
    public static String enlace(String baseUrl, String tokenPlano) {
        String base = baseUrl == null || baseUrl.isBlank() ? "http://localhost:8080" : baseUrl.trim().replaceAll("/+$", "");
        return base + "/activar-cuenta?token=" + tokenPlano;
    }

    public static String html(String nombre, String enlace) {
        String saludo = nombre == null || nombre.isBlank() ? "" : " " + HtmlUtils.htmlEscape(nombre);
        return "<h3>Hola" + saludo + "</h3>" +
                "<p>Te informamos que se ha creado un perfil interactivo para ti en nuestro sistema CRM corporativo.</p>" +
                "<p>Por motivos de seguridad, para poder establecer tu contraseña personal y habilitar el acceso a la plataforma, debes hacer clic en el siguiente enlace:</p>" +
                "<br>" +
                "<a href='" + HtmlUtils.htmlEscape(enlace) + "' style='background-color:#28a745;color:white;padding:12px 20px;text-decoration:none;border-radius:5px;'>Establecer Contraseña y Activar Cuenta</a>" +
                "<br><br>" +
                "<p><small>Este enlace es de uso único (Security One-Time) y caducará permanentemente en <strong>24 horas</strong>. Si superas este límite, deberás solicitar al administrador que te genere un nuevo enlace de acceso.</small></p>";
    }
}
