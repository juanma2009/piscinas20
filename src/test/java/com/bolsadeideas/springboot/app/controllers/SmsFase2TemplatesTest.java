package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Cliente;
import com.bolsadeideas.springboot.app.models.entity.Pedido;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring5.SpringTemplateEngine;
import org.thymeleaf.templateresolver.StringTemplateResolver;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * P-126 fase 2 (frontend): editor del texto del SMS en Configuración, casilla "No enviar SMS a este
 * cliente" en el formulario y la ficha del cliente, y badge "Desactivado por el cliente" en la ficha
 * del pedido. Las piezas con datos se renderizan sueltas (como FacturaVerTemplateTest); el resto se
 * comprueba sobre el fuente.
 */
class SmsFase2TemplatesTest {

    private static String fuente(String ruta) throws Exception {
        return new String(new ClassPathResource("templates/" + ruta).getInputStream().readAllBytes(),
                StandardCharsets.UTF_8);
    }

    private static String render(String trozo, String variable, Object valor) {
        TemplateEngine motor = new SpringTemplateEngine();
        motor.setTemplateResolver(new StringTemplateResolver());
        Context ctx = new Context();
        ctx.setVariable(variable, valor);
        return motor.process(trozo, ctx);
    }

    private static String entre(String texto, String desde, String hasta) {
        int i = texto.indexOf(desde);
        assertTrue(i >= 0, "no se encuentra: " + desde);
        int f = texto.indexOf(hasta, i);
        assertTrue(f > i, "no se encuentra: " + hasta);
        return texto.substring(i, f + hasta.length());
    }

    // --- Configuración: editor del texto (criterios 14-21) ---

    @Test
    void editorDelTextoEsEditableConMaxlengthYVistaPrevia() throws Exception {
        String html = fuente("configuracion/configuracion.html");
        String textarea = entre(html, "<textarea class=\"form-control\" id=\"smsTerminadoTexto\"", "</textarea>");
        assertFalse(textarea.contains("readonly"), textarea);
        assertFalse(textarea.contains("bg-light"), textarea);
        assertTrue(textarea.contains("maxlength=\"1000\""), textarea);
        assertTrue(textarea.contains("rows=\"4\""), textarea);

        assertTrue(html.contains("id=\"smsTerminadoPreview\""));
        assertTrue(html.contains("id=\"smsTerminadoContador\""));
        assertTrue(html.contains("id=\"smsTerminadoMarcadores\""));
        assertTrue(html.contains("id=\"smsTerminadoAvisoMarcador\""));
        assertTrue(html.contains("id=\"smsTerminadoGuardar\""));
        assertTrue(html.contains("id=\"smsTerminadoRestaurar\""));
        assertTrue(html.contains("Restaurar por defecto"));
        assertTrue(html.contains("Guardar texto"));
        // La pestaña sigue siendo solo para ADMIN
        assertTrue(html.contains("id=\"mensajesCliente\" role=\"tabpanel\" sec:authorize=\"hasRole('ADMIN')\""));
    }

    @Test
    void scriptDelEditorSigueElContrato() throws Exception {
        String html = fuente("configuracion/configuracion.html");
        // misma regex que el servidor y los textos de aviso de la spec
        assertTrue(html.contains("/\\{([A-Za-z]+)\\}/g"), "regex de marcadores");
        assertTrue(html.contains("Más de 160 caracteres: se cobrará como 2 SMS o más"));
        assertTrue(html.contains("' no existe y se enviará tal cual'"));
        assertTrue(html.contains("text-warning"));
        // la vista previa se pinta con .text(), nunca con .html()
        assertTrue(html.contains("$('#smsTerminadoPreview').text(previa)"));
        assertFalse(html.contains("$('#smsTerminadoPreview').html("));
        // restaurar: POST con confirmación propia, nunca confirm()/alert()
        assertTrue(html.contains("URL_SMS_TERMINADO + '/restaurar'"));
        assertTrue(html.contains("await mostrarConfirmacion("));
        assertFalse(Pattern.compile("(?<![.\\w])(confirm|alert)\\(").matcher(html).find(), "confirm()/alert()");
        assertTrue(html.contains("JSON.stringify({ texto: texto })"));
        // se inicializa dentro de initMensajesCliente (navegación SPA) y con eventos con espacio de nombres
        assertTrue(html.contains("$('#smsTerminadoTexto').off('input.p126').on('input.p126'"));
    }

    @Test
    void idsUnicosEnConfiguracion() throws Exception {
        String html = fuente("configuracion/configuracion.html");
        Matcher m = Pattern.compile("\\sid=\"([^\"]+)\"").matcher(html);
        Set<String> vistos = new HashSet<>();
        while (m.find()) {
            assertTrue(vistos.add(m.group(1)), "id duplicado: " + m.group(1));
        }
    }

    // --- Cliente: casilla y ficha (criterios 28-29) ---

    @Test
    void formularioDeClienteTieneLaCasilla() throws Exception {
        String html = fuente("form.html");
        String bloque = entre(html, "<div class=\"custom-control custom-checkbox\">", "</small>");
        assertTrue(bloque.contains("type=\"checkbox\""), bloque);
        assertTrue(bloque.contains("th:field=\"*{noRecibirSms}\""), bloque);
        assertTrue(bloque.contains("No enviar SMS a este cliente"), bloque);
        assertTrue(bloque.contains("Si se marca, no recibirá el SMS de pedido terminado aunque el taller lo tenga activado"), bloque);
    }

    @Test
    void fichaDelClienteMuestraSiRecibeSms() throws Exception {
        String bloque = entre(fuente("ver.html"), "<span th:if=\"${cliente.noRecibirSms}\"", "badge-success\">Sí</span>");
        Cliente c = new Cliente();
        String si = render(bloque, "cliente", c);
        assertTrue(si.contains(">Sí<"), si);
        assertFalse(si.contains("no quiere SMS"), si);

        c.setNoRecibirSms(true);
        String no = render(bloque, "cliente", c);
        assertTrue(no.contains("No (el cliente no quiere SMS)"), no);
        assertFalse(no.contains(">Sí<"), no);
    }

    // --- Pedido: badge (criterio 30) ---

    @Test
    void fichaDelPedidoMuestraDesactivadoPorElClienteEnGris() throws Exception {
        String bloque = entre(fuente("pedido/pedidover.html"), "<span class=\"badge\"", "</span>");
        Pedido p = new Pedido();
        p.setEstadoEnvioSms("DESACTIVADO_CLIENTE");
        String html = render(bloque, "pedido", p);
        assertTrue(html.contains("badge-secondary"), html);
        assertTrue(html.contains(">Desactivado por el cliente<"), html);
    }
}
