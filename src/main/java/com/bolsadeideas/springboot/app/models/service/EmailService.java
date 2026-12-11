package com.bolsadeideas.springboot.app.models.service;

import com.bolsadeideas.springboot.app.models.entity.Cita;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import javax.mail.MessagingException;
import javax.mail.internet.MimeMessage;
import javax.mail.util.ByteArrayDataSource;
import java.time.format.DateTimeFormatter;

@Service
public class EmailService { // Force recompile

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    private CorreoService correoService;

    @Value("${spring.mail.username:}")
    private String fromEmail;

    @Value("${app.base-url:http://localhost:8080}")
    private String appBaseUrl;

    public void enviarNotificacionCita(Cita cita) {
        if (cita.getCliente() == null || cita.getCliente().getEmail() == null || cita.getCliente().getEmail().isEmpty()) {
            return;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");

            helper.setFrom(fromEmail);
            helper.setTo(cita.getCliente().getEmail());
            helper.setSubject("Confirmación de Cita - Joyería");

            String htmlContent = construirEmailHtml(cita);
            helper.setText(htmlContent, true);

            mailSender.send(message);
        } catch (MessagingException e) {
            System.err.println("Error al enviar email de notificación de cita: " + e.getMessage());
        }
    }

    private String construirEmailHtml(Cita cita) {
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
        String fecha = cita.getFechaCita().format(formatter);
        String clienteNombre = cita.getCliente().getNombre() + " " + cita.getCliente().getApellido();
        String tipo = cita.getTipo() != null ? cita.getTipo().toString() : "No especificado";
        String estado = cita.getEstado() != null ? cita.getEstado().toString() : "PROGRAMADA";
        String observacion = cita.getObservacion() != null ? cita.getObservacion() : "";
        String pedidoRef = cita.getPedido() != null ? "#" + cita.getPedido().getNpedido() : "Sin pedido asociado";

        return "<!DOCTYPE html>" +
                "<html>" +
                "<head>" +
                "<style>" +
                "body { font-family: Arial, sans-serif; line-height: 1.6; color: #333; }" +
                ".container { max-width: 600px; margin: 0 auto; padding: 20px; }" +
                ".header { background: linear-gradient(135deg, #0062cc, #004085); color: white; padding: 20px; text-align: center; border-radius: 5px 5px 0 0; }" +
                ".content { background: #f8f9fa; padding: 20px; border: 1px solid #dee2e6; }" +
                ".info-row { margin: 10px 0; padding: 10px; background: white; border-left: 4px solid #0062cc; }" +
                ".label { font-weight: bold; color: #0062cc; }" +
                ".footer { text-align: center; margin-top: 20px; color: #6c757d; font-size: 12px; }" +
                "</style>" +
                "</head>" +
                "<body>" +
                "<div class='container'>" +
                "<div class='header'>" +
                "<h2>Confirmación de Cita</h2>" +
                "</div>" +
                "<div class='content'>" +
                "<p>Estimado/a <strong>" + clienteNombre + "</strong>,</p>" +
                "<p>Le confirmamos su cita con los siguientes detalles:</p>" +
                "<div class='info-row'>" +
                "<span class='label'>📅 Fecha y Hora:</span> " + fecha +
                "</div>" +
                "<div class='info-row'>" +
                "<span class='label'>📋 Tipo de Cita:</span> " + tipo +
                "</div>" +
                "<div class='info-row'>" +
                "<span class='label'>✅ Estado:</span> " + estado +
                "</div>" +
                "<div class='info-row'>" +
                "<span class='label'>📦 Pedido:</span> " + pedidoRef +
                "</div>" +
                (observacion.isEmpty() ? "" : 
                "<div class='info-row'>" +
                "<span class='label'>💬 Observaciones:</span> " + observacion +
                "</div>") +
                "<p style='margin-top: 20px;'>Por favor, llegue 5 minutos antes de la hora programada.</p>" +
                "<p>Si necesita modificar o cancelar su cita, por favor contáctenos.</p>" +
                "</div>" +
                "<div class='footer'>" +
                "<p>Este es un correo automático, por favor no responder.</p>" +
                "<p>&copy; 2026 Joyería - Todos los derechos reservados</p>" +
                "</div>" +
                "</div>" +
                "</body>" +
                "</html>";
    }

    /**
     * Alta de empresa (superadmin): delega en {@link CorreoService} y, si el email no sale, lanza
     * {@link IllegalStateException} con el motivo para que {@code AltaEmpresaService} deshaga el alta (comportamiento
     * de siempre; en P-145 1b pasara a dejar la empresa PENDIENTE como los usuarios).
     */
    public void enviarEmailActivacion(String emailDestino, String nombre, String plainToken) throws MessagingException {
        verificarConfiguracionInvitaciones();
        String html = ActivacionEmail.html(nombre, ActivacionEmail.enlace(appBaseUrl, plainToken));
        ResultadoEnvio resultado = correoService.enviar(TipoCorreo.ACTIVACION, null, emailDestino, ActivacionEmail.ASUNTO, html);
        if (!resultado.enviado()) {
            throw new IllegalStateException(resultado.motivo());
        }
    }

    public void verificarConfiguracionInvitaciones() {
        if (!correoService.estaConfigurado()) {
            throw new IllegalStateException("El correo de la plataforma no está configurado en el servidor. " +
                    "Define MAIL_HOST, MAIL_USER, MAIL_PASS y MAIL_FROM en el entorno y reinicia la aplicación.");
        }
    }

    /** Envía el archivo tributario solo cuando ya se ha construido correctamente. */
    public void enviarDocumentacionGestor(String destino, String asunto, String texto, byte[] zip, String nombreZip) throws MessagingException {
        if (fromEmail == null || fromEmail.isBlank() || !correoService.estaConfigurado()) {
            throw new IllegalStateException("Configura MAIL_HOST, MAIL_USER, MAIL_PASS y MAIL_FROM antes de enviar al gestor; la factura sigue pendiente.");
        }
        MimeMessage mensaje = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mensaje, true, "UTF-8");
        helper.setFrom(fromEmail);
        helper.setTo(destino);
        helper.setSubject(asunto);
        helper.setText(texto, false);
        helper.addAttachment(nombreZip, new ByteArrayDataSource(zip, "application/zip"));
        mailSender.send(mensaje);
    }
}
