package com.bolsadeideas.springboot.app.controllers;

import com.bolsadeideas.springboot.app.models.entity.User;
import com.bolsadeideas.springboot.app.models.service.UserService;
import org.apache.commons.logging.Log;
import org.apache.commons.logging.LogFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;



import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
public class  LoginController {

    Log log = LogFactory.getLog(LoginController.class);

    @Autowired
    private UserService userService;

    @Value("${app.access-mode:combined}")
    private String accessMode;

    @GetMapping("/signup")
    public String signupForm(Model model) {
        model.addAttribute("user", new User());
        model.addAttribute("titulo", "Registro de Nueva Empresa");
        return "signup";
    }

    @PostMapping("/signup")
    public String signup(@ModelAttribute User user, @RequestParam String nombreEmpresa, @RequestParam String licencia,
                         @RequestParam String nombreFiscal, @RequestParam String nif, @RequestParam String direccion,
                         @RequestParam(required = false) String codigoPostal, @RequestParam(required = false) String ciudad,
                         @RequestParam(required = false) String provincia, @RequestParam(required = false) String telefono, Model model) {
        if (userService.userExists(user.getUsername())) {
            model.addAttribute("errorMessage", "El nombre de usuario ya existe");
            return "signup";
        }
        if (nombreFiscal.trim().isEmpty() || nif.trim().isEmpty() || direccion.trim().isEmpty()) {
            model.addAttribute("errorMessage", "Indica nombre fiscal, NIF y domicilio fiscal de la empresa.");
            return "signup";
        }
        try {
            userService.registerUserWithEmpresa(user, nombreEmpresa, licencia, nombreFiscal, nif, direccion,
                    codigoPostal, ciudad, provincia, telefono);
        } catch (IllegalArgumentException ex) {
            model.addAttribute("errorMessage", ex.getMessage());
            return "signup";
        }
        return "redirect:/login?pending";
    }

    @GetMapping("/logout")
    public String logout() {

        return "redirect:/login?logout";
        // Redirigir al login con el parámetro de logout
    }


    @GetMapping("/login")
    public String showLoginForm(
            @RequestParam(value = "error", required = false) String error,
            Model model) {

        model.addAttribute("accessMode", accessMode);

        // Obtén el usuario autenticado desde el contexto de seguridad
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication != null && authentication.isAuthenticated()) {
            Object principal = authentication.getPrincipal();

            // Verificar si el usuario autenticado es una instancia de UserDetails
            if (principal instanceof UserDetails) {
                String username = ((UserDetails) principal).getUsername();
                log.info("Usuario autenticado: " + username);

                // Verificar si el usuario está activo
                if (!userService.findByUsernameisActive(username)) {
                    model.addAttribute("errorMessage", "Este usuario está de baja. No puede iniciar sesión.");
                    return "login";
                }
            }
        }

        // Mensaje de error en caso de credenciales incorrectas
        if (error != null) {
            model.addAttribute("errorMessage", "Usuario o contraseña incorrectos. Por favor, inténtelo de nuevo.");
        }

        return "login";
    }
}

