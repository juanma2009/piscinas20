package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.Factura;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring5.SpringTemplateEngine;
import org.thymeleaf.templateresolver.StringTemplateResolver;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class FacturaVerTemplateTest {
    @Test
    void facturaAntiguaSinTipoSePuedeMostrar() throws Exception {
        String plantilla = new String(new ClassPathResource("templates/factura/ver.html")
                .getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        String lineaTipo = Arrays.stream(plantilla.split("\n"))
                .filter(linea -> linea.contains("factura.tipoFactura != null"))
                .findFirst().orElseThrow();
        TemplateEngine motor = new SpringTemplateEngine();
        motor.setTemplateResolver(new StringTemplateResolver());
        Factura factura = new Factura();
        Context contexto = new Context();
        contexto.setVariable("clienteEmpresa", false);
        contexto.setVariable("factura", factura);
        assertFalse(motor.process(lineaTipo, contexto).contains("Tipo:"));

        factura.setTipoFactura("SIMPLIFICADA");
        assertTrue(motor.process(lineaTipo, contexto).contains("Simplificada"));
    }
}
