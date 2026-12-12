package com.bolsadeideas.springboot.app.controllers;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import javax.servlet.http.HttpServletRequest;

/**
 * P-145 1b: pantalla "Envíos de correo" del ADMIN de la empresa. Solo devuelve la vista; los datos los pide la
 * página a {@code GET /api/correo/envios} ({@link CorreoEnvioRestController}), que repite la comprobación.
 */
@Controller
public class CorreoEnvioViewController {

    @GetMapping("/correo/envios")
    public String envios(HttpServletRequest request, Model model) {
        if (!request.isUserInRole("ADMIN") || request.isUserInRole("SUPER_ADMIN")) {
            throw new AccessDeniedException("Solo el administrador de la empresa puede ver los envíos de correo.");
        }
        model.addAttribute("titulo", "Envíos de correo");
        return "correo/envios";
    }
}
