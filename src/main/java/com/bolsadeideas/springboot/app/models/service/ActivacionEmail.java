package com.bolsadeideas.springboot.app.models.service;

import javax.servlet.http.HttpServletRequest;

import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.util.HtmlUtils;

/** P-145: asunto, enlace y cuerpo HTML del email de activacion (compartido por el alta de usuarios y de empresas). */
public final class ActivacionEmail {

    public static final String ASUNTO = "Activación de tu cuenta en el CRM";
    public static final String ASUNTO_RESTABLECER = "Nueva contraseña para tu cuenta del CRM";

    private ActivacionEmail() {
    }

    /** {@code <base sin barra final>/activar-cuenta?token=<token>}. */
    public static String enlace(String baseUrl, String tokenPlano) {
        String base = baseUrl == null || baseUrl.isBlank() ? baseDePeticion() : sinBarraFinal(baseUrl.trim());
        return base + "/activar-cuenta?token=" + tokenPlano;
    }

    private static String sinBarraFinal(String url) {
        int fin = url.length();
        while (fin > 0 && url.charAt(fin - 1) == '/') {
            fin--;
        }
        return url.substring(0, fin);
    }

    /** Sin {@code app.base-url}: dominio de la peticion en curso (p. ej. al copiar el enlace); sin peticion, localhost. */
    static String baseDePeticion() {
        try {
            if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
                HttpServletRequest rq = attrs.getRequest();
                // Detras del router de Heroku la peticion llega por http: el esquema real viene en X-Forwarded-Proto.
                String proto = rq.getHeader("X-Forwarded-Proto");
                String esquema = proto == null || proto.isBlank() ? rq.getScheme() : proto.split(",")[0].trim();
                if (!"http".equalsIgnoreCase(esquema) && !"https".equalsIgnoreCase(esquema)) {
                    esquema = "https";
                }
                String host = rq.getHeader("Host");
                if (host == null || host.isBlank()) {
                    host = rq.getServerName() + ":" + rq.getServerPort();
                }
                return esquema + "://" + host + rq.getContextPath();
            }
        } catch (RuntimeException ignorada) {
            // sin contexto web: se usa el valor por defecto
        }
        return "http://localhost:8080";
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

    /**
     * Para un usuario que ya tenia cuenta: el superadministrador le envia un enlace para poner una contraseña nueva
     * (mismo enlace y misma pagina que la activacion). La contraseña actual sigue valiendo hasta que la cambie.
     */
    public static String htmlRestablecer(String nombre, String enlace) {
        String saludo = nombre == null || nombre.isBlank() ? "" : " " + HtmlUtils.htmlEscape(nombre);
        return "<h3>Hola" + saludo + "</h3>" +
                "<p>El administrador de la plataforma te ha enviado un enlace para que pongas una contraseña nueva en tu cuenta del CRM.</p>" +
                "<p>Haz clic en el siguiente enlace y escribe la contraseña que quieras usar:</p>" +
                "<br>" +
                "<a href='" + HtmlUtils.htmlEscape(enlace) + "' style='background-color:#28a745;color:white;padding:12px 20px;text-decoration:none;border-radius:5px;'>Poner una contraseña nueva</a>" +
                "<br><br>" +
                "<p><small>El enlace es de uso único y caduca en <strong>24 horas</strong>. Si no lo usas, tu contraseña actual sigue funcionando. Si no esperabas este correo, puedes ignorarlo.</small></p>";
    }
}
